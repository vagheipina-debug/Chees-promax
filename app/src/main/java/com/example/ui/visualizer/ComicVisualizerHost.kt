package com.example.ui.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Centered 9:16 vertical viewport host for the Comic Esports Chess Match Visualizer.
 * Manages the offline procedural ComicAudioEngine lifecycle and runs the
 * multi-colored diagonal comic wipe transition between the VS splash and board view.
 */
@Composable
fun ComicVisualizerHost(
    onOpenFullArena: () -> Unit,
    modifier: Modifier = Modifier
) {
    val operaMatch = remember { ComicMatchLibrary.loadOperaGame() }
    val audioEngine = remember { ComicAudioEngine() }
    val lifecycleOwner = LocalLifecycleOwner.current

    var showMatchScreen by remember { mutableStateOf(false) }
    var targetScreenAfterWipe by remember { mutableStateOf(false) }
    var wipeTriggerNonce by remember { mutableIntStateOf(0) }
    var isMuted by remember { mutableStateOf(false) }

    // Cleanly pause/resume/release procedural audio with screen & app lifecycle
    DisposableEffect(lifecycleOwner, audioEngine) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> audioEngine.pause()
                Lifecycle.Event.ON_RESUME -> audioEngine.resume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioEngine.release()
        }
    }

    fun triggerWipeTo(inMatch: Boolean) {
        targetScreenAfterWipe = inMatch
        wipeTriggerNonce++
        audioEngine.playWipeWhoosh()
    }

    fun toggleMute() {
        val next = !isMuted
        isMuted = next
        audioEngine.setMuted(next)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ComicColors.OuterBackdrop),
        contentAlignment = Alignment.Center
    ) {
        val isWideViewport = maxWidth / maxHeight > 0.65f

        val viewportModifier = if (isWideViewport) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(9f / 16f)
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(2.dp, ComicColors.SoftBorder, RoundedCornerShape(18.dp))
        } else {
            Modifier.fillMaxSize()
        }

        ComicArenaBackdrop(
            modifier = viewportModifier
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (!showMatchScreen) {
                ComicIntroSplash(
                    match = operaMatch,
                    onPlayMatch = { triggerWipeTo(true) },
                    onOpenArena = {
                        audioEngine.setMood(ComicMusicMood.IDLE)
                        onOpenFullArena()
                    }
                )
            } else {
                ComicMatchScreen(
                    match = operaMatch,
                    audioEngine = audioEngine,
                    isMuted = isMuted,
                    onToggleMute = ::toggleMute,
                    onBackToSplash = {
                        audioEngine.setMood(ComicMusicMood.IDLE)
                        triggerWipeTo(false)
                    },
                    onOpenArena = {
                        audioEngine.setMood(ComicMusicMood.IDLE)
                        onOpenFullArena()
                    }
                )
            }

            // Diagonal Comic Wipe Transition sweeping across viewport
            ComicDiagonalWipeOverlay(
                triggerNonce = wipeTriggerNonce,
                onMidpointSwap = { showMatchScreen = targetScreenAfterWipe }
            )
        }
    }
}
