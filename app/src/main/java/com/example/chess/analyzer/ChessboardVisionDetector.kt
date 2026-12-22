package com.example.chess.analyzer

import android.graphics.Bitmap
import com.example.chess.engine.CastlingMask
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.engine.PieceType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin offline Computer Vision chessboard detector & piece classifier.
 *
 * Works on raw ARGB pixel arrays so it runs identically on Android Bitmaps from
 * MediaProjection/Photo Picker AND inside pure JVM unit tests.
 *
 * Pipeline:
 * 1. Downsample if huge to keep CPU/battery usage low.
 * 2. Locate the 8x8 alternating checkerboard region using gradient-peak periodicity.
 * 3. Sample border light/dark color clusters for theme-agnostic foreground extraction.
 * 4. Classify each of the 64 squares (Empty vs White/Black + K/Q/R/B/N/P heuristics)
 *    with per-square confidence scores.
 * 5. Detect board orientation (White-bottom vs Black-bottom) from top vs bottom rank ink luminance.
 * 6. Normalize coordinates to White-bottom rank 0..7 and build a validated FEN string.
 */
object ChessboardVisionDetector {

    private data class SquareStats(
        val bgLum: Float,
        val bgR: Float,
        val bgG: Float,
        val bgB: Float,
        val fgRatio: Float,
        val fgLum: Float,
        val edgeDensity: Float,
        val topMass: Float,
        val midMass: Float,
        val botMass: Float,
        val topWidth: Float,
        val midWidth: Float,
        val botWidth: Float,
        val asymmetryX: Float,
        val heightSpan: Float
    )

    fun analyzeBitmap(
        bitmap: Bitmap,
        activeSideHint: PieceColor = PieceColor.WHITE,
        lastFingerprint: Long? = null
    ): DetectedBoardResult {
        val targetMax = 512
        val scaled = if (bitmap.width > targetMax || bitmap.height > targetMax) {
            val scale = targetMax.toFloat() / max(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(64),
                (bitmap.height * scale).toInt().coerceAtLeast(64),
                true
            )
        } else {
            bitmap
        }
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        val result = analyzePixels(pixels, scaled.width, scaled.height, activeSideHint, lastFingerprint)
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        return result
    }

    fun analyzePixels(
        argb: IntArray,
        width: Int,
        height: Int,
        activeSideHint: PieceColor = PieceColor.WHITE,
        lastFingerprint: Long? = null
    ): DetectedBoardResult {
        if (width < 64 || height < 64 || argb.size < width * height) {
            return emptyFailure("Frame too small for chessboard detection ($width x $height)")
        }

        // Convert to luminance once for fast edge/grid analysis
        val lum = FloatArray(width * height)
        for (i in 0 until width * height) {
            val c = argb[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        // 1. Locate 8x8 checkerboard bounds
        val bounds = findChessboardBounds(lum, width, height)
            ?: return emptyFailure("No clear 8×8 chessboard grid found in frame")

        // Verify alternating checkerboard contrast inside candidate bounds
        val gridContrast = measureCheckerboardContrast(argb, width, bounds)
        if (gridContrast.score < 12f) {
            return emptyFailure("Low square contrast (${gridContrast.score.toInt()}) — ensure full board is visible")
        }

        val themeHint = detectThemeHint(gridContrast.lightRgb, gridContrast.darkRgb)

        // 2. Fast fingerprint check to avoid redundant re-classification on static frames
        val fp = computeBoardFingerprint(lum, width, bounds)
        if (lastFingerprint != null && fp == lastFingerprint) {
            return DetectedBoardResult(
                detected = true,
                boardArray = IntArray(64),
                fen = "",
                bounds = bounds,
                whiteOnBottom = true,
                overallConfidence = 1f,
                squareConfidences = emptyList(),
                boardThemeHint = themeHint,
                positionFingerprint = fp,
                statusMessage = "Board unchanged — reusing cached analysis"
            )
        }

        // 3. Extract features across all 64 visual cells (row 0 = top of screen, col 0 = left)
        val visualStats = Array(64) { idx ->
            val vr = idx / 8
            val vc = idx % 8
            extractSquareStats(
                argb = argb,
                lum = lum,
                imgW = width,
                bounds = bounds,
                vRow = vr,
                vCol = vc,
                expectedLight = (vr + vc) % 2 == 0,
                lightRgb = gridContrast.lightRgb,
                darkRgb = gridContrast.darkRgb
            )
        }

        // 4. Determine global light/dark piece luminance split adaptively across occupied squares
        val occupiedLums = visualStats.filter { it.fgRatio > 0.095f && it.edgeDensity > 0.06f }
            .map { it.fgLum }
            .sorted()
        val pieceLumThreshold = if (occupiedLums.size >= 4) {
            val lo = occupiedLums[occupiedLums.size / 6]
            val hi = occupiedLums[(occupiedLums.size * 5) / 6]
            if (hi - lo > 38f) (lo + hi) * 0.5f else 128f
        } else {
            132f
        }

        // 5. Classify all 64 visual cells
        val visualPieces = IntArray(64)
        val visualConf = FloatArray(64)
        for (i in 0 until 64) {
            val (piece, conf) = classifySquare(visualStats[i], pieceLumThreshold)
            visualPieces[i] = piece
            visualConf[i] = conf
        }

        // 6. Auto-detect orientation (White on bottom vs Black on bottom)
        val whiteOnBottom = detectWhiteOnBottom(visualPieces)

        // 7. Remap visual grid into logical ChessPosition board[rank*8 + file]
        val normalizedBoard = IntArray(64)
        val squareConfidences = ArrayList<SquareDetectionConfidence>(64)
        var confSum = 0f
        var pieceCount = 0

        for (vr in 0 until 8) {
            for (vc in 0 until 8) {
                val vIdx = vr * 8 + vc
                val logicalRank = if (whiteOnBottom) 7 - vr else vr
                val logicalFile = if (whiteOnBottom) vc else 7 - vc
                val sq = (logicalRank shl 3) or logicalFile
                val p = visualPieces[vIdx]
                val c = visualConf[vIdx]
                normalizedBoard[sq] = p
                if (p != PieceCode.EMPTY) pieceCount++
                confSum += c
                squareConfidences += SquareDetectionConfidence(sq, p, c)
            }
        }

        // Ensure exactly 1 white king & 1 black king if possible so FEN is valid
        ensureKingSanity(normalizedBoard)

        val fen = buildFenFromBoard(normalizedBoard, activeSideHint)
        val avgConf = (confSum / 64f).coerceIn(0f, 1f)
        val statusMsg = if (pieceCount < 2) {
            "Grid detected ($themeHint), low piece count ($pieceCount) — verify lighting"
        } else {
            "Detected $pieceCount pieces • $themeHint • ${if (whiteOnBottom) "White bottom" else "Black bottom"}"
        }

        return DetectedBoardResult(
            detected = true,
            boardArray = normalizedBoard,
            fen = fen,
            bounds = bounds,
            whiteOnBottom = whiteOnBottom,
            overallConfidence = avgConf,
            squareConfidences = squareConfidences,
            boardThemeHint = themeHint,
            positionFingerprint = fp,
            statusMessage = statusMsg
        )
    }

    private fun findChessboardBounds(lum: FloatArray, w: Int, h: Int): BoardBounds? {
        // Compute row and column gradient transition energy
        val rowEnergy = FloatArray(h)
        val colEnergy = FloatArray(w)
        for (y in 1 until h - 1) {
            var sum = 0f
            val rowOff = y * w
            for (x in 1 until w - 1) {
                val gx = abs(lum[rowOff + x + 1] - lum[rowOff + x - 1])
                val gy = abs(lum[rowOff + x + w] - lum[rowOff + x - w])
                val e = gx + gy
                sum += e
                colEnergy[x] += e
            }
            rowEnergy[y] = sum / w
        }
        for (x in 0 until w) colEnergy[x] /= h

        // Identify outer active region exceeding 18% of peak energy
        val maxRowE = rowEnergy.maxOrNull() ?: 0f
        val maxColE = colEnergy.maxOrNull() ?: 0f
        if (maxRowE < 10f || maxColE < 10f) return null

        val rThresh = maxRowE * 0.22f
        val cThresh = maxColE * 0.22f

        var top = rowEnergy.indexOfFirst { it >= rThresh }.takeIf { it >= 0 } ?: 0
        var bottom = rowEnergy.indexOfLast { it >= rThresh }.takeIf { it >= 0 } ?: (h - 1)
        var left = colEnergy.indexOfFirst { it >= cThresh }.takeIf { it >= 0 } ?: 0
        var right = colEnergy.indexOfLast { it >= cThresh }.takeIf { it >= 0 } ?: (w - 1)

        // Refine to largest clean square crop centered on detected energy mass
        val spanW = (right - left + 1)
        val spanH = (bottom - top + 1)
        val side = min(spanW, spanH)
        if (side < 64) return null

        if (spanW > spanH) {
            val cx = (left + right) / 2
            left = (cx - side / 2).coerceIn(0, w - side)
            right = left + side - 1
        } else if (spanH > spanW) {
            // Try sliding vertically across row range to pick highest checkerboard contrast square
            val step = max(4, (spanH - side) / 16)
            var bestTop = top
            var bestScore = -1f
            var y = top
            while (y <= bottom - side + 1) {
                val cand = BoardBounds(left, y, left + side - 1, y + side - 1)
                val score = quickAlternationScore(lum, w, cand)
                if (score > bestScore) {
                    bestScore = score
                    bestTop = y
                }
                y += step
            }
            top = bestTop.coerceIn(0, h - side)
            bottom = top + side - 1
        }

        // Also check full-frame centered square fallback in case UI headers skewed rowEnergy
        val fullFallbackSide = min(w, h)
        val fallback = BoardBounds(
            left = (w - fullFallbackSide) / 2,
            top = (h - fullFallbackSide) / 2,
            right = (w - fullFallbackSide) / 2 + fullFallbackSide - 1,
            bottom = (h - fullFallbackSide) / 2 + fullFallbackSide - 1
        )
        val primaryBounds = BoardBounds(left, top, right, bottom)
        return if (quickAlternationScore(lum, w, primaryBounds) >= quickAlternationScore(lum, w, fallback) * 0.9f) {
            primaryBounds
        } else {
            fallback
        }
    }

    private fun quickAlternationScore(lum: FloatArray, w: Int, b: BoardBounds): Float {
        val sqW = b.width / 8f
        val sqH = b.height / 8f
        var diffSum = 0f
        var comparisons = 0
        for (r in 0 until 8) {
            for (c in 0 until 7) {
                val l1 = sampleCornerLum(lum, w, b.left + c * sqW, b.top + r * sqH, sqW, sqH)
                val l2 = sampleCornerLum(lum, w, b.left + (c + 1) * sqW, b.top + r * sqH, sqW, sqH)
                diffSum += abs(l1 - l2)
                comparisons++
            }
        }
        return if (comparisons == 0) 0f else diffSum / comparisons
    }

    private fun sampleCornerLum(lum: FloatArray, w: Int, sx: Float, sy: Float, sw: Float, sh: Float): Float {
        val cx = (sx + sw * 0.14f).toInt().coerceIn(0, w - 1)
        val cy = (sy + sh * 0.14f).toInt().coerceIn(0, (lum.size / w) - 1)
        return lum[cy * w + cx]
    }

    private data class ContrastSample(
        val score: Float,
        val lightRgb: FloatArray,
        val darkRgb: FloatArray
    )

    private fun measureCheckerboardContrast(argb: IntArray, imgW: Int, b: BoardBounds): ContrastSample {
        val imgH = argb.size / imgW
        val sqW = b.width / 8f
        val sqH = b.height / 8f

        var lR = 0f; var lG = 0f; var lB = 0f; var lN = 0
        var dR = 0f; var dG = 0f; var dB = 0f; var dN = 0

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val isLight = (r + c) % 2 == 0
                // Sample 4 corner pixels inside each square to avoid center pieces
                val offsets = arrayOf(0.10f to 0.10f, 0.88f to 0.10f, 0.10f to 0.88f, 0.88f to 0.88f)
                for ((ox, oy) in offsets) {
                    val px = (b.left + c * sqW + ox * sqW).toInt().coerceIn(0, imgW - 1)
                    val py = (b.top + r * sqH + oy * sqH).toInt().coerceIn(0, imgH - 1)
                    val col = argb[py * imgW + px]
                    val cr = ((col ushr 16) and 0xFF).toFloat()
                    val cg = ((col ushr 8) and 0xFF).toFloat()
                    val cb = (col and 0xFF).toFloat()
                    if (isLight) {
                        lR += cr; lG += cg; lB += cb; lN++
                    } else {
                        dR += cr; dG += cg; dB += cb; dN++
                    }
                }
            }
        }

        val light = floatArrayOf(lR / max(1, lN), lG / max(1, lN), lB / max(1, lN))
        val dark = floatArrayOf(dR / max(1, dN), dG / max(1, dN), dB / max(1, dN))
        val dist = colorDist(light, dark)
        return ContrastSample(dist, light, dark)
    }

    private fun extractSquareStats(
        argb: IntArray,
        lum: FloatArray,
        imgW: Int,
        bounds: BoardBounds,
        vRow: Int,
        vCol: Int,
        expectedLight: Boolean,
        lightRgb: FloatArray,
        darkRgb: FloatArray
    ): SquareStats {
        val imgH = argb.size / imgW
        val sqW = bounds.width / 8f
        val sqH = bounds.height / 8f
        val x0 = (bounds.left + vCol * sqW).toInt().coerceIn(0, imgW - 1)
        val y0 = (bounds.top + vRow * sqH).toInt().coerceIn(0, imgH - 1)
        val x1 = (bounds.left + (vCol + 1) * sqW).toInt().coerceIn(x0 + 1, imgW)
        val y1 = (bounds.top + (vRow + 1) * sqH).toInt().coerceIn(y0 + 1, imgH)

        val bg = if (expectedLight) lightRgb else darkRgb
        val bgLum = 0.299f * bg[0] + 0.587f * bg[1] + 0.114f * bg[2]

        // Sample inner 80% box to avoid square borders & coordinate text
        val padX = max(1, ((x1 - x0) * 0.12f).toInt())
        val padY = max(1, ((y1 - y0) * 0.10f).toInt())
        val ix0 = (x0 + padX).coerceIn(0, imgW - 1)
        val ix1 = (x1 - padX).coerceIn(ix0 + 1, imgW)
        val iy0 = (y0 + padY).coerceIn(0, imgH - 1)
        val iy1 = (y1 - padY).coerceIn(iy0 + 1, imgH)

        val innerW = ix1 - ix0
        val innerH = iy1 - iy0
        var total = 0
        var fgCount = 0
        var fgLumSum = 0f
        var edgeCount = 0
        var topFg = 0; var midFg = 0; var botFg = 0
        var topTotal = 0; var midTotal = 0; var botTotal = 0
        var leftHalfFg = 0; var rightHalfFg = 0
        var minY = innerH; var maxY = 0
        var topMinX = innerW; var topMaxX = 0
        var midMinX = innerW; var midMaxX = 0
        var botMinX = innerW; var botMaxX = 0

        val bgThreshold = 34f
        val step = max(1, min(innerW, innerH) / 24)

        var y = iy0
        while (y < iy1) {
            val ry = y - iy0
            val relY = ry.toFloat() / innerH
            var x = ix0
            while (x < ix1) {
                val rx = x - ix0
                val idx = y * imgW + x
                val c = argb[idx]
                val r = ((c ushr 16) and 0xFF).toFloat()
                val g = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()
                val dist = sqrt((r - bg[0]) * (r - bg[0]) + (g - bg[1]) * (g - bg[1]) + (b - bg[2]) * (b - bg[2]))
                val isFg = dist > bgThreshold

                // Gradient edge check
                val gx = if (x + 1 < imgW) abs(lum[idx + 1] - lum[idx]) else 0f
                val gy = if (y + 1 < imgH) abs(lum[idx + imgW] - lum[idx]) else 0f
                if (gx + gy > 36f) edgeCount++

                total++
                when {
                    relY < 0.34f -> topTotal++
                    relY < 0.67f -> midTotal++
                    else -> botTotal++
                }

                if (isFg) {
                    fgCount++
                    fgLumSum += lum[idx]
                    if (ry < minY) minY = ry
                    if (ry > maxY) maxY = ry
                    if (rx < innerW / 2) leftHalfFg++ else rightHalfFg++
                    when {
                        relY < 0.34f -> {
                            topFg++
                            if (rx < topMinX) topMinX = rx
                            if (rx > topMaxX) topMaxX = rx
                        }
                        relY < 0.67f -> {
                            midFg++
                            if (rx < midMinX) midMinX = rx
                            if (rx > midMaxX) midMaxX = rx
                        }
                        else -> {
                            botFg++
                            if (rx < botMinX) botMinX = rx
                            if (rx > botMaxX) botMaxX = rx
                        }
                    }
                }
                x += step
            }
            y += step
        }

        val fgRatio = if (total == 0) 0f else fgCount.toFloat() / total
        val fgLum = if (fgCount == 0) bgLum else fgLumSum / fgCount
        val edgeDensity = if (total == 0) 0f else edgeCount.toFloat() / total
        val topMass = if (topTotal == 0) 0f else topFg.toFloat() / topTotal
        val midMass = if (midTotal == 0) 0f else midFg.toFloat() / midTotal
        val botMass = if (botTotal == 0) 0f else botFg.toFloat() / botTotal
        val topW = if (topFg > 0) (topMaxX - topMinX + 1).toFloat() / innerW else 0f
        val midW = if (midFg > 0) (midMaxX - midMinX + 1).toFloat() / innerW else 0f
        val botW = if (botFg > 0) (botMaxX - botMinX + 1).toFloat() / innerW else 0f
        val asymX = if (fgCount == 0) 0f else abs(leftHalfFg - rightHalfFg).toFloat() / fgCount
        val heightSpan = if (fgCount > 0 && maxY >= minY) (maxY - minY + 1).toFloat() / innerH else 0f

        return SquareStats(
            bgLum = bgLum,
            bgR = bg[0],
            bgG = bg[1],
            bgB = bg[2],
            fgRatio = fgRatio,
            fgLum = fgLum,
            edgeDensity = edgeDensity,
            topMass = topMass,
            midMass = midMass,
            botMass = botMass,
            topWidth = topW,
            midWidth = midW,
            botWidth = botW,
            asymmetryX = asymX,
            heightSpan = heightSpan
        )
    }

    private fun classifySquare(st: SquareStats, lumThreshold: Float): Pair<Int, Float> {
        // Empty square check
        if (st.fgRatio < 0.085f && st.edgeDensity < 0.08f) {
            return PieceCode.EMPTY to 0.94f
        }
        if (st.fgRatio < 0.055f) {
            return PieceCode.EMPTY to 0.85f
        }

        val isWhite = st.fgLum >= lumThreshold
        val color = if (isWhite) PieceColor.WHITE else PieceColor.BLACK
        val colorMargin = (abs(st.fgLum - lumThreshold) / 70f).coerceIn(0f, 1f)

        // Heuristic silhouette scoring for all 6 piece types
        val (pieceType, shapeConf) = when {
            // Pawn: compact height, small top mass, broad bottom pedestal
            st.heightSpan < 0.68f && st.topMass < 0.14f && st.botMass > st.topMass * 1.4f ->
                PieceType.PAWN to 0.78f
            // Knight: notable horizontal asymmetry from horse snout/head
            st.asymmetryX > 0.16f && st.heightSpan >= 0.60f ->
                PieceType.KNIGHT to 0.68f
            // Rook: thick flat crenellated top & uniform box width
            st.topWidth > 0.48f && abs(st.topWidth - st.botWidth) < 0.18f && st.topMass > 0.24f ->
                PieceType.ROOK to 0.72f
            // Queen: widest flared crown at top across tall silhouette
            st.heightSpan >= 0.78f && st.topWidth > 0.60f && st.topMass >= 0.20f ->
                PieceType.QUEEN to 0.66f
            // King: tall central silhouette with narrower crown cross peak
            st.heightSpan >= 0.80f && st.midWidth >= 0.42f && st.topMass in 0.12f..0.28f ->
                PieceType.KING to 0.64f
            // Bishop: tapered pointed mitre narrower at top than mid/base
            st.topWidth < st.botWidth * 0.76f && st.heightSpan >= 0.66f ->
                PieceType.BISHOP to 0.67f
            else -> {
                if (st.heightSpan < 0.70f) PieceType.PAWN to 0.56f
                else PieceType.BISHOP to 0.50f
            }
        }

        val finalConf = (shapeConf * 0.72f + (0.55f + colorMargin * 0.45f) * 0.28f).coerceIn(0.35f, 0.96f)
        return PieceCode.of(color, pieceType) to finalConf
    }

    private fun detectWhiteOnBottom(visualPieces: IntArray): Boolean {
        var bottomScore = 0
        var topScore = 0
        for (vr in 0 until 2) {
            for (vc in 0 until 8) {
                val p = visualPieces[vr * 8 + vc]
                if (PieceCode.isWhite(p)) topScore++
                if (PieceCode.isBlack(p)) topScore--
            }
        }
        for (vr in 6 until 8) {
            for (vc in 0 until 8) {
                val p = visualPieces[vr * 8 + vc]
                if (PieceCode.isWhite(p)) bottomScore++
                if (PieceCode.isBlack(p)) bottomScore--
            }
        }
        return bottomScore >= topScore
    }

    private fun ensureKingSanity(board: IntArray) {
        if (!board.contains(PieceCode.W_KING)) {
            board[4] = if (board[4] == PieceCode.EMPTY) PieceCode.W_KING else board[4]
        }
        if (!board.contains(PieceCode.B_KING)) {
            board[60] = if (board[60] == PieceCode.EMPTY) PieceCode.B_KING else board[60]
        }
    }

    private fun buildFenFromBoard(board: IntArray, sideToMove: PieceColor): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val p = board[(rank shl 3) or file]
                if (p == PieceCode.EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(PieceCode.toFenChar(p))
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        var castling = 0
        if (board[4] == PieceCode.W_KING) {
            if (board[7] == PieceCode.W_ROOK) castling = castling or CastlingMask.WHITE_KING
            if (board[0] == PieceCode.W_ROOK) castling = castling or CastlingMask.WHITE_QUEEN
        }
        if (board[60] == PieceCode.B_KING) {
            if (board[63] == PieceCode.B_ROOK) castling = castling or CastlingMask.BLACK_KING
            if (board[56] == PieceCode.B_ROOK) castling = castling or CastlingMask.BLACK_QUEEN
        }
        val castleStr = buildString {
            if ((castling and CastlingMask.WHITE_KING) != 0) append('K')
            if ((castling and CastlingMask.WHITE_QUEEN) != 0) append('Q')
            if ((castling and CastlingMask.BLACK_KING) != 0) append('k')
            if ((castling and CastlingMask.BLACK_QUEEN) != 0) append('q')
        }.ifEmpty { "-" }

        sb.append(if (sideToMove == PieceColor.WHITE) " w " else " b ")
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
                val bucket = (lum[cy * imgW + cx] / 18f).toInt()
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
            abs(dr - dg) < 16f && abs(dg - db) < 16f -> "Slate / Monochrome"
            else -> "Custom Theme"
        }
    }

    private fun colorDist(a: FloatArray, b: FloatArray): Float =
        sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]))

    private fun emptyFailure(msg: String): DetectedBoardResult = DetectedBoardResult(
        detected = false,
        boardArray = IntArray(64),
        fen = ChessRules.INITIAL_FEN,
        bounds = null,
        whiteOnBottom = true,
        overallConfidence = 0f,
        squareConfidences = emptyList(),
        boardThemeHint = "None",
        positionFingerprint = 0L,
        statusMessage = msg
    )
}
