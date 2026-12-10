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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.ArenaScreen
import com.example.ui.screens.GameEndResultDialog
import com.example.ui.screens.HistoryAndLeaderboardScreen
import com.example.ui.screens.MatchupSelectorSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TournamentScreen
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ChessArenaTheme
import com.example.viewmodel.ArenaTab
import com.example.viewmodel.ArenaViewModel
import com.example.viewmodel.MatchPlaybackStatus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ChessArenaTheme {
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
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChessArenaApp(
    onApplyFullscreen: (Boolean) -> Unit,
    viewModel: ArenaViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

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

    // Back button from secondary tabs returns to Arena cleanly
    BackHandler(enabled = state.selectedTab != ArenaTab.ARENA) {
        viewModel.selectTab(ArenaTab.ARENA)
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        viewModel.showMessage("$label copied to clipboard")
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaColors.BgDeepNavy),
        containerColor = ArenaColors.BgDeepNavy,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ArenaTopBar(
                status = state.playbackStatus,
                soundEnabled = state.settings.soundEnabled,
                isFullscreen = state.isFullscreen,
                onToggleSound = viewModel::toggleSound,
                onToggleFullscreen = viewModel::toggleFullscreen,
                onOpenSettings = { viewModel.selectTab(ArenaTab.SETTINGS) }
            )
        },
        bottomBar = {
            if (!state.isFullscreen) {
                NavigationBar(
                    containerColor = ArenaColors.SurfaceDark,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    ArenaTab.entries.forEach { tab ->
                        val selected = state.selectedTab == tab
                        val icon = when (tab) {
                            ArenaTab.ARENA -> if (selected) Icons.Filled.SportsEsports else Icons.Outlined.SportsEsports
                            ArenaTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
                            ArenaTab.TOURNAMENT -> if (selected) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents
                            ArenaTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ArenaColors.ElectricGreen,
                                selectedTextColor = ArenaColors.ElectricGreen,
                                indicatorColor = ArenaColors.ElectricGreen.copy(alpha = 0.16f),
                                unselectedIconColor = ArenaColors.TextSecondary,
                                unselectedTextColor = ArenaColors.TextSecondary
                            ),
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                        )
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
            when (state.selectedTab) {
                ArenaTab.ARENA -> ArenaScreen(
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

                ArenaTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onUpdateSettings = viewModel::updateSettings,
                    onRunSelfTests = viewModel::runEngineSelfTests,
                    onResetStats = viewModel::resetAllStatistics
                )
            }
        }
    }

    if (state.showMatchupSheet) {
        MatchupSelectorSheet(
            currentWhite = state.whiteBot.id,
            currentBlack = state.blackBot.id,
            onDismiss = { viewModel.toggleMatchupSheet(false) },
            onApplyMatchup = { w, b, auto -> viewModel.selectMatchup(w, b, autoStart = auto) },
            onRandomMatch = { viewModel.randomMatch(autoStart = true) }
        )
    }

    if (state.showEndModal && state.outcome.isTerminal) {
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
    status: MatchPlaybackStatus,
    soundEnabled: Boolean,
    isFullscreen: Boolean,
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ArenaColors.SurfaceDark)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_launcher_chess_arena_1796889542194),
                contentDescription = "Chess Bot Arena Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, ArenaColors.ElectricGreen.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            )
            Text(
                text = "Chess Bot Arena",
                style = MaterialTheme.typography.titleMedium,
                color = ArenaColors.TextPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusColor.copy(alpha = 0.16f))
                    .border(1.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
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
                    tint = ArenaColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
