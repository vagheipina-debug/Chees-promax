package com.example.chess.analyzer

/**
 * Pure-Kotlin offline Computer Vision chessboard detector & 13-class piece classifier.
 *
 * Classes (0..12):
 *   0 = EMPTY
 *   1..6 = White (PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING)
 *   7..12 = Black (PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING)
 *
 * Key guarantees:
 * - Accurate 8x8 board boundary calibration using grid-line edge periodicity + checkerboard parity purity.
 * - Local per-square border-median background subtraction (immune to yellow/green last-move highlights!).
 * - Anti-phantom-rook rule: uniform solid or highlighted empty squares always classify as EMPTY.
 * - Interior-fill luminance measurement (ignores black ink outlines on Cburnett/Lichess white pieces).
 * - Strict chess position validation (exact 1 white king & 1 black king, pawn rank rules, promotion-aware piece caps).
 * - Honest confidence breakdown (boundary, square, piece, validity) — never inflates confidence on invalid boards.
 */
object ChessboardVisionDetector {

    private data class GridCandidate(
        val bounds: BoardBounds,
        val alignmentScore: Float,
        val boundaryConfidence: Float,
        val lightRgb: FloatArray,
        val darkRgb: FloatArray,
        val contrastScore: Float
    )

    private data class SquareFeatures(
        val bgRgb: FloatArray,
        val fgRatio: Float,
        val edgeDensity: Float,
        val lumStdDev: Float,
        val fillLumP70: Float,
        val fillLumMedian: Float,
        val fillSampleCount: Int,
        val heightSpan: Float,
        val widthSpan: Float,
        val wTop: Float,       // 0..22% vertical slice width
        val wUpperMid: Float,  // 22..46%
        val wLowerMid: Float,  // 46..72%
        val wBase: Float,      // 72..100%
        val topMass: Float,
        val midMass: Float,
        val botMass: Float,
        val asymX: Float,
        val topSpreadRatio: Float,
        val isUniformHighlight: Boolean,
        val darkFillRatio: Float = 0f,
        val brightFillRatio: Float = 0f,
        val isMasked: Boolean = false
    )

    private data class SquareClassification(
        val pieceCode: Int,
        val confidence: Float,
        val isPieceCandidate: Boolean
    )

    fun analyzeBitmap(
        bitmap: android.graphics.Bitmap,
        activeSideHint: com.example.chess.engine.PieceColor = com.example.chess.engine.PieceColor.WHITE,
        lastFingerprint: Long? = null,
        maskedRect: BoardBounds? = null
    ): DetectedBoardResult {
        val targetMax = 560
        val (scaled, scaledMask) = if (bitmap.width > targetMax || bitmap.height > targetMax) {
            val scale = targetMax.toFloat() / kotlin.math.max(bitmap.width, bitmap.height)
            val nw = (bitmap.width * scale).toInt().coerceAtLeast(64)
            val nh = (bitmap.height * scale).toInt().coerceAtLeast(64)
            val sBmp = android.graphics.Bitmap.createScaledBitmap(bitmap, nw, nh, true)
            val sMask = maskedRect?.let {
                BoardBounds(
                    left = (it.left * scale).toInt(),
                    top = (it.top * scale).toInt(),
                    right = (it.right * scale).toInt(),
                    bottom = (it.bottom * scale).toInt()
                )
            }
            sBmp to sMask
        } else {
            bitmap to maskedRect
        }
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        val result = analyzePixels(pixels, scaled.width, scaled.height, activeSideHint, lastFingerprint, scaledMask)
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        return result
    }

    fun analyzePixels(
        argb: IntArray,
        width: Int,
        height: Int,
        activeSideHint: com.example.chess.engine.PieceColor = com.example.chess.engine.PieceColor.WHITE,
        lastFingerprint: Long? = null,
        maskedRect: BoardBounds? = null
    ): DetectedBoardResult {
        if (width < 64 || height < 64 || argb.size < width * height) {
            return emptyFailure("Frame too small for chessboard detection ($width × $height)")
        }

        val lum = FloatArray(width * height)
        for (i in 0 until width * height) {
            val c = argb[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        // 1. Calibrated 8x8 board boundary detection using grid periodicity + checkerboard parity purity
        val grid = findCalibratedBoardBounds(argb, lum, width, height, maskedRect)
            ?: return emptyFailure("No clear 8×8 chessboard grid found — keep full board visible")

        if (grid.contrastScore < 14f) {
            return emptyFailure("Low square contrast (${grid.contrastScore.toInt()}) — check screen theme/brightness")
        }

        val themeHint = detectThemeHint(grid.lightRgb, grid.darkRgb)

        // 2. Fast fingerprint check to avoid redundant work on identical frames
        val fp = computeBoardFingerprint(lum, width, grid.bounds)
        if (lastFingerprint != null && fp == lastFingerprint) {
            return DetectedBoardResult(
                detected = true,
                boardArray = IntArray(64),
                fen = "",
                bounds = grid.bounds,
                whiteOnBottom = true,
                overallConfidence = 1f,
                squareConfidences = emptyList(),
                boardThemeHint = themeHint,
                positionFingerprint = fp,
                statusMessage = "Board unchanged — reusing cached analysis",
                isCacheHit = true,
                frameWidth = width,
                frameHeight = height
            )
        }

        // 3. Extract highlight-immune local features for all 64 visual squares (skipping masked overlay rect)
        val visualFeatures = Array(64) { idx ->
            val vr = idx / 8
            val vc = idx % 8
            extractSquareFeatures(argb, lum, width, height, grid.bounds, vr, vc, maskedRect)
        }

        // 4. Identify occupied vs empty FIRST (class 0 = EMPTY is first-class!)
        val occupiedMask = BooleanArray(64) { i -> !visualFeatures[i].isMasked && isSquareOccupied(visualFeatures[i]) }
        val occupiedFillLums = ArrayList<Float>()
        var maxBoardPieceH = 0.70f
        for (i in 0 until 64) {
            if (occupiedMask[i]) {
                if (visualFeatures[i].fillSampleCount > 0) {
                    occupiedFillLums += visualFeatures[i].fillLumMedian
                }
                if (visualFeatures[i].heightSpan > maxBoardPieceH) {
                    maxBoardPieceH = visualFeatures[i].heightSpan
                }
            }
        }
        val colorSplitLum = computeAdaptivePieceColorThreshold(occupiedFillLums)

        // 5. Run 13-class classification across all 64 visual cells
        val visualResults = Array(64) { idx ->
            classifySquare13(visualFeatures[idx], occupiedMask[idx], colorSplitLum, maxBoardPieceH)
        }

        // 6. Auto-detect board orientation (White-at-bottom vs Black-at-bottom)
        val visualPieces = IntArray(64) { visualResults[it].pieceCode }
        val whiteOnBottom = detectWhiteOnBottom(visualPieces)

        // 7. Remap visual cells to logical board[rank*8 + file]
        val normalizedBoard = IntArray(64)
        val squareConfidences = ArrayList<SquareDetectionConfidence>(64)
        var emptyConfSum = 0f
        var emptyConfCount = 0
        var pieceConfSum = 0f
        var pieceConfCount = 0

        for (vr in 0 until 8) {
            for (vc in 0 until 8) {
                val vIdx = vr * 8 + vc
                val logicalRank = if (whiteOnBottom) 7 - vr else vr
                val logicalFile = if (whiteOnBottom) vc else 7 - vc
                val sq = (logicalRank shl 3) or logicalFile
                val cls = visualResults[vIdx]
                normalizedBoard[sq] = cls.pieceCode
                squareConfidences += SquareDetectionConfidence(sq, cls.pieceCode, cls.confidence)
                if (cls.pieceCode == com.example.chess.engine.PieceCode.EMPTY) {
                    emptyConfSum += cls.confidence
                    emptyConfCount++
                } else {
                    pieceConfSum += cls.confidence
                    pieceConfCount++
                }
            }
        }

        // 8. Strict chess position validation (NO fake king injection!)
        val validation = validatePosition(normalizedBoard)

        val squareConf = if (emptyConfCount > 0) (emptyConfSum / emptyConfCount) else 0.5f
        val pieceConf = if (pieceConfCount > 0) (pieceConfSum / pieceConfCount) else 0f
        val rawCombined = (grid.boundaryConfidence * 0.30f + squareConf * 0.30f + pieceConf * 0.40f).coerceIn(0f, 1f)
        // Honest penalty: NEVER display high confidence for an invalid/contradictory board!
        val overallConf = if (validation.isValid) {
            rawCombined
        } else {
            kotlin.math.min(rawCombined * 0.45f, 0.34f)
        }

        val breakdown = BoardConfidenceBreakdown(
            boundaryConfidence = grid.boundaryConfidence,
            squareConfidence = squareConf,
            pieceConfidence = pieceConf,
            positionValid = validation.isValid
        )

        val fen = if (validation.isValid) {
            buildFenFromBoard(normalizedBoard, activeSideHint)
        } else {
            // Still return raw FEN only as diagnostic when invalid? No — leave blank so engine rejects invalid boards!
            ""
        }

        val statusMsg = if (validation.isValid) {
            "Valid position • ${validation.totalPieces} pieces • ${validation.emptySquares} empty • $themeHint • ${if (whiteOnBottom) "White bottom" else "Black bottom"}"
        } else {
            "Uncertain/Invalid: ${validation.issues.joinToString("; ")} (Tap Edit to correct)"
        }

        return DetectedBoardResult(
            detected = true,
            boardArray = normalizedBoard,
            fen = fen,
            bounds = grid.bounds,
            whiteOnBottom = whiteOnBottom,
            overallConfidence = overallConf,
            squareConfidences = squareConfidences,
            boardThemeHint = themeHint,
            positionFingerprint = fp,
            statusMessage = statusMsg,
            confidenceBreakdown = breakdown,
            validation = validation,
            isCacheHit = false,
            frameWidth = width,
            frameHeight = height
        )
    }

    // --- 1. Calibrated 8x8 Grid Detection ---

    private fun findCalibratedBoardBounds(
        argb: IntArray,
        lum: FloatArray,
        w: Int,
        h: Int,
        maskedRect: BoardBounds? = null
    ): GridCandidate? {
        val minDim = kotlin.math.min(w, h)
        val candidateSides = linkedSetOf<Int>()

        // Full-width boards (e.g., Lichess/Chess.com mobile portrait) + padded margins
        for (pct in listOf(100, 96, 92, 88, 82, 76, 68, 60)) {
            val s = ((minDim * pct) / 100).coerceAtLeast(64)
            candidateSides += s
        }

        // Also add energy-detected horizontal span width if distinct
        detectVerticalBorderSpan(lum, w, h)?.let { (xL, xR) ->
            val span = xR - xL + 1
            if (span in 64..minDim) candidateSides += span
        }

        var best: GridCandidate? = null
        val hEdgePeaks = detectHorizontalEdgePeaks(lum, w, h)

        // Coarse scan over candidate square sizes and offsets
        for (side in candidateSides) {
            val maxLeft = (w - side).coerceAtLeast(0)
            val maxTop = (h - side).coerceAtLeast(0)
            val leftStep = kotlin.math.max(2, maxLeft / 6)
            val topStep = kotlin.math.max(4, side / 24)

            val leftCandidates = if (maxLeft == 0) listOf(0) else {
                val list = mutableListOf<Int>()
                // Always prioritize centered horizontal placement
                list += maxLeft / 2
                var x = 0
                while (x <= maxLeft) {
                    if (kotlin.math.abs(x - maxLeft / 2) > leftStep / 2) list += x
                    x += leftStep
                }
                list
            }

            val topCandidates = linkedSetOf<Int>()
            var t = 0
            while (t <= maxTop) {
                topCandidates += t
                t += topStep
            }
            topCandidates += maxTop
            // Seed exact strong horizontal transitions (top edge or internal grid lines)
            val sqFloat = side / 8f
            for (peakY in hEdgePeaks) {
                if (peakY in 0..maxTop) topCandidates += peakY
                val fromBottom = peakY - side
                if (fromBottom in 0..maxTop) topCandidates += fromBottom
                val fromFirstRow = (peakY - sqFloat).toInt()
                if (fromFirstRow in 0..maxTop) topCandidates += fromFirstRow
            }

            for (left in leftCandidates) {
                for (top in topCandidates) {
                    val eval = scoreGridCandidate(
                        argb, lum, w, h, left, top, side,
                        minParityPurity = 0.46f,
                        coarse = true,
                        maskedRect = maskedRect
                    )
                    if (eval != null && (best == null || eval.alignmentScore > best.alignmentScore)) {
                        best = eval
                    }
                }
            }
        }

        val coarse = best ?: return null

        // Fine refinement around best candidate (±half square in 2px steps)
        val sq = kotlin.math.max(8, coarse.bounds.width / 8)
        var refined: GridCandidate = coarse
        val baseL = coarse.bounds.left
        val baseT = coarse.bounds.top
        val baseS = coarse.bounds.width

        for (ds in listOf(-sq / 2, -sq / 4, 0, sq / 4, sq / 2)) {
            val s = (baseS + ds).coerceIn(64, minDim)
            val maxL = (w - s).coerceAtLeast(0)
            val maxT = (h - s).coerceAtLeast(0)
            val dtStep = kotlin.math.max(2, sq / 8)
            var dt = -sq / 2
            while (dt <= sq / 2) {
                val t = (baseT + dt).coerceIn(0, maxT)
                val l = (baseL + (baseS - s) / 2).coerceIn(0, maxL)
                val cand = scoreGridCandidate(
                    argb, lum, w, h, l, t, s,
                    minParityPurity = 0.50f,
                    coarse = false,
                    maskedRect = maskedRect
                )
                if (cand != null && cand.alignmentScore > refined.alignmentScore) {
                    refined = cand
                }
                dt += dtStep
            }
        }

        // Ultra-fine 1px vertical & horizontal snap onto the exact square grid lines
        var snapped: GridCandidate = refined
        val snapS = snapped.bounds.width
        val maxL = (w - snapS).coerceAtLeast(0)
        val maxT = (h - snapS).coerceAtLeast(0)
        val snapRange = kotlin.math.max(8, sq / 4)
        for (dt in -snapRange..snapRange) {
            val t = (refined.bounds.top + dt).coerceIn(0, maxT)
            val cand = scoreGridCandidate(
                argb, lum, w, h, refined.bounds.left, t, snapS,
                minParityPurity = 0.54f,
                coarse = false,
                maskedRect = maskedRect
            )
            if (cand != null && cand.alignmentScore > snapped.alignmentScore) {
                snapped = cand
            }
        }
        val bestTopAfterVSnap = snapped.bounds.top
        for (dl in -4..4) {
            val l = (refined.bounds.left + dl).coerceIn(0, maxL)
            val cand = scoreGridCandidate(
                argb, lum, w, h, l, bestTopAfterVSnap, snapS,
                minParityPurity = 0.54f,
                coarse = false,
                maskedRect = maskedRect
            )
            if (cand != null && cand.alignmentScore > snapped.alignmentScore) {
                snapped = cand
            }
        }

        val finalCheck = scoreGridCandidate(
            argb, lum, w, h,
            snapped.bounds.left, snapped.bounds.top, snapped.bounds.width,
            minParityPurity = 0.62f,
            coarse = false,
            maskedRect = maskedRect
        ) ?: return null

        return if (finalCheck.contrastScore >= 14f && finalCheck.boundaryConfidence >= 0.30f) finalCheck else null
    }

    private fun detectHorizontalEdgePeaks(lum: FloatArray, w: Int, h: Int): List<Int> {
        if (h < 16 || w < 16) return emptyList()
        val rowE = FloatArray(h)
        val xStart = (w * 0.10f).toInt()
        val xEnd = (w * 0.90f).toInt()
        val count = (xEnd - xStart).coerceAtLeast(1)
        for (y in 1 until h - 1) {
            val offPrev = (y - 1) * w
            val offNext = (y + 1) * w
            var sum = 0f
            var x = xStart
            while (x < xEnd) {
                sum += kotlin.math.abs(lum[offNext + x] - lum[offPrev + x])
                x += 2
            }
            rowE[y] = sum / ((count + 1) / 2f)
        }
        val peaks = mutableListOf<Int>()
        val maxE = rowE.maxOrNull() ?: return emptyList()
        if (maxE < 12f) return emptyList()
        val thresh = maxE * 0.45f
        for (y in 2 until h - 2) {
            val v = rowE[y]
            if (v >= thresh && v >= rowE[y - 1] && v >= rowE[y + 1]) {
                peaks += y
            }
        }
        return peaks.sortedByDescending { rowE[it] }.take(12)
    }

    private fun detectVerticalBorderSpan(lum: FloatArray, w: Int, h: Int): Pair<Int, Int>? {
        val colE = FloatArray(w)
        val yStart = (h * 0.15f).toInt()
        val yEnd = (h * 0.85f).toInt()
        for (y in yStart until yEnd) {
            val off = y * w
            for (x in 1 until w - 1) {
                colE[x] += kotlin.math.abs(lum[off + x + 1] - lum[off + x - 1])
            }
        }
        val maxE = colE.maxOrNull() ?: return null
        if (maxE < 1f) return null
        val thresh = maxE * 0.28f
        val l = colE.indexOfFirst { it >= thresh }
        val r = colE.indexOfLast { it >= thresh }
        return if (l >= 0 && r > l + 64) l to r else null
    }

    private fun isInsideMask(x: Int, y: Int, mask: BoardBounds?): Boolean {
        if (mask == null) return false
        return x in mask.left..mask.right && y in mask.top..mask.bottom
    }

    private fun scoreGridCandidate(
        argb: IntArray,
        lum: FloatArray,
        w: Int,
        h: Int,
        left: Int,
        top: Int,
        side: Int,
        minParityPurity: Float = 0.62f,
        coarse: Boolean = false,
        maskedRect: BoardBounds? = null
    ): GridCandidate? {
        if (left < 0 || top < 0 || left + side > w || top + side > h || side < 64) return null
        val sq = side / 8f

        // 1. Measure checkerboard parity FIRST (ignoring any pixels covered by our own floating panel)
        val evenR = ArrayList<Float>(128); val evenG = ArrayList<Float>(128); val evenB = ArrayList<Float>(128)
        val oddR = ArrayList<Float>(128); val oddG = ArrayList<Float>(128); val oddB = ArrayList<Float>(128)
        val offsets = if (coarse) {
            arrayOf(0.16f to 0.16f, 0.84f to 0.16f, 0.16f to 0.84f, 0.84f to 0.84f)
        } else {
            arrayOf(0.08f to 0.08f, 0.90f to 0.08f, 0.08f to 0.90f, 0.90f to 0.90f)
        }

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                for ((ox, oy) in offsets) {
                    val px = (left + (c + ox) * sq).toInt().coerceIn(0, w - 1)
                    val py = (top + (r + oy) * sq).toInt().coerceIn(0, h - 1)
                    if (isInsideMask(px, py, maskedRect)) continue
                    val col = argb[py * w + px]
                    val cr = ((col ushr 16) and 0xFF).toFloat()
                    val cg = ((col ushr 8) and 0xFF).toFloat()
                    val cb = (col and 0xFF).toFloat()
                    if ((r + c) % 2 == 0) {
                        evenR += cr; evenG += cg; evenB += cb
                    } else {
                        oddR += cr; oddG += cg; oddB += cb
                    }
                }
            }
        }
        if (evenR.size < 16 || oddR.size < 16) return null

        val cEven = floatArrayOf(median(evenR), median(evenG), median(evenB))
        val cOdd = floatArrayOf(median(oddR), median(oddG), median(oddB))
        val lumEven = rgbLum(cEven)
        val lumOdd = rgbLum(cOdd)
        val lightRgb = if (lumEven >= lumOdd) cEven else cOdd
        val darkRgb = if (lumEven >= lumOdd) cOdd else cEven
        val contrast = colorDist(lightRgb, darkRgb)
        if (contrast < 14f) return null

        // Measure percentage of unmasked squares AND each outer row/col whose corners match expected parity
        var parityHits = 0
        var unmaskedSquares = 0
        val rowHits = IntArray(8)
        val rowVisible = IntArray(8)
        val colHits = IntArray(8)
        val colVisible = IntArray(8)
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val expectedRgb = if ((r + c) % 2 == 0) cEven else cOdd
                var match = 0
                var sampled = 0
                for ((ox, oy) in offsets) {
                    val px = (left + (c + ox) * sq).toInt().coerceIn(0, w - 1)
                    val py = (top + (r + oy) * sq).toInt().coerceIn(0, h - 1)
                    if (isInsideMask(px, py, maskedRect)) continue
                    sampled++
                    val col = argb[py * w + px]
                    val cr = ((col ushr 16) and 0xFF).toFloat()
                    val cg = ((col ushr 8) and 0xFF).toFloat()
                    val cb = (col and 0xFF).toFloat()
                    val d = colorDist(cr, cg, cb, expectedRgb[0], expectedRgb[1], expectedRgb[2])
                    if (d < contrast * 0.42f + 10f) match++
                }
                if (sampled == 0) continue
                unmaskedSquares++
                rowVisible[r]++
                colVisible[c]++
                val needed = if (sampled <= 2) 1 else if (coarse) 2 else 3
                if (match >= needed) {
                    parityHits++
                    rowHits[r]++
                    colHits[c]++
                }
            }
        }
        if (unmaskedSquares < 36) return null
        val parityPurity = parityHits.toFloat() / unmaskedSquares.toFloat()
        if (parityPurity < minParityPurity) return null

        // Reject 1-rank / 1-file shifted candidates sitting partially on uniform app chrome
        // (while tolerating rows partially covered by the masked floating controller panel!)
        fun borderRowOk(r: Int): Boolean {
            val vis = rowVisible[r]
            if (vis == 0) return true
            val minNeeded = kotlin.math.max(1, ((vis * (if (coarse) 2 else 4)) + 7) / 8)
            return rowHits[r] >= minNeeded
        }
        fun borderColOk(c: Int): Boolean {
            val vis = colVisible[c]
            if (vis == 0) return true
            val minNeeded = kotlin.math.max(1, ((vis * (if (coarse) 2 else 4)) + 7) / 8)
            return colHits[c] >= minNeeded
        }
        if (!borderRowOk(0) || !borderRowOk(7) || !borderColOk(0) || !borderColOk(7)) {
            return null
        }

        // 2. Measure sharp internal 7 horizontal + 7 vertical square-border transitions INDEPENDENTLY,
        //    clamping each sample to expected square contrast & skipping masked overlay pixels.
        val edgeCap = (kotlin.math.abs(lumEven - lumOdd) * 1.15f).coerceAtLeast(24f)
        var hLineEdge = 0f
        var hMidEdge = 0f
        val xStep = kotlin.math.max(2, side / 32)
        var samples = 0
        for (k in 1..7) {
            val ly = (top + k * sq).toInt().coerceIn(1, h - 2)
            val my = (top + (k - 0.5f) * sq).toInt().coerceIn(1, h - 2)
            var x = left + 4
            while (x < left + side - 4) {
                if (!isInsideMask(x, ly, maskedRect) && !isInsideMask(x, my, maskedRect)) {
                    hLineEdge += kotlin.math.abs(lum[(ly + 1) * w + x] - lum[(ly - 1) * w + x]).coerceAtMost(edgeCap)
                    hMidEdge += kotlin.math.abs(lum[(my + 1) * w + x] - lum[(my - 1) * w + x]).coerceAtMost(edgeCap)
                    samples++
                }
                x += xStep
            }
        }
        val avgHLine = if (samples > 0) hLineEdge / samples else 0f
        val avgHMid = if (samples > 0) hMidEdge / samples else 0f

        var vLineEdge = 0f
        var vMidEdge = 0f
        val yStep = kotlin.math.max(2, side / 32)
        samples = 0
        for (k in 1..7) {
            val lx = (left + k * sq).toInt().coerceIn(1, w - 2)
            val mx = (left + (k - 0.5f) * sq).toInt().coerceIn(1, w - 2)
            var y = top + 4
            while (y < top + side - 4) {
                if (!isInsideMask(lx, y, maskedRect) && !isInsideMask(mx, y, maskedRect)) {
                    vLineEdge += kotlin.math.abs(lum[y * w + lx + 1] - lum[y * w + lx - 1]).coerceAtMost(edgeCap)
                    vMidEdge += kotlin.math.abs(lum[y * w + mx + 1] - lum[y * w + mx - 1]).coerceAtMost(edgeCap)
                    samples++
                }
                y += yStep
            }
        }
        val avgVLine = if (samples > 0) vLineEdge / samples else 0f
        val avgVMid = if (samples > 0) vMidEdge / samples else 0f

        val hLineRatio = avgHLine / (avgHMid + 6f)
        val vLineRatio = avgVLine / (avgVMid + 6f)
        val hTerm = kotlin.math.ln(1.0 + hLineRatio.coerceAtLeast(0f).toDouble()).toFloat()
        val vTerm = kotlin.math.ln(1.0 + vLineRatio.coerceAtLeast(0f).toDouble()).toFloat()
        val axisBonus = kotlin.math.min(hTerm, vTerm) * 20f
        val combinedLineTerm = (hTerm + vTerm) * 14f + axisBonus
        val lineRatio = kotlin.math.min(hLineRatio, vLineRatio) * 0.5f + ((hLineRatio + vLineRatio) * 0.25f)

        val borderPurity = (rowHits[0] + rowHits[7] + colHits[0] + colHits[7]) / 32f
        val sizeFactor = (side.toFloat() / kotlin.math.min(w, h)).coerceIn(0.4f, 1.0f)
        val score = parityPurity * 55f + borderPurity * 18f + combinedLineTerm + (contrast.coerceAtMost(120f) * 0.16f) + (sizeFactor * 10f)
        val boundaryConf = (parityPurity * 0.58f + (lineRatio / 2.2f).coerceIn(0f, 1f) * 0.30f + (contrast / 90f).coerceIn(0f, 1f) * 0.12f).coerceIn(0f, 0.99f)

        return GridCandidate(
            bounds = BoardBounds(left, top, left + side - 1, top + side - 1),
            alignmentScore = score,
            boundaryConfidence = boundaryConf,
            lightRgb = lightRgb,
            darkRgb = darkRgb,
            contrastScore = contrast
        )
    }

    // --- 2. Highlight-Immune Local Square Feature Extraction ---

    private fun extractSquareFeatures(
        argb: IntArray,
        lum: FloatArray,
        imgW: Int,
        imgH: Int,
        bounds: BoardBounds,
        vRow: Int,
        vCol: Int,
        maskedRect: BoardBounds? = null
    ): SquareFeatures {
        val sqW = bounds.width / 8f
        val sqH = bounds.height / 8f
        val x0 = (bounds.left + vCol * sqW).toInt().coerceIn(0, imgW - 1)
        val y0 = (bounds.top + vRow * sqH).toInt().coerceIn(0, imgH - 1)
        val x1 = (bounds.left + (vCol + 1) * sqW).toInt().coerceIn(x0 + 2, imgW)
        val y1 = (bounds.top + (vRow + 1) * sqH).toInt().coerceIn(y0 + 2, imgH)
        val cellW = x1 - x0
        val cellH = y1 - y0
        val cx = (x0 + x1) / 2
        val cy = (y0 + y1) / 2
        if (isInsideMask(cx, cy, maskedRect)) {
            return SquareFeatures(
                bgRgb = floatArrayOf(128f, 128f, 128f),
                fgRatio = 0f,
                edgeDensity = 0f,
                lumStdDev = 0f,
                fillLumP70 = 128f,
                fillLumMedian = 128f,
                fillSampleCount = 0,
                heightSpan = 0f,
                widthSpan = 0f,
                wTop = 0f,
                wUpperMid = 0f,
                wLowerMid = 0f,
                wBase = 0f,
                topMass = 0f,
                midMass = 0f,
                botMass = 0f,
                asymX = 0f,
                topSpreadRatio = 0f,
                isUniformHighlight = true,
                isMasked = true
            )
        }

        // Sample THIS square's own inner-border ring (6%..12% inset) -> IMMUNE to last-move yellow/green highlights!
        val bR = ArrayList<Float>(64)
        val bG = ArrayList<Float>(64)
        val bB = ArrayList<Float>(64)
        val ringPadX = kotlin.math.max(1, (cellW * 0.08f).toInt())
        val ringPadY = kotlin.math.max(1, (cellH * 0.08f).toInt())
        val rx0 = (x0 + ringPadX).coerceIn(0, imgW - 1)
        val rx1 = (x1 - ringPadX - 1).coerceIn(rx0, imgW - 1)
        val ry0 = (y0 + ringPadY).coerceIn(0, imgH - 1)
        val ry1 = (y1 - ringPadY - 1).coerceIn(ry0, imgH - 1)
        val ringStep = kotlin.math.max(1, kotlin.math.min(cellW, cellH) / 14)

        var rx = rx0
        while (rx <= rx1) {
            // Top & bottom border strips (skip tiny bottom-right/top-left coordinate corners)
            val cTop = argb[ry0 * imgW + rx]
            bR += ((cTop ushr 16) and 0xFF).toFloat()
            bG += ((cTop ushr 8) and 0xFF).toFloat()
            bB += (cTop and 0xFF).toFloat()
            val cBot = argb[ry1 * imgW + rx]
            bR += ((cBot ushr 16) and 0xFF).toFloat()
            bG += ((cBot ushr 8) and 0xFF).toFloat()
            bB += (cBot and 0xFF).toFloat()
            rx += ringStep
        }
        var ry = ry0
        while (ry <= ry1) {
            val cLeft = argb[ry * imgW + rx0]
            bR += ((cLeft ushr 16) and 0xFF).toFloat()
            bG += ((cLeft ushr 8) and 0xFF).toFloat()
            bB += (cLeft and 0xFF).toFloat()
            val cRight = argb[ry * imgW + rx1]
            bR += ((cRight ushr 16) and 0xFF).toFloat()
            bG += ((cRight ushr 8) and 0xFF).toFloat()
            bB += (cRight and 0xFF).toFloat()
            ry += ringStep
        }

        val bgRgb = floatArrayOf(median(bR), median(bG), median(bB))
        val bgLum = rgbLum(bgRgb)

        // Inner piece analysis box (avoid square border lines while preserving full Cburnett piece height)
        val ix0 = (x0 + (cellW * 0.11f).toInt()).coerceIn(0, imgW - 1)
        val ix1 = (x1 - (cellW * 0.11f).toInt()).coerceIn(ix0 + 1, imgW)
        val iy0 = (y0 + (cellH * 0.05f).toInt()).coerceIn(0, imgH - 1)
        val iy1 = (y1 - (cellH * 0.05f).toInt()).coerceIn(iy0 + 1, imgH)
        val innerW = ix1 - ix0
        val innerH = iy1 - iy0
        val step = kotlin.math.max(1, kotlin.math.min(innerW, innerH) / 28)

        var total = 0
        var fgCount = 0
        var edgeCount = 0
        var lumSum = 0.0
        var lumSqSum = 0.0

        val interiorFillLums = ArrayList<Float>(128)
        val allFgLums = ArrayList<Float>(128)

        val sliceMinX = IntArray(4) { innerW }
        val sliceMaxX = IntArray(4) { -1 }
        val sliceFg = IntArray(4)
        var topFg = 0; var midFg = 0; var botFg = 0
        var topTot = 0; var midTot = 0; var botTot = 0
        var leftFg = 0; var rightFg = 0
        var minY = innerH; var maxY = -1
        var minX = innerW; var maxX = -1

        val fgColorThresh = 24f

        var y = iy0
        while (y < iy1) {
            val ryLocal = y - iy0
            val relY = ryLocal.toFloat() / innerH
            val slice = when {
                relY < 0.22f -> 0
                relY < 0.46f -> 1
                relY < 0.72f -> 2
                else -> 3
            }
            var x = ix0
            while (x < ix1) {
                val rxLocal = x - ix0
                val idx = y * imgW + x
                val c = argb[idx]
                val r = ((c ushr 16) and 0xFF).toFloat()
                val g = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()
                val pLum = lum[idx]
                lumSum += pLum
                lumSqSum += pLum * pLum

                val gx = if (x + 1 < imgW) kotlin.math.abs(lum[idx + 1] - pLum) else 0f
                val gy = if (y + 1 < imgH) kotlin.math.abs(lum[idx + imgW] - pLum) else 0f
                val grad = gx + gy
                if (grad > 34f) edgeCount++

                val distBg = colorDist(r, g, b, bgRgb[0], bgRgb[1], bgRgb[2])
                val isFg = distBg > fgColorThresh

                total++
                when {
                    relY < 0.34f -> topTot++
                    relY < 0.67f -> midTot++
                    else -> botTot++
                }

                if (isFg) {
                    fgCount++
                    allFgLums += pLum
                    // Strictly sample INTERIOR pixels (not black ink outlines!) for piece color detection!
                    if (grad < 24f) interiorFillLums += pLum

                    if (ryLocal < minY) minY = ryLocal
                    if (ryLocal > maxY) maxY = ryLocal
                    if (rxLocal < minX) minX = rxLocal
                    if (rxLocal > maxX) maxX = rxLocal
                    if (rxLocal < innerW / 2) leftFg++ else rightFg++

                    sliceFg[slice]++
                    if (rxLocal < sliceMinX[slice]) sliceMinX[slice] = rxLocal
                    if (rxLocal > sliceMaxX[slice]) sliceMaxX[slice] = rxLocal

                    when {
                        relY < 0.34f -> topFg++
                        relY < 0.67f -> midFg++
                        else -> botFg++
                    }
                }
                x += step
            }
            y += step
        }

        val fgRatio = if (total == 0) 0f else fgCount.toFloat() / total
        val edgeDensity = if (total == 0) 0f else edgeCount.toFloat() / total
        val meanLum = if (total == 0) bgLum.toDouble() else lumSum / total
        val variance = if (total == 0) 0.0 else (lumSqSum / total) - (meanLum * meanLum)
        val lumStdDev = kotlin.math.sqrt(variance.coerceAtLeast(0.0)).toFloat()

        // Prefer non-edge interior fill luminance (so Cburnett white pieces with black outlines stay WHITE
        // and Cburnett black pieces with thin white inner lines stay BLACK!)
        val colorSource = if (interiorFillLums.size >= 6) interiorFillLums else allFgLums
        colorSource.sort()
        val fillP70 = if (colorSource.isNotEmpty()) colorSource[(colorSource.size * 7 / 10).coerceAtMost(colorSource.lastIndex)] else bgLum
        val fillMedian = if (colorSource.isNotEmpty()) colorSource[colorSource.size / 2] else bgLum
        val darkFillRatio = if (colorSource.isNotEmpty()) {
            colorSource.count { it < 95f }.toFloat() / colorSource.size.toFloat()
        } else 0f
        val brightFillRatio = if (colorSource.isNotEmpty()) {
            colorSource.count { it > 180f }.toFloat() / colorSource.size.toFloat()
        } else 0f

        val hSpan = if (fgCount > 0 && maxY >= minY) (maxY - minY + 1).toFloat() / innerH else 0f
        val wSpan = if (fgCount > 0 && maxX >= minX) (maxX - minX + 1).toFloat() / innerW else 0f
        val wTop = if (sliceFg[0] > 0) (sliceMaxX[0] - sliceMinX[0] + 1).toFloat() / innerW else 0f
        val wUpperMid = if (sliceFg[1] > 0) (sliceMaxX[1] - sliceMinX[1] + 1).toFloat() / innerW else 0f
        val wLowerMid = if (sliceFg[2] > 0) (sliceMaxX[2] - sliceMinX[2] + 1).toFloat() / innerW else 0f
        val wBase = if (sliceFg[3] > 0) (sliceMaxX[3] - sliceMinX[3] + 1).toFloat() / innerW else 0f

        val topMass = if (topTot == 0) 0f else topFg.toFloat() / topTot
        val midMass = if (midTot == 0) 0f else midFg.toFloat() / midTot
        val botMass = if (botTot == 0) 0f else botFg.toFloat() / botTot
        val asymX = if (fgCount == 0) 0f else kotlin.math.abs(leftFg - rightFg).toFloat() / fgCount
        val topSpread = if (wBase > 0.05f) wTop / wBase else 0f

        // Detect flat/solid highlighted squares (e.g., yellow e2 last-move highlight)
        val isUniformHighlight = lumStdDev < 8f && edgeDensity < 0.025f

        return SquareFeatures(
            bgRgb = bgRgb,
            fgRatio = fgRatio,
            edgeDensity = edgeDensity,
            lumStdDev = lumStdDev,
            fillLumP70 = fillP70,
            fillLumMedian = fillMedian,
            fillSampleCount = colorSource.size,
            heightSpan = hSpan,
            widthSpan = wSpan,
            wTop = wTop,
            wUpperMid = wUpperMid,
            wLowerMid = wLowerMid,
            wBase = wBase,
            topMass = topMass,
            midMass = midMass,
            botMass = botMass,
            asymX = asymX,
            topSpreadRatio = topSpread,
            isUniformHighlight = isUniformHighlight,
            darkFillRatio = darkFillRatio,
            brightFillRatio = brightFillRatio,
            isMasked = false
        )
    }

    // --- 3. First-Class EMPTY Check + 13-Class Softmax Feature Classifier ---

    private fun isSquareOccupied(st: SquareFeatures): Boolean {
        // ANTI-PHANTOM-ROOK GUARANTEE:
        // Solid uniform or highlighted squares (zero internal edges or near-100% fill) are ALWAYS empty!
        if (st.isUniformHighlight) return false
        if (st.fgRatio < 0.055f) return false
        if (st.fgRatio > 0.84f && st.edgeDensity < 0.10f) return false
        if (st.edgeDensity < 0.032f && st.lumStdDev < 14f) return false
        if (st.heightSpan < 0.28f || st.widthSpan < 0.20f) return false
        return true
    }

    private fun computeAdaptivePieceColorThreshold(fillLums: List<Float>): Float {
        if (fillLums.size < 4) return 140f
        val sorted = fillLums.sorted()
        val lo = sorted[sorted.size / 6]
        val hi = sorted[(sorted.size * 5) / 6]
        return if (hi - lo >= 55f) {
            ((lo + hi) * 0.5f).coerceIn(105f, 185f)
        } else {
            142f
        }
    }

    private fun classifySquare13(
        st: SquareFeatures,
        occupied: Boolean,
        colorSplitLum: Float,
        maxBoardPieceH: Float = 0.88f
    ): SquareClassification {
        if (st.isMasked) {
            return SquareClassification(com.example.chess.engine.PieceCode.EMPTY, 0.15f, false)
        }
        if (!occupied) {
            val flatness = (1f - (st.edgeDensity / 0.06f).coerceIn(0f, 1f)) * 0.5f +
                (1f - (st.fgRatio / 0.10f).coerceIn(0f, 1f)) * 0.5f
            val emptyConf = (0.78f + flatness * 0.20f).coerceIn(0.75f, 0.98f)
            return SquareClassification(com.example.chess.engine.PieceCode.EMPTY, emptyConf, false)
        }

        // Color classification using interior bright-vs-dark fill balance + median interior luminance
        // (avoids white inner SVG highlights flipping Cburnett BLACK pieces to WHITE!)
        val fillDelta = st.brightFillRatio - st.darkFillRatio
        val isWhite = when {
            fillDelta > 0.14f -> true
            fillDelta < -0.14f -> false
            else -> st.fillLumMedian >= colorSplitLum
        }
        val color = if (isWhite) com.example.chess.engine.PieceColor.WHITE else com.example.chess.engine.PieceColor.BLACK
        val colorDistFromSplit = kotlin.math.abs(st.fillLumMedian - colorSplitLum)
        val colorProb = (0.55f + (kotlin.math.abs(fillDelta) * 0.40f + colorDistFromSplit / 160f).coerceIn(0f, 0.44f)).coerceIn(0.55f, 0.99f)

        // Normalize piece height against the tallest piece detected on THIS board
        val normScale = maxBoardPieceH.coerceIn(0.68f, 1.0f)
        val h = (st.heightSpan / normScale).coerceIn(0.35f, 1.02f)
        val t = st.wTop
        val um = st.wUpperMid
        val lm = st.wLowerMid
        val b = st.wBase
        val tm = st.topMass
        val asy = st.asymX
        val spread = st.topSpreadRatio

        // Prototype scores (relative height + silhouette mass/width profile — prevents King catch-all!)
        val pawnScore = -sq(h - 0.68f) * 7.5f - sq(tm - 0.08f) * 10f - sq(t - 0.22f) * 6.5f - sq(lm - 0.48f) * 4f - sq(asy - 0.02f) * 8f
        val knightScore = -sq(h - 0.86f) * 4.5f - sq(asy - 0.18f) * 14f - sq(um - 0.60f) * 4.5f - sq(t - 0.44f) * 4f
        val bishopScore = -sq(h - 0.90f) * 4.5f - sq(t - 0.30f) * 8f - sq(um - 0.48f) * 4.5f - sq(spread - 0.46f) * 4f - sq(asy - 0.03f) * 6f
        val rookScore = -sq(h - 0.80f) * 5.0f - sq(t - 0.60f) * 7.5f - sq(spread - 0.90f) * 6f - sq(kotlin.math.abs(t - b)) * 5.5f - sq(tm - 0.28f) * 5.5f
        val queenScore = -sq(h - 0.94f) * 5.0f - sq(t - 0.72f) * 7.5f - sq(spread - 1.02f) * 4.5f - sq(tm - 0.32f) * 5f - sq(asy - 0.03f) * 6f
        val kingScore = -sq(h - 0.97f) * 6.5f - sq(t - 0.38f) * 7f - sq(um - 0.62f) * 5.5f - sq(tm - 0.24f) * 5.5f - sq(asy - 0.03f) * 7f

        val logits = floatArrayOf(pawnScore, knightScore, bishopScore, rookScore, queenScore, kingScore)
        val types = arrayOf(
            com.example.chess.engine.PieceType.PAWN,
            com.example.chess.engine.PieceType.KNIGHT,
            com.example.chess.engine.PieceType.BISHOP,
            com.example.chess.engine.PieceType.ROOK,
            com.example.chess.engine.PieceType.QUEEN,
            com.example.chess.engine.PieceType.KING
        )

        // Softmax across the 6 piece types (combined with color confidence for full 13-class confidence)
        val maxLogit = logits.maxOrNull() ?: 0f
        var sumExp = 0.0
        val exps = DoubleArray(6) { i ->
            val e = kotlin.math.exp((logits[i] - maxLogit) * 2.2).coerceIn(0.0, 1e6)
            sumExp += e
            e
        }
        var bestIdx = 0
        for (i in 1 until 6) {
            if (exps[i] > exps[bestIdx]) bestIdx = i
        }
        val typeProb = if (sumExp > 0.0) (exps[bestIdx] / sumExp).toFloat() else 0.2f
        val finalConf = (typeProb * colorProb).coerceIn(0.18f, 0.96f)

        return SquareClassification(
            pieceCode = com.example.chess.engine.PieceCode.of(color, types[bestIdx]),
            confidence = finalConf,
            isPieceCandidate = true
        )
    }

    // --- 4. Orientation & Strict Chess Position Validation ---

    private fun detectWhiteOnBottom(visualPieces: IntArray): Boolean {
        var topWhiteBalance = 0
        var bottomWhiteBalance = 0
        for (vr in 0 until 2) {
            for (vc in 0 until 8) {
                val p = visualPieces[vr * 8 + vc]
                if (com.example.chess.engine.PieceCode.isWhite(p)) topWhiteBalance++
                if (com.example.chess.engine.PieceCode.isBlack(p)) topWhiteBalance--
            }
        }
        for (vr in 6 until 8) {
            for (vc in 0 until 8) {
                val p = visualPieces[vr * 8 + vc]
                if (com.example.chess.engine.PieceCode.isWhite(p)) bottomWhiteBalance++
                if (com.example.chess.engine.PieceCode.isBlack(p)) bottomWhiteBalance--
            }
        }
        return bottomWhiteBalance >= topWhiteBalance
    }

    fun validatePosition(board: IntArray): PositionValidationResult {
        val issues = mutableListOf<String>()
        var wK = 0; var bK = 0
        var wP = 0; var bP = 0
        var wQ = 0; var bQ = 0
        var wR = 0; var bR = 0
        var wB = 0; var bB = 0
        var wN = 0; var bN = 0
        var wTotal = 0; var bTotal = 0
        var empty = 0
        var wKingSq = -1; var bKingSq = -1

        for (sq in 0 until 64) {
            val rank = sq ushr 3
            val p = board[sq]
            if (p == com.example.chess.engine.PieceCode.EMPTY) {
                empty++
                continue
            }
            if (com.example.chess.engine.PieceCode.isWhite(p)) wTotal++ else bTotal++
            when (p) {
                com.example.chess.engine.PieceCode.W_KING -> { wK++; wKingSq = sq }
                com.example.chess.engine.PieceCode.B_KING -> { bK++; bKingSq = sq }
                com.example.chess.engine.PieceCode.W_PAWN -> {
                    wP++
                    if (rank == 0 || rank == 7) issues += "White pawn on illegal rank ${rank + 1}"
                }
                com.example.chess.engine.PieceCode.B_PAWN -> {
                    bP++
                    if (rank == 0 || rank == 7) issues += "Black pawn on illegal rank ${rank + 1}"
                }
                com.example.chess.engine.PieceCode.W_QUEEN -> wQ++
                com.example.chess.engine.PieceCode.B_QUEEN -> bQ++
                com.example.chess.engine.PieceCode.W_ROOK -> wR++
                com.example.chess.engine.PieceCode.B_ROOK -> bR++
                com.example.chess.engine.PieceCode.W_BISHOP -> wB++
                com.example.chess.engine.PieceCode.B_BISHOP -> bB++
                com.example.chess.engine.PieceCode.W_KNIGHT -> wN++
                com.example.chess.engine.PieceCode.B_KNIGHT -> bN++
            }
        }

        if (wK != 1) issues += "Expected 1 White king (found $wK)"
        if (bK != 1) issues += "Expected 1 Black king (found $bK)"
        if (wP > 8) issues += "Too many White pawns ($wP)"
        if (bP > 8) issues += "Too many Black pawns ($bP)"
        if (wTotal > 16) issues += "Too many White pieces ($wTotal)"
        if (bTotal > 16) issues += "Too many Black pieces ($bTotal)"

        // Promotion-aware extra piece check
        val wPromotions = (wQ - 1).coerceAtLeast(0) + (wR - 2).coerceAtLeast(0) +
            (wB - 2).coerceAtLeast(0) + (wN - 2).coerceAtLeast(0)
        val bPromotions = (bQ - 1).coerceAtLeast(0) + (bR - 2).coerceAtLeast(0) +
            (bB - 2).coerceAtLeast(0) + (bN - 2).coerceAtLeast(0)
        if (wPromotions > (8 - wP).coerceAtLeast(0)) issues += "Unrealistic White piece counts (R:$wR Q:$wQ)"
        if (bPromotions > (8 - bP).coerceAtLeast(0)) issues += "Unrealistic Black piece counts (r:$bR q:$bQ)"

        if (wKingSq >= 0 && bKingSq >= 0) {
            val dr = kotlin.math.abs((wKingSq ushr 3) - (bKingSq ushr 3))
            val df = kotlin.math.abs((wKingSq and 7) - (bKingSq and 7))
            if (dr <= 1 && df <= 1) issues += "Kings cannot be adjacent"
        }

        return PositionValidationResult(
            isValid = issues.isEmpty(),
            whiteKings = wK,
            blackKings = bK,
            whitePieces = wTotal,
            blackPieces = bTotal,
            emptySquares = empty,
            issues = issues.distinct().take(4)
        )
    }

    private fun buildFenFromBoard(board: IntArray, sideToMove: com.example.chess.engine.PieceColor): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val p = board[(rank shl 3) or file]
                if (p == com.example.chess.engine.PieceCode.EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(com.example.chess.engine.PieceCode.toFenChar(p))
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        var castling = 0
        if (board[4] == com.example.chess.engine.PieceCode.W_KING) {
            if (board[7] == com.example.chess.engine.PieceCode.W_ROOK) castling = castling or com.example.chess.engine.CastlingMask.WHITE_KING
            if (board[0] == com.example.chess.engine.PieceCode.W_ROOK) castling = castling or com.example.chess.engine.CastlingMask.WHITE_QUEEN
        }
        if (board[60] == com.example.chess.engine.PieceCode.B_KING) {
            if (board[63] == com.example.chess.engine.PieceCode.B_ROOK) castling = castling or com.example.chess.engine.CastlingMask.BLACK_KING
            if (board[56] == com.example.chess.engine.PieceCode.B_ROOK) castling = castling or com.example.chess.engine.CastlingMask.BLACK_QUEEN
        }
        val castleStr = buildString {
            if ((castling and com.example.chess.engine.CastlingMask.WHITE_KING) != 0) append('K')
            if ((castling and com.example.chess.engine.CastlingMask.WHITE_QUEEN) != 0) append('Q')
            if ((castling and com.example.chess.engine.CastlingMask.BLACK_KING) != 0) append('k')
            if ((castling and com.example.chess.engine.CastlingMask.BLACK_QUEEN) != 0) append('q')
        }.ifEmpty { "-" }

        sb.append(if (sideToMove == com.example.chess.engine.PieceColor.WHITE) " w " else " b ")
        sb.append(castleStr).append(" - 0 1")
        return sb.toString()
    }

    private fun computeBoardFingerprint(lum: FloatArray, imgW: Int, b: BoardBounds): Long {
        var h = 1125899906842597L
        val sqW = b.width / 8f
        val sqH = b.height / 8f
        val imgH = lum.size / imgW
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val cx = (b.left + (c + 0.5f) * sqW).toInt().coerceIn(0, imgW - 1)
                val cy = (b.top + (r + 0.5f) * sqH).toInt().coerceIn(0, imgH - 1)
                val bucket = (lum[cy * imgW + cx] / 16f).toInt()
                h = 31L * h + bucket
            }
        }
        return h
    }

    private fun detectThemeHint(light: FloatArray, dark: FloatArray): String {
        val dr = dark[0]; val dg = dark[1]; val db = dark[2]
        return when {
            dg > dr + 18f && dg > db + 14f -> "Classic Green"
            db > dr + 20f && db > dg + 6f -> "Ocean / Periwinkle"
            dr > db + 35f && dg > db + 12f -> "Tournament Wood"
            kotlin.math.abs(dr - dg) < 16f && kotlin.math.abs(dg - db) < 16f -> "Slate / Monochrome"
            else -> "Custom Theme"
        }
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 128f
        val sorted = values.sorted()
        val m = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[m] else (sorted[m - 1] + sorted[m]) * 0.5f
    }

    private fun rgbLum(rgb: FloatArray): Float = 0.299f * rgb[0] + 0.587f * rgb[1] + 0.114f * rgb[2]

    private fun colorDist(a: FloatArray, b: FloatArray): Float =
        colorDist(a[0], a[1], a[2], b[0], b[1], b[2])

    private fun colorDist(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float {
        val dr = r1 - r2
        val dg = g1 - g2
        val db = b1 - b2
        return kotlin.math.sqrt(dr * dr + dg * dg + db * db)
    }

    private fun sq(v: Float): Float = v * v

    private fun emptyFailure(msg: String): DetectedBoardResult = DetectedBoardResult(
        detected = false,
        boardArray = IntArray(64),
        fen = "",
        bounds = null,
        whiteOnBottom = true,
        overallConfidence = 0f,
        squareConfidences = emptyList(),
        boardThemeHint = "None",
        positionFingerprint = 0L,
        statusMessage = msg,
        confidenceBreakdown = BoardConfidenceBreakdown(),
        validation = null,
        isCacheHit = false
    )
}
