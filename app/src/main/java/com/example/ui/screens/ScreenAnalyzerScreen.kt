package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.MoveClassification
import com.example.chess.analyzer.AnalyzerMode
import com.example.chess.analyzer.AnalyzerUiState
import com.example.chess.analyzer.CaptureServiceStatus
import com.example.chess.analyzer.EngineDepthPreset
import com.example.chess.analyzer.PgnReviewEngine
import com.example.chess.analyzer.ScreenAnalyzerController
import com.example.chess.analyzer.ScreenCaptureService
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel

@Composable
fun ScreenAnalyzerScreen(
    state: AnalyzerUiState,
    controller: ScreenAnalyzerController,
    onCopyText: (label: String, text: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh overlay permission state when returning from system Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                controller.refreshOverlayPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Explicit Android MediaProjection user consent launcher
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val svcIntent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_DATA, result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(svcIntent)
            } else {
                context.startService(svcIntent)
            }
        } else {
            controller.onPermissionCancelled()
        }
    }

    // Zero-permission Android Photo Picker for scanning any saved chessboard screenshot
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            controller.scanPickedBitmap(bmp)
        } catch (t: Throwable) {
            controller.showMessage("Could not decode image: ${t.message}")
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val importBinaryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) controller.importStockfishBinary(uri)
    }

    val importNnueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) controller.importNnueFile(uri)
    }

    fun requestScreenCaptureStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Mode selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnalyzerMode.entries.forEach { mode ->
                val selected = state.mode == mode
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .comicPanel(
                            background = if (selected) ArenaColors.ElectricGreen else ArenaColors.SurfaceDark,
                            borderColor = ArenaColors.InkOutline,
                            cornerRadius = 10.dp,
                            borderWidth = 2.dp,
                            shadowOffset = 2.dp
                        )
                        .clickable { controller.setMode(mode) }
                        .padding(horizontal = 13.dp, vertical = 9.dp)
                        .testTag("analyzer_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) ArenaColors.TextOnAccent else ArenaColors.TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        // 2. Fair-Play Guard banner (disable recommendations during rated / competitive play)
        FairPlayGuardCard(
            enabled = state.fairPlayDisableRecommendations,
            onToggle = controller::toggleFairPlayGuard,
            onJumpMode = controller::setMode
        )

        // 3. Interactive Analysis Board + Quick Actions Row
        ScreenAnalyzerBoard(
            position = state.position,
            arrows = state.effectiveArrows,
            arrowAnimNonce = state.arrowAnimNonce,
            flipped = state.boardFlipped,
            uncertainSquares = state.uncertainSquares,
            selectedSquare = state.practiceSelectedSq,
            legalTargets = state.practiceLegalTargets,
            onSquareTap = { sq ->
                when {
                    state.manualEditMode -> controller.onEditSquareTap(sq)
                    state.mode == AnalyzerMode.PRACTICE -> controller.onPracticeSquareTap(sq)
                    else -> Unit
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnalyzerActionChip(
                icon = if (state.showArrows) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                label = if (state.showArrows) "Arrows" else "Hidden",
                active = state.showArrows && !state.fairPlayDisableRecommendations,
                onClick = controller::toggleShowArrows,
                modifier = Modifier.weight(1f).testTag("analyzer_toggle_arrows")
            )
            AnalyzerActionChip(
                icon = Icons.Filled.SwapVert,
                label = "Flip",
                active = state.boardFlipped,
                onClick = controller::toggleFlipBoard,
                modifier = Modifier.weight(1f).testTag("analyzer_flip_board")
            )
            AnalyzerActionChip(
                icon = Icons.Filled.Edit,
                label = if (state.manualEditMode) "Done" else "Edit",
                active = state.manualEditMode,
                onClick = controller::toggleManualEditMode,
                modifier = Modifier.weight(1f).testTag("analyzer_edit_board")
            )
            AnalyzerActionChip(
                icon = Icons.Filled.Refresh,
                label = "Eval",
                active = state.isAnalyzing,
                onClick = controller::analyzeCurrentPosition,
                modifier = Modifier.weight(1f).testTag("analyzer_refresh_eval")
            )
        }

        // Manual correction brush palette when Edit mode is ON
        AnimatedVisibility(visible = state.manualEditMode) {
            ManualCorrectionPalette(
                selectedBrush = state.selectedBrushPiece,
                sideToMove = state.position.sideToMove,
                onSelectBrush = controller::selectBrushPiece,
                onToggleSideToMove = controller::toggleSideToMove
            )
        }

        // 4. Mode-specific panel
        when (state.mode) {
            AnalyzerMode.LIVE_RECOGNITION -> {
                LiveCaptureControlCard(
                    state = state,
                    onStartCapture = ::requestScreenCaptureStart,
                    onPauseCapture = { ScreenCaptureService.sendAction(context, ScreenCaptureService.ACTION_PAUSE) },
                    onResumeCapture = { ScreenCaptureService.sendAction(context, ScreenCaptureService.ACTION_RESUME) },
                    onResyncCapture = { controller.resyncLiveTracking() },
                    onStopCapture = { ScreenCaptureService.sendAction(context, ScreenCaptureService.ACTION_STOP) },
                    onPickPhoto = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
                OverlayControllerCard(
                    state = state,
                    onToggleOverlay = {
                        if (!state.overlayPermissionGranted) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        } else {
                            controller.toggleOverlayDisplay()
                        }
                    },
                    onToggleArrow = controller::toggleOverlayArrow,
                    onToggleBoardBox = controller::toggleOverlayBoardBox,
                    onOpacityChange = controller::setOverlayOpacity
                )
            }

            AnalyzerMode.POSITION_ANALYSIS -> PositionImportCard(
                fenInput = state.fenInput,
                onFenChange = controller::updateFenDraft,
                onApplyFen = { controller.importFen() },
                onLoadStart = { controller.importFen(com.example.chess.engine.ChessRules.INITIAL_FEN) },
                onPickPhoto = {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            )

            AnalyzerMode.PRACTICE -> PracticeModeCard(
                state = state,
                onSelectPuzzle = controller::selectPracticePuzzle,
                onRevealHint = controller::revealPracticeHint
            )

            AnalyzerMode.GAME_REVIEW -> PgnReviewCard(
                state = state,
                onPgnChange = controller::updatePgnInput,
                onRunReview = controller::runPgnReview,
                onLoadSample = { controller.updatePgnInput(PgnReviewEngine.SAMPLE_OPERA_PGN.trim()) },
                onJumpPly = controller::jumpToReviewPly
            )
        }

        // 5. Modern Analysis Dashboard Card
        AnalysisDashboardCard(
            state = state,
            onSelectDepthPreset = controller::setDepthPreset,
            onDepthChange = controller::setCustomDepth,
            onCopyFen = { onCopyText("FEN", state.fenInput) }
        )

        // 6. Stockfish 19 UCI & NNUE Controls + GPL-3.0 License Panel
        StockfishEnginePanel(
            state = state,
            onUpdateSettings = controller::updateStockfishSettings,
            onStopAnalysis = controller::stopAnalysis,
            onClearAnalysis = controller::clearAnalysis,
            onRestartProbe = { controller.probeAndRestartEngine(autoAnalyzeAfter = true) },
            onImportBinary = { importBinaryLauncher.launch(arrayOf("*/*")) },
            onImportNnue = { importNnueLauncher.launch(arrayOf("*/*")) },
            onOpenGplDialog = { controller.setShowGplLicenseDialog(true) }
        )

        Spacer(Modifier.height(18.dp))
    }

    if (state.showGplLicenseDialog) {
        val gplText = remember { controller.loadGplNoticeText() }
        StockfishGplNoticeDialog(
            noticeText = gplText,
            onDismiss = { controller.setShowGplLicenseDialog(false) }
        )
    }
}

@Composable
private fun FairPlayGuardCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onJumpMode: (AnalyzerMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = if (enabled) Color(0xFF2B220B) else ArenaColors.SurfaceDark,
                borderColor = if (enabled) ArenaColors.GoldAccent else ArenaColors.InkOutline,
                cornerRadius = 12.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Fair-play guard",
                    tint = if (enabled) ArenaColors.GoldAccent else ArenaColors.ElectricGreen,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = if (enabled) "Fair-Play Guard ACTIVE" else "Rated / Competitive Play Guard",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (enabled) ArenaColors.GoldAccent else ArenaColors.TextPrimary
                    )
                    Text(
                        text = if (enabled) {
                            "Live eval, arrows & best moves are paused. Use Practice, Game Review, or offline Positions."
                        } else {
                            "Permitted offline practice & analysis mode enabled."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ArenaColors.TextSecondary
                    )
                }
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ArenaColors.TextOnAccent,
                    checkedTrackColor = ArenaColors.GoldAccent
                ),
                modifier = Modifier.testTag("analyzer_fair_play_switch")
            )
        }

        if (enabled) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    AnalyzerMode.PRACTICE to "Puzzles",
                    AnalyzerMode.GAME_REVIEW to "Review PGN",
                    AnalyzerMode.POSITION_ANALYSIS to "Custom FEN"
                ).forEach { (mode, label) ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ArenaColors.SurfaceDark)
                            .border(1.dp, ArenaColors.GoldAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable { onJumpMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.GoldAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCaptureControlCard(
    state: AnalyzerUiState,
    onStartCapture: () -> Unit,
    onPauseCapture: () -> Unit,
    onResumeCapture: () -> Unit,
    onResyncCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onPickPhoto: () -> Unit
) {
    val statusColor = when (state.captureStatus) {
        CaptureServiceStatus.CAPTURING -> ArenaColors.ElectricGreen
        CaptureServiceStatus.PAUSED -> ArenaColors.GoldAccent
        CaptureServiceStatus.INTERRUPTED, CaptureServiceStatus.ERROR -> ArenaColors.DangerRed
        else -> ArenaColors.TextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 14.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.ScreenShare, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                Text("Screen Capture", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                Text(state.captureStatus.label, style = MaterialTheme.typography.labelSmall, color = statusColor)
            }
        }

        val stabilityNote = when {
            state.captureStatus != CaptureServiceStatus.CAPTURING -> ""
            state.stablePositionConfirmed -> " • Stable"
            else -> " • Confirming change (${state.pendingChangeFrames}/2)"
        }
        Text(
            text = "100% local offline processing — frames are never recorded or uploaded. Frames: ${state.capturedFrames}$stabilityNote",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextSecondary
        )

        // Start / Pause / Resume / Stop controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (state.captureStatus) {
                CaptureServiceStatus.CAPTURING -> {
                    Button(
                        onClick = onPauseCapture,
                        colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.GoldAccent, contentColor = ArenaColors.TextOnAccent),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("capture_pause_btn")
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pause")
                    }
                    OutlinedButton(
                        onClick = onResyncCapture,
                        modifier = Modifier.height(48.dp).testTag("capture_resync_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Resync board", tint = ArenaColors.ElectricGreen, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = onStopCapture,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("capture_stop_btn")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, tint = ArenaColors.DangerRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", color = ArenaColors.DangerRed)
                    }
                }

                CaptureServiceStatus.PAUSED -> {
                    Button(
                        onClick = onResumeCapture,
                        colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("capture_resume_btn")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resume")
                    }
                    OutlinedButton(
                        onClick = onStopCapture,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("capture_stop_btn")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, tint = ArenaColors.DangerRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", color = ArenaColors.DangerRed)
                    }
                }

                else -> {
                    Button(
                        onClick = onStartCapture,
                        colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("capture_start_btn")
                    ) {
                        Icon(Icons.Filled.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Share Screen")
                    }
                }
            }
        }

        // Photo Picker screenshot scan
        OutlinedButton(
            onClick = onPickPhoto,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("capture_pick_photo_btn")
        ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = ArenaColors.GoldAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Scan Board Screenshot", color = ArenaColors.TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun OverlayControllerCard(
    state: AnalyzerUiState,
    onToggleOverlay: () -> Unit,
    onToggleArrow: () -> Unit,
    onToggleBoardBox: () -> Unit,
    onOpacityChange: (Float) -> Unit
) {
    val badgeColor = when {
        !state.overlayPermissionGranted -> ArenaColors.GoldAccent
        state.overlayActive -> ArenaColors.ElectricGreen
        else -> ArenaColors.TextSecondary
    }
    val badgeText = when {
        !state.overlayPermissionGranted -> "PERMISSION"
        state.overlayActive -> "ACTIVE"
        else -> "READY"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = if (state.overlayActive) ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                cornerRadius = 14.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Floating Controller Panel",
                    style = MaterialTheme.typography.titleMedium,
                    color = ArenaColors.TextPrimary
                )
                Text(
                    text = "Draggable controls + click-through best-move arrow over other apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(badgeText, style = MaterialTheme.typography.labelSmall, color = badgeColor)
            }
        }

        Button(
            onClick = onToggleOverlay,
            colors = ButtonDefaults.buttonColors(
                containerColor = when {
                    !state.overlayPermissionGranted -> ArenaColors.GoldAccent
                    state.overlayActive -> ArenaColors.DangerRed
                    else -> ArenaColors.ElectricGreen
                },
                contentColor = if (state.overlayActive) Color.White else ArenaColors.TextOnAccent
            ),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("capture_overlay_btn")
        ) {
            Text(
                text = when {
                    !state.overlayPermissionGranted -> "Allow Display Over Other Apps"
                    state.overlayActive -> "Stop Floating Controller"
                    else -> "Launch Floating Controller"
                },
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Best-Move Arrow Overlay", style = MaterialTheme.typography.bodyMedium, color = ArenaColors.TextPrimary)
                Text(
                    text = if (state.fairPlayDisableRecommendations) {
                        "Hidden automatically while Fair-Play Guard is ON."
                    } else {
                        "Draws directly from detected square to target square."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary
                )
            }
            Switch(
                checked = state.overlayArrowEnabled,
                onCheckedChange = { onToggleArrow() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ArenaColors.TextOnAccent,
                    checkedTrackColor = ArenaColors.ElectricGreen
                ),
                modifier = Modifier.testTag("overlay_arrow_switch")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Board Calibration Outline", style = MaterialTheme.typography.bodyMedium, color = ArenaColors.TextPrimary)
                Text(
                    text = "Shows a faint dashed box around the detected 8×8 grid.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary
                )
            }
            Switch(
                checked = state.overlayShowBoardBox,
                onCheckedChange = { onToggleBoardBox() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ArenaColors.TextOnAccent,
                    checkedTrackColor = ArenaColors.TacticalCyan
                ),
                modifier = Modifier.testTag("overlay_box_switch")
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Arrow Opacity", style = MaterialTheme.typography.labelLarge, color = ArenaColors.TextSecondary)
                Text(
                    text = "${(state.overlayOpacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = ArenaColors.ElectricGreen
                )
            }
            Slider(
                value = state.overlayOpacity,
                onValueChange = onOpacityChange,
                valueRange = 0.35f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = ArenaColors.ElectricGreen,
                    activeTrackColor = ArenaColors.ElectricGreen,
                    inactiveTrackColor = ArenaColors.BorderHairline
                ),
                modifier = Modifier.testTag("overlay_opacity_slider")
            )
        }

        Text(
            text = "Tip: Drag the panel header to reposition or tap — to collapse it into a pill. Choose \"Entire screen\" when sharing on Android 14+ for continuous updates. Keep Fair-Play Guard ON during online rated games.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextSecondary
        )
    }
}

@Composable
private fun PositionImportCard(
    fenInput: String,
    onFenChange: (String) -> Unit,
    onApplyFen: () -> Unit,
    onLoadStart: () -> Unit,
    onPickPhoto: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 14.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Import Position (FEN or Screenshot)", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
        OutlinedTextField(
            value = fenInput,
            onValueChange = onFenChange,
            label = { Text("FEN String") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ArenaColors.ElectricGreen,
                unfocusedBorderColor = ArenaColors.BorderHairline,
                focusedTextColor = ArenaColors.TextPrimary,
                unfocusedTextColor = ArenaColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("analyzer_fen_input")
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onApplyFen,
                colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                modifier = Modifier.weight(1f).height(48.dp).testTag("analyzer_apply_fen")
            ) {
                Text("Analyze FEN")
            }
            OutlinedButton(
                onClick = onPickPhoto,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Photo", color = ArenaColors.GoldAccent)
            }
            OutlinedButton(
                onClick = onLoadStart,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Reset", color = ArenaColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun ManualCorrectionPalette(
    selectedBrush: Int,
    sideToMove: PieceColor,
    onSelectBrush: (Int) -> Unit,
    onToggleSideToMove: () -> Unit
) {
    val whiteBrush = listOf(PieceCode.W_KING, PieceCode.W_QUEEN, PieceCode.W_ROOK, PieceCode.W_BISHOP, PieceCode.W_KNIGHT, PieceCode.W_PAWN)
    val blackBrush = listOf(PieceCode.B_KING, PieceCode.B_QUEEN, PieceCode.B_ROOK, PieceCode.B_BISHOP, PieceCode.B_KNIGHT, PieceCode.B_PAWN)
    val glyphs = mapOf(
        PieceCode.EMPTY to "✕",
        PieceCode.W_KING to "♔", PieceCode.W_QUEEN to "♕", PieceCode.W_ROOK to "♖",
        PieceCode.W_BISHOP to "♗", PieceCode.W_KNIGHT to "♘", PieceCode.W_PAWN to "♙",
        PieceCode.B_KING to "♚", PieceCode.B_QUEEN to "♛", PieceCode.B_ROOK to "♜",
        PieceCode.B_BISHOP to "♝", PieceCode.B_KNIGHT to "♞", PieceCode.B_PAWN to "♟"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceElevated,
                borderColor = ArenaColors.GoldAccent,
                cornerRadius = 12.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tap any square to fix piece", style = MaterialTheme.typography.labelLarge, color = ArenaColors.GoldAccent)
            OutlinedButton(onClick = onToggleSideToMove, modifier = Modifier.height(48.dp)) {
                Text("Turn: ${if (sideToMove == PieceColor.WHITE) "White" else "Black"}", color = ArenaColors.TextPrimary, fontSize = 11.sp)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (listOf(PieceCode.EMPTY) + whiteBrush + blackBrush).forEach { code ->
                val active = code == selectedBrush
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) ArenaColors.ElectricGreen.copy(alpha = 0.25f) else ArenaColors.SurfaceDark)
                        .border(1.5.dp, if (active) ArenaColors.ElectricGreen else ArenaColors.BorderHairline, RoundedCornerShape(9.dp))
                        .clickable { onSelectBrush(code) }
                ) {
                    Text(glyphs[code] ?: "?", fontSize = 22.sp, color = ArenaColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun PracticeModeCard(
    state: AnalyzerUiState,
    onSelectPuzzle: (Int) -> Unit,
    onRevealHint: () -> Unit
) {
    val puzzle = PgnReviewEngine.practicePuzzles[state.practiceIndex]
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.GoldAccent,
                cornerRadius = 14.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(puzzle.title, style = MaterialTheme.typography.titleMedium, color = ArenaColors.GoldAccent)
                Text("${puzzle.difficulty} • Solved: ${state.practiceSolvedCount}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
            }
            Row {
                IconButton(onClick = { onSelectPuzzle((state.practiceIndex - 1).coerceAtLeast(0)) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous puzzle", tint = ArenaColors.TextPrimary)
                }
                IconButton(onClick = { onSelectPuzzle((state.practiceIndex + 1).coerceAtMost(PgnReviewEngine.practicePuzzles.lastIndex)) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next puzzle", tint = ArenaColors.TextPrimary)
                }
            }
        }
        Text(puzzle.prompt, style = MaterialTheme.typography.bodyMedium, color = ArenaColors.TextPrimary)
        if (state.practiceShowHint) {
            Text("Hint: ${puzzle.hint}", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TacticalCyan)
        }
        state.practiceFeedback?.let { fb ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (fb.isBest) Color(0xFF0E3835) else Color(0xFF3D1728))
                    .border(1.5.dp, if (fb.isBest) ArenaColors.ElectricGreen else ArenaColors.DangerRed, RoundedCornerShape(9.dp))
                    .padding(10.dp)
            ) {
                Text(fb.message, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextPrimary)
            }
        }
        OutlinedButton(onClick = onRevealHint, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = ArenaColors.GoldAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Show Tactical Hint", color = ArenaColors.GoldAccent)
        }
    }
}

@Composable
private fun PgnReviewCard(
    state: AnalyzerUiState,
    onPgnChange: (String) -> Unit,
    onRunReview: () -> Unit,
    onLoadSample: () -> Unit,
    onJumpPly: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 14.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("PGN Game Review", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
        OutlinedTextField(
            value = state.pgnInput,
            onValueChange = onPgnChange,
            label = { Text("Paste PGN moves") },
            maxLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ArenaColors.ElectricGreen,
                unfocusedBorderColor = ArenaColors.BorderHairline,
                focusedTextColor = ArenaColors.TextPrimary,
                unfocusedTextColor = ArenaColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRunReview,
                enabled = !state.isReviewingPgn,
                colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text(if (state.isReviewingPgn) "Analyzing ${state.reviewProgressPct}%..." else "Analyze Game")
            }
            OutlinedButton(onClick = onLoadSample, modifier = Modifier.height(48.dp)) {
                Text("Sample", color = ArenaColors.GoldAccent)
            }
        }
        if (state.isReviewingPgn) {
            LinearProgressIndicator(
                progress = { state.reviewProgressPct / 100f },
                color = ArenaColors.ElectricGreen,
                trackColor = ArenaColors.SurfaceHighlight,
                modifier = Modifier.fillMaxWidth()
            )
        }
        state.pgnSummaryMessage?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = ArenaColors.GoldAccent)
        }
        if (state.pgnReviewPlies.isNotEmpty()) {
            val active = state.pgnReviewPlies.getOrNull(state.pgnReviewActivePly - 1)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.pgnReviewPlies.forEach { ply ->
                    val selected = ply.plyIndex == state.pgnReviewActivePly
                    val dotColor = when (ply.classification) {
                        MoveClassification.BLUNDER -> ArenaColors.DangerRed
                        MoveClassification.MISTAKE -> ArenaColors.WarnOrange
                        MoveClassification.INACCURACY -> ArenaColors.GoldAccent
                        MoveClassification.BEST -> ArenaColors.ElectricGreen
                        else -> ArenaColors.TextMuted
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) ArenaColors.SurfaceHighlight else ArenaColors.BgDeepNavy)
                            .border(1.dp, if (selected) dotColor else ArenaColors.BorderHairline, RoundedCornerShape(7.dp))
                            .clickable { onJumpPly(ply.plyIndex) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text("${ply.moveNumber}.${ply.san}", style = MaterialTheme.typography.labelSmall, color = dotColor)
                    }
                }
            }
            active?.let { ply ->
                Text(
                    text = "${ply.moveNumber}. ${ply.san} (${ply.classification.label}) — ${ply.explanation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextPrimary
                )
            }
        }
    }
}

@Composable
private fun AnalysisDashboardCard(
    state: AnalyzerUiState,
    onSelectDepthPreset: (EngineDepthPreset) -> Unit,
    onDepthChange: (Int) -> Unit,
    onCopyFen: () -> Unit
) {
    val evalFormatted = MoveAnalyzer.formatEval(state.evalWhiteCp, state.mateInMovesWhite)
    val bestMoveText = if (state.fairPlayDisableRecommendations) {
        "HIDDEN"
    } else {
        state.bestMoveLine?.firstMoveSan ?: "--"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 14.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Analysis Dashboard", style = MaterialTheme.typography.titleMedium, color = ArenaColors.GoldAccent)
            Text(
                text = if (state.isAnalyzing) "THINKING..." else state.outcome.title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.ElectricGreen
            )
        }

        // Section A: BOARD DETECTION
        ComicSectionHeader(title = "BOARD DETECTION", accent = ArenaColors.TacticalCyan)
        val validityColor = if (state.positionValid) ArenaColors.ElectricGreen else ArenaColors.DangerRed
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardStatTile(
                label = "STATUS / VALIDITY",
                value = if (state.positionValid) "Valid" else "Invalid",
                accent = validityColor,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "CONFIDENCE",
                value = if (state.detectionConfidence > 0f) "${(state.detectionConfidence * 100).toInt()}%" else "Manual",
                accent = if (state.positionValid) ArenaColors.TextPrimary else ArenaColors.DangerRed,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardStatTile(
                label = "PIECES / EMPTY",
                value = "${state.pieceCount} / ${state.emptySquareCount}",
                accent = ArenaColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "BOUND / SQ / PC",
                value = if (state.boundaryConfidence > 0f) {
                    "${(state.boundaryConfidence * 100).toInt()}/${(state.squareConfidence * 100).toInt()}/${(state.pieceConfidence * 100).toInt()}%"
                } else "—",
                accent = ArenaColors.GoldAccent,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = state.detectionStatus,
            style = MaterialTheme.typography.bodySmall,
            color = if (state.positionValid) ArenaColors.TextSecondary else ArenaColors.DangerRed
        )

        // Section B: TRACKING
        ComicSectionHeader(title = "TRACKING", accent = ArenaColors.TacticalCyan)
        val trackColor = when (state.trackingStatus) {
            com.example.chess.analyzer.TrackingStatus.CONFIRMED -> ArenaColors.ElectricGreen
            com.example.chess.analyzer.TrackingStatus.WAITING_STABLE -> ArenaColors.GoldAccent
            com.example.chess.analyzer.TrackingStatus.RESYNC_REQUIRED -> ArenaColors.DangerRed
            else -> ArenaColors.TextSecondary
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(trackColor.copy(alpha = 0.12f))
                .border(1.dp, trackColor.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(state.trackingStatus.label, style = MaterialTheme.typography.labelLarge, color = trackColor)
            Text(
                text = if (state.pendingChangeFrames > 0) "Frame ${state.pendingChangeFrames}/2" else "Frames: ${state.capturedFrames}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = ArenaColors.TextSecondary
            )
        }

        // Section C: CHESS ENGINE
        ComicSectionHeader(title = "CHESS ENGINE", accent = ArenaColors.TacticalCyan)
        val fpOn = state.fairPlayDisableRecommendations
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardStatTile(
                label = "EVALUATION",
                value = if (fpOn) "—" else evalFormatted,
                accent = ArenaColors.ElectricGreen,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "BEST MOVE",
                value = bestMoveText,
                accent = ArenaColors.GoldAccent,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardStatTile(
                label = "TURN / DEPTH",
                value = if (fpOn) "Paused" else "${if (state.position.sideToMove == PieceColor.WHITE) "White" else "Black"} • D${state.engineTelemetry.depthReached}",
                accent = ArenaColors.TacticalCyan,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                label = "NPS / NNUE",
                value = if (fpOn) "—" else "${state.engineTelemetry.nps / 1000}k • ${if (state.engineTelemetry.isStockfishActive) "SF" else "KT"}",
                accent = ArenaColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "${state.engineTelemetry.activeBackendName}: ${state.engineStatus}",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextSecondary
        )

        // Current FEN with copy button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(ArenaColors.BgDeepNavy)
                .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = state.fenInput,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = ArenaColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCopyFen, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy FEN", tint = ArenaColors.ElectricGreen, modifier = Modifier.size(18.dp))
            }
        }

        // Candidate variations (hidden under Fair-Play Guard)
        if (!state.fairPlayDisableRecommendations && state.candidateLines.isNotEmpty()) {
            Text("CANDIDATE VARIATIONS", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TacticalCyan)
            state.candidateLines.forEach { line ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ArenaColors.BgDeepNavy)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "#${line.rank}  ${line.pvSan.take(5).joinToString(" ")}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (line.rank == 1) ArenaColors.ElectricGreen else ArenaColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = MoveAnalyzer.formatEval(line.scoreWhiteCp, line.mateInMoves),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = ArenaColors.GoldAccent
                    )
                }
            }
        }

        // Difficulty presets + custom depth slider
        Text("ANALYSIS DEPTH (${state.customDepth})", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EngineDepthPreset.entries.forEach { preset ->
                val selected = state.depthPreset == preset
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ArenaColors.GoldAccent.copy(alpha = 0.22f) else ArenaColors.BgDeepNavy)
                        .border(1.dp, if (selected) ArenaColors.GoldAccent else ArenaColors.BorderHairline, RoundedCornerShape(8.dp))
                        .clickable { onSelectDepthPreset(preset) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(preset.label, style = MaterialTheme.typography.labelSmall, color = if (selected) ArenaColors.GoldAccent else ArenaColors.TextSecondary)
                }
            }
        }
        Slider(
            value = state.customDepth.toFloat(),
            onValueChange = { onDepthChange(it.toInt()) },
            valueRange = 1f..5f,
            steps = 3,
            colors = SliderDefaults.colors(
                thumbColor = ArenaColors.ElectricGreen,
                activeTrackColor = ArenaColors.ElectricGreen,
                inactiveTrackColor = ArenaColors.SurfaceHighlight
            )
        )
    }
}

@Composable
private fun DashboardStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .comicPanel(
                background = ArenaColors.BgDeepNavy,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 10.dp,
                borderWidth = 2.dp,
                shadowOffset = 2.dp
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AnalyzerActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) ArenaColors.ElectricGreen.copy(alpha = 0.16f) else ArenaColors.SurfaceDark)
            .border(
                1.5.dp,
                if (active) ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (active) ArenaColors.ElectricGreen else ArenaColors.TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) ArenaColors.ElectricGreen else ArenaColors.TextPrimary, maxLines = 1)
    }
}
