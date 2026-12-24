package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.GeminiCoachViewModel
import com.example.ai.configureAppCheck
import com.example.chess.ai.MoveAnalyzer
import com.example.ui.screens.ArenaScreen
import com.example.ui.screens.FriendsMultiplayerScreen
import com.example.ui.screens.GameEndResultDialog
import com.example.ui.screens.GeminiCoachScreen
import com.example.ui.screens.HistoryAndLeaderboardScreen
import com.example.ui.screens.HomeMenuScreen
import com.example.ui.screens.HumanVsBotScreen
import com.example.ui.screens.MatchupSelectorSheet
import com.example.ui.screens.ScreenAnalyzerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TournamentScreen
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.ChessArenaTheme
import com.example.ui.theme.ComicBadgePill
import com.example.ui.visualizer.ComicArenaBackdrop
import com.example.ui.visualizer.ComicColors
import com.example.viewmodel.ArenaTab
import com.example.viewmodel.ArenaViewModel
import com.example.viewmodel.MatchPlaybackStatus

import com.example.ui.visualizer.ComicVisualizerHost
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        com.example.chess.analyzer.ScreenCaptureBridge.isSelfAppForeground = true
    }

    override fun onPause() {
        com.example.chess.analyzer.ScreenCaptureBridge.isSelfAppForeground = false
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ChessArenaTheme {
                var showFullArena by rememberSaveable { mutableStateOf(false) }

                if (!showFullArena) {
                    ComicVisualizerHost(
                        onOpenFullArena = { showFullArena = true }
                    )
                } else {
                    ChessArenaApp(
                        onApplyFullscreen = { fullscreen ->
                            val controller = WindowCompat.getInsetsController(window, window.decorView)
                            controller.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            if (fullscreen) {
                                controller.hide(WindowInsetsCompat.Type.systemBars())
                            } else {
                                controller.show(WindowInsetsCompat.Type.systemBars())
                            }
                        },
                        onBackToVisualizer = { showFullArena = false }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChessArenaApp(
    onApplyFullscreen: (Boolean) -> Unit,
    onBackToVisualizer: () -> Unit = {},
    viewModel: ArenaViewModel = viewModel(),
    coachViewModel: GeminiCoachViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val humanVsBotState by viewModel.humanVsBotController.state.collectAsStateWithLifecycle()
    val friendsState by viewModel.localMultiplayerController.state.collectAsStateWithLifecycle()
    val analyzerState by viewModel.screenAnalyzerController.state.collectAsStateWithLifecycle()
    val coachState by coachViewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Cleanly pause/resume engine work across Android app backgrounding
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppPaused()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.isFullscreen) {
        onApplyFullscreen(state.isFullscreen)
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(analyzerState.snackbarMessage) {
        val msg = analyzerState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.screenAnalyzerController.clearSnackbar()
        }
    }

    // System back button returns to Main Menu from modes, or back to the Visualizer from HOME
    BackHandler {
        if (state.selectedTab != ArenaTab.HOME) {
            viewModel.selectTab(ArenaTab.HOME)
        } else {
            onBackToVisualizer()
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        viewModel.showMessage("$label copied to clipboard")
    }

    val bottomNavTabs = remember {
        listOf(
            ArenaTab.HOME,
            ArenaTab.BOT_VS_BOT,
            ArenaTab.HUMAN_VS_BOT,
            ArenaTab.FRIENDS_MULTIPLAYER,
            ArenaTab.HISTORY
        )
    }

    ComicArenaBackdrop(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                ArenaTopBar(
                    selectedTab = state.selectedTab,
                    status = state.playbackStatus,
                    soundEnabled = state.settings.soundEnabled,
                    isFullscreen = state.isFullscreen,
                    onNavigateHome = { viewModel.selectTab(ArenaTab.HOME) },
                    onOpenVisualizer = onBackToVisualizer,
                    onOpenAnalyzer = { viewModel.selectTab(ArenaTab.SCREEN_ANALYZER) },
                    onToggleSound = viewModel::toggleSound,
                    onToggleFullscreen = viewModel::toggleFullscreen,
                    onOpenSettings = { viewModel.selectTab(ArenaTab.SETTINGS) }
                )
            },
            bottomBar = {
                if (!state.isFullscreen) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(ArenaColors.InkOutline)
                        )
                        NavigationBar(
                            containerColor = Color(0xFF161438),
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            bottomNavTabs.forEach { tab ->
                                val selected = state.selectedTab == tab
                                val icon = when (tab) {
                                    ArenaTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                                    ArenaTab.BOT_VS_BOT -> if (selected) Icons.Filled.SmartToy else Icons.Outlined.SmartToy
                                    ArenaTab.HUMAN_VS_BOT -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
                                    ArenaTab.FRIENDS_MULTIPLAYER -> if (selected) Icons.Filled.Groups else Icons.Outlined.Groups
                                    ArenaTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
                                    else -> Icons.Filled.Home
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = {
                                        Text(
                                            text = tab.label.uppercase(),
                                            fontFamily = BarlowCondensedFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontStyle = if (selected) FontStyle.Italic else FontStyle.Normal,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ArenaColors.TextOnAccent,
                                        selectedTextColor = ArenaColors.ElectricGreen,
                                        indicatorColor = ArenaColors.ElectricGreen,
                                        unselectedIconColor = ArenaColors.TextSecondary,
                                        unselectedTextColor = ArenaColors.TextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
            AnimatedContent(
                targetState = state.selectedTab,
                transitionSpec = {
                    fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                },
                label = "arena_screen_transition"
            ) { currentTab ->
                when (currentTab) {
                    ArenaTab.HOME -> HomeMenuScreen(
                        hasActiveBotVsBot = state.hasActiveBotVsBot,
                        hasActiveHumanVsBot = humanVsBotState.hasActiveMatch,
                        hasActiveFriendsMatch = friendsState.hasActiveMatch,
                        totalSavedGames = state.savedHistory.size,
                        onNavigate = viewModel::selectTab
                    )

                    ArenaTab.BOT_VS_BOT -> ArenaScreen(
                        state = state,
                        onStartOrResume = viewModel::startOrResumeBattle,
                        onPause = viewModel::pauseBattle,
                        onStepOne = viewModel::stepOneMove,
                        onRestart = { viewModel.restartMatch(autoStart = false) },
                        onFlipBoard = viewModel::flipBoard,
                        onRandomMatch = { viewModel.randomMatch(autoStart = true) },
                        onCopyPgn = { copyToClipboard("PGN", viewModel.buildCurrentPgn()) },
                        onCopyFen = { copyToClipboard("FEN", viewModel.currentFen()) },
                        onSelectSpeed = viewModel::setSpeedPreset,
                        onOpenMatchupSheet = { viewModel.toggleMatchupSheet(true) },
                        onSelectAnalysisTab = viewModel::selectAnalysisTab,
                        onJumpReviewPly = viewModel::jumpToReviewPly,
                        onReviewPrev = viewModel::stepReviewPrev,
                        onReviewNext = viewModel::stepReviewNext,
                        onReviewFirst = viewModel::stepReviewFirst,
                        onReturnLive = viewModel::returnToLive,
                        onSetFilter = viewModel::setClassificationFilter
                    )

                    ArenaTab.HUMAN_VS_BOT -> HumanVsBotScreen(
                        state = humanVsBotState,
                        arenaSettings = state.settings,
                        onSelectDifficulty = viewModel.humanVsBotController::selectDifficulty,
                        onSelectBot = viewModel.humanVsBotController::selectBotOpponent,
                        onSelectColor = viewModel.humanVsBotController::selectColorPreference,
                        onUpdateAssistance = viewModel.humanVsBotController::updateAssistance,
                        onStartNewGame = viewModel.humanVsBotController::startNewGame,
                        onOpenSetup = viewModel.humanVsBotController::openSetup,
                        onSquareTapped = viewModel.humanVsBotController::onSquareTapped,
                        onDragMove = viewModel.humanVsBotController::onDragMoveAttempt,
                        onConfirmPromotion = viewModel.humanVsBotController::confirmPromotion,
                        onCancelPromotion = viewModel.humanVsBotController::cancelPromotion,
                        onUndo = viewModel.humanVsBotController::undoMove,
                        onHint = viewModel.humanVsBotController::requestHint,
                        onRestart = viewModel.humanVsBotController::restartMatch,
                        onFlipBoard = viewModel.humanVsBotController::flipBoard,
                        onResign = viewModel.humanVsBotController::resign,
                        onOfferDraw = viewModel.humanVsBotController::offerDraw,
                        onAnalyzeCompleted = viewModel.humanVsBotController::analyzeCompletedGame,
                        onDismissEndModal = viewModel.humanVsBotController::dismissEndModal,
                        onJumpReviewPly = viewModel.humanVsBotController::jumpToReviewPly,
                        onReviewPrev = viewModel.humanVsBotController::stepReviewPrev,
                        onReviewNext = viewModel.humanVsBotController::stepReviewNext,
                        onReturnLive = viewModel.humanVsBotController::returnToLive,
                        onCopyPgn = { copyToClipboard("Human vs Bot PGN", viewModel.humanVsBotController.buildPgn()) },
                        onCopyFen = { copyToClipboard("FEN", viewModel.humanVsBotController.currentFen()) }
                    )

                    ArenaTab.FRIENDS_MULTIPLAYER -> FriendsMultiplayerScreen(
                        state = friendsState,
                        arenaSettings = state.settings,
                        onUpdateSetup = { p1, p2, color, autoFlip, privacy, undo, legal ->
                            viewModel.localMultiplayerController.updateSetup(
                                player1Name = p1,
                                player2Name = p2,
                                player1Color = color,
                                autoFlipBoard = autoFlip,
                                privacyScreenEnabled = privacy,
                                undoEnabled = undo,
                                showLegalMoves = legal
                            )
                        },
                        onStartLocalMatch = viewModel.localMultiplayerController::startLocalMatch,
                        onOpenSetup = viewModel.localMultiplayerController::openSetup,
                        onRevealTurn = viewModel.localMultiplayerController::revealNextPlayerTurn,
                        onSquareTapped = viewModel.localMultiplayerController::onSquareTapped,
                        onDragMove = viewModel.localMultiplayerController::onDragMoveAttempt,
                        onConfirmPromotion = viewModel.localMultiplayerController::confirmPromotion,
                        onCancelPromotion = viewModel.localMultiplayerController::cancelPromotion,
                        onUndo = viewModel.localMultiplayerController::undoMove,
                        onToggleAutoFlip = viewModel.localMultiplayerController::toggleAutoFlip,
                        onTogglePrivacy = viewModel.localMultiplayerController::togglePrivacyScreen,
                        onManualFlip = viewModel.localMultiplayerController::toggleManualFlip,
                        onResignActive = viewModel.localMultiplayerController::resignActivePlayer,
                        onRequestDrawOffer = viewModel.localMultiplayerController::requestDrawOffer,
                        onRespondDrawOffer = viewModel.localMultiplayerController::respondToDrawOffer,
                        onDismissEndModal = viewModel.localMultiplayerController::dismissEndModal,
                        onJumpReviewPly = viewModel.localMultiplayerController::jumpToReviewPly,
                        onReviewPrev = viewModel.localMultiplayerController::stepReviewPrev,
                        onReviewNext = viewModel.localMultiplayerController::stepReviewNext,
                        onReturnLive = viewModel.localMultiplayerController::returnToLive,
                        onCopyPgn = { copyToClipboard("Friends Match PGN", viewModel.localMultiplayerController.buildPgn()) }
                    )

                    ArenaTab.HISTORY -> HistoryAndLeaderboardScreen(
                        state = state,
                        onLoadReview = viewModel::loadSavedMatchForReview,
                        onCopyPgn = { pgn -> copyToClipboard("Match PGN", pgn) }
                    )

                    ArenaTab.TOURNAMENT -> {
                        val standings = remember(state.activeTournamentFixtures) {
                            viewModel.computeStandings(state.activeTournamentFixtures)
                        }
                        TournamentScreen(
                            state = state,
                            standings = standings,
                            onCreateTournament = viewModel::createTournament,
                            onStartAutoTournament = viewModel::startAutoTournament,
                            onStopAutoTournament = viewModel::stopAutoTournament,
                            onWatchFixtureLive = viewModel::watchTournamentFixtureLive
                        )
                    }

                    ArenaTab.SCREEN_ANALYZER -> ScreenAnalyzerScreen(
                        state = analyzerState,
                        controller = viewModel.screenAnalyzerController,
                        onCopyText = { label, text -> copyToClipboard(label, text) }
                    )

                    ArenaTab.GEMINI_COACH -> {
                        val coachFen = analyzerState.fenInput.ifBlank { viewModel.currentFen() }
                        val coachEval = MoveAnalyzer.formatEval(
                            analyzerState.evalWhiteCp,
                            analyzerState.mateInMovesWhite
                        )
                        GeminiCoachScreen(
                            state = coachState,
                            currentFen = coachFen,
                            currentEvalLabel = if (analyzerState.fairPlayDisableRecommendations) "Hidden" else coachEval,
                            fairPlayGuardActive = analyzerState.fairPlayDisableRecommendations,
                            onSendPrompt = { prompt ->
                                coachViewModel.sendPrompt(
                                    userPrompt = prompt,
                                    boardFen = coachFen,
                                    boardEvalLabel = if (analyzerState.fairPlayDisableRecommendations) null else coachEval,
                                    fairPlayGuardActive = analyzerState.fairPlayDisableRecommendations
                                )
                            },
                            onToggleBoardContext = coachViewModel::toggleAttachBoardContext,
                            onClearChat = coachViewModel::clearConversation,
                            onDismissError = coachViewModel::dismissError
                        )
                    }

                    ArenaTab.SETTINGS -> SettingsScreen(
                        state = state,
                        onUpdateSettings = viewModel::updateSettings,
                        onRunSelfTests = viewModel::runEngineSelfTests,
                        onResetStats = viewModel::resetAllStatistics
                    )
                }
            }
        }
    }
    }

    if (state.showMatchupSheet && state.selectedTab == ArenaTab.BOT_VS_BOT) {
        MatchupSelectorSheet(
            currentWhite = state.whiteBot.id,
            currentBlack = state.blackBot.id,
            onDismiss = { viewModel.toggleMatchupSheet(false) },
            onApplyMatchup = { w, b, auto -> viewModel.selectMatchup(w, b, autoStart = auto) },
            onRandomMatch = { viewModel.randomMatch(autoStart = true) }
        )
    }

    if (state.showEndModal && state.outcome.isTerminal && state.selectedTab == ArenaTab.BOT_VS_BOT) {
        GameEndResultDialog(
            state = state,
            pgn = viewModel.buildCurrentPgn(),
            onDismiss = viewModel::dismissEndModal,
            onRematch = { viewModel.restartMatch(autoStart = true) },
            onRandomMatch = { viewModel.randomMatch(autoStart = true) },
            onReviewGame = {
                viewModel.dismissEndModal()
                viewModel.jumpToReviewPly(0)
            },
            onCopyPgn = { copyToClipboard("Final PGN", viewModel.buildCurrentPgn()) }
        )
    }
}

@Composable
private fun ArenaTopBar(
    selectedTab: ArenaTab,
    status: MatchPlaybackStatus,
    soundEnabled: Boolean,
    isFullscreen: Boolean,
    onNavigateHome: () -> Unit,
    onOpenVisualizer: () -> Unit,
    onOpenAnalyzer: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val statusColor = when (status) {
        MatchPlaybackStatus.RUNNING -> ArenaColors.ElectricGreen
        MatchPlaybackStatus.PAUSED -> ArenaColors.WarnOrange
        MatchPlaybackStatus.REVIEWING -> ArenaColors.TacticalCyan
        MatchPlaybackStatus.FINISHED -> ArenaColors.GoldAccent
        MatchPlaybackStatus.READY -> ArenaColors.TextSecondary
    }

    val barTitle = when (selectedTab) {
        ArenaTab.HOME -> "CHESS BOT ARENA"
        ArenaTab.BOT_VS_BOT -> "BOT VS BOT"
        ArenaTab.HUMAN_VS_BOT -> "HUMAN VS BOT"
        ArenaTab.FRIENDS_MULTIPLAYER -> "FRIENDS OFFLINE"
        ArenaTab.TOURNAMENT -> "TOURNAMENT CUP"
        ArenaTab.SCREEN_ANALYZER -> "SCREEN ANALYZER"
        ArenaTab.GEMINI_COACH -> "GEMINI AI COACH"
        ArenaTab.HISTORY -> "HISTORY & RANKS"
        ArenaTab.SETTINGS -> "SETTINGS"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161438))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (selectedTab != ArenaTab.HOME) {
                    IconButton(
                        onClick = onNavigateHome,
                        modifier = Modifier.size(48.dp).testTag("top_back_home")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to main menu",
                            tint = ArenaColors.ElectricGreen
                        )
                    }
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_chess_arena_1796889542194),
                        contentDescription = "Chess Bot Arena Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(2.dp, ArenaColors.ElectricGreen, RoundedCornerShape(8.dp))
                    )
                }

                Text(
                    text = barTitle,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    style = MaterialTheme.typography.titleLarge,
                    color = ArenaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (selectedTab == ArenaTab.BOT_VS_BOT) {
                    ComicBadgePill(
                        text = status.label.uppercase(),
                        background = statusColor,
                        textColor = ArenaColors.TextOnAccent
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedTab == ArenaTab.HOME) {
                    IconButton(
                        onClick = onOpenVisualizer,
                        modifier = Modifier.size(48.dp).testTag("top_visualizer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = "Open Comic Visualizer",
                            tint = ArenaColors.ElectricGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenAnalyzer,
                        modifier = Modifier.size(48.dp).testTag("top_analyzer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CenterFocusStrong,
                            contentDescription = "Open Screen Analyzer",
                            tint = ArenaColors.TacticalCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onToggleSound,
                    modifier = Modifier.size(48.dp).testTag("top_sound_toggle")
                ) {
                    Icon(
                        imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Toggle sound effects",
                        tint = if (soundEnabled) ArenaColors.ElectricGreen else ArenaColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.size(48.dp).testTag("top_fullscreen_toggle")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = "Toggle fullscreen mode",
                        tint = ArenaColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp).testTag("top_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Open settings",
                        tint = if (selectedTab == ArenaTab.SETTINGS) ArenaColors.ElectricGreen else ArenaColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        // Crisp comic ink + cyan accent bottom seam
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(ArenaColors.InkOutline)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(ComicColors.ElectricCyan.copy(alpha = 0.35f))
        )
    }
}
