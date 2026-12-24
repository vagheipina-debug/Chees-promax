package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.analyzer.AnalyzerUiState
import com.example.chess.uci.DeviceEngineDefaults
import com.example.chess.uci.EngineBackendMode
import com.example.chess.uci.EngineRuntimeStatus
import com.example.chess.uci.StockfishEngineSettings
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel
import kotlin.math.roundToInt

/**
 * Dedicated Stockfish 19 UCI & NNUE control, telemetry, and GPL-3.0 licensing panel.
 * Displays honest readiness diagnostics (never claims Stockfish is running if the binary or NNUE is missing).
 */
@Composable
fun StockfishEnginePanel(
    state: AnalyzerUiState,
    onUpdateSettings: (StockfishEngineSettings) -> Unit,
    onStopAnalysis: () -> Unit,
    onClearAnalysis: () -> Unit,
    onRestartProbe: () -> Unit,
    onImportBinary: () -> Unit,
    onImportNnue: () -> Unit,
    onOpenGplDialog: () -> Unit
) {
    val cfg = state.stockfishSettings
    val tel = state.engineTelemetry
    val probe = state.stockfishProbe
    val profile = state.deviceProfile

    val badgeColor = when {
        !cfg.engineEnabled -> ArenaColors.TextMuted
        tel.isStockfishActive && tel.status.isHealthy -> ArenaColors.ElectricGreen
        tel.status == EngineRuntimeStatus.READY || tel.status == EngineRuntimeStatus.ANALYZING -> ArenaColors.GoldAccent
        else -> ArenaColors.DangerRed
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 14.dp,
                borderWidth = 2.5.dp,
                shadowOffset = 3.5.dp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + ON/OFF Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Memory, contentDescription = null, tint = ArenaColors.GoldAccent, modifier = Modifier.size(20.dp))
                Column {
                    Text("Stockfish Engine", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
                    Text(
                        text = "master aa293168 • ${profile.primaryAbi} • ${profile.cpuCores} cores • ${profile.totalRamMb} MB RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.TextMuted
                    )
                }
            }
            Switch(
                checked = cfg.engineEnabled,
                onCheckedChange = { onUpdateSettings(cfg.copy(engineEnabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ArenaColors.TextOnAccent,
                    checkedTrackColor = ArenaColors.ElectricGreen
                ),
                modifier = Modifier.testTag("stockfish_power_switch")
            )
        }

        // Honest backend / binary / NNUE status banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(badgeColor.copy(alpha = 0.12f))
                .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(badgeColor))
                Text(
                    text = if (tel.isStockfishActive) {
                        "${tel.activeBackendName} • ${tel.nnueStatus}"
                    } else {
                        "Active: ${tel.activeBackendName} (${tel.status.label})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = probe?.detailMessage ?: tel.statusDetail,
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextSecondary
            )
        }

        // Live telemetry mini-row (masked while Fair-Play Guard is active)
        val fpOn = state.fairPlayDisableRecommendations
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniTelemetryCell("DEPTH", if (fpOn) "—" else "D${tel.depthReached}/${tel.selDepth}", ArenaColors.ElectricGreen, Modifier.weight(1f))
            MiniTelemetryCell("NPS", if (fpOn) "—" else formatCompactCount(tel.nps), ArenaColors.TacticalCyan, Modifier.weight(1f))
            MiniTelemetryCell("NODES", if (fpOn) "—" else formatCompactCount(tel.nodesSearched), ArenaColors.TextPrimary, Modifier.weight(1f))
            MiniTelemetryCell("HASH", if (fpOn) "—" else "${tel.hashFullPermille / 10}%", ArenaColors.GoldAccent, Modifier.weight(1f))
        }

        // Backend Mode selector
        Text("ENGINE BACKEND", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EngineBackendMode.entries.forEach { mode ->
                val selected = cfg.backendMode == mode
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ArenaColors.ElectricGreen.copy(alpha = 0.2f) else ArenaColors.BgDeepNavy)
                        .border(1.dp, if (selected) ArenaColors.ElectricGreen else ArenaColors.BorderHairline, RoundedCornerShape(8.dp))
                        .clickable { onUpdateSettings(cfg.copy(backendMode = mode)) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) ArenaColors.ElectricGreen else ArenaColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Controls: Infinite toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Infinite Analysis", style = MaterialTheme.typography.labelLarge, color = ArenaColors.TextPrimary)
                Text("Run continuously until Stop (Stockfish UCI only; capped safely in Kotlin fallback).", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextMuted)
            }
            Switch(
                checked = cfg.infiniteAnalysis,
                onCheckedChange = { onUpdateSettings(cfg.copy(infiniteAnalysis = it)) },
                colors = SwitchDefaults.colors(checkedTrackColor = ArenaColors.GoldAccent, checkedThumbColor = ArenaColors.TextOnAccent),
                modifier = Modifier.testTag("stockfish_infinite_switch")
            )
        }

        // Thinking time slider
        LabeledSliderControl(
            label = "Thinking Time",
            valueLabel = if (cfg.infiniteAnalysis) "∞" else "${cfg.thinkingTimeMs} ms",
            value = cfg.thinkingTimeMs.toFloat(),
            range = 200f..10000f,
            steps = 0,
            enabled = !cfg.infiniteAnalysis,
            onChange = { onUpdateSettings(cfg.copy(thinkingTimeMs = ((it / 100f).roundToInt() * 100L).coerceIn(200L, 10000L))) }
        )

        // Analysis depth slider
        LabeledSliderControl(
            label = "Target Depth",
            valueLabel = "D${cfg.analysisDepth}",
            value = cfg.analysisDepth.toFloat(),
            range = 1f..20f,
            steps = 18,
            enabled = !cfg.infiniteAnalysis,
            onChange = { onUpdateSettings(cfg.copy(analysisDepth = it.roundToInt().coerceIn(1, 20))) }
        )

        // CPU Threads slider (device-safe max)
        LabeledSliderControl(
            label = "CPU Threads (Safe max: ${profile.maxSafeThreads})",
            valueLabel = "${cfg.cpuThreads}",
            value = cfg.cpuThreads.toFloat(),
            range = 1f..profile.maxSafeThreads.toFloat().coerceAtLeast(1f),
            steps = (profile.maxSafeThreads - 2).coerceAtLeast(0),
            enabled = profile.maxSafeThreads > 1,
            onChange = { onUpdateSettings(cfg.copy(cpuThreads = it.roundToInt().coerceIn(1, profile.maxSafeThreads))) }
        )

        // Hash Memory slider (device-safe max)
        LabeledSliderControl(
            label = "Hash Memory (Safe max: ${profile.maxSafeHashMb} MB)",
            valueLabel = "${cfg.hashMb} MB",
            value = cfg.hashMb.toFloat(),
            range = 16f..profile.maxSafeHashMb.toFloat().coerceAtLeast(16f),
            steps = 0,
            enabled = profile.maxSafeHashMb > 16,
            onChange = { onUpdateSettings(cfg.copy(hashMb = ((it / 16f).roundToInt() * 16).coerceIn(16, profile.maxSafeHashMb))) }
        )

        // MultiPV variations slider
        LabeledSliderControl(
            label = "Candidate Variations (MultiPV)",
            valueLabel = "${cfg.multiPvCount}",
            value = cfg.multiPvCount.toFloat(),
            range = 1f..5f,
            steps = 3,
            enabled = true,
            onChange = { onUpdateSettings(cfg.copy(multiPvCount = it.roundToInt().coerceIn(1, 5))) }
        )

        // Stockfish Skill Level slider
        LabeledSliderControl(
            label = "Skill Level (0–20)",
            valueLabel = "${cfg.skillLevel}",
            value = cfg.skillLevel.toFloat(),
            range = 0f..20f,
            steps = 19,
            enabled = true,
            onChange = { onUpdateSettings(cfg.copy(skillLevel = it.roundToInt().coerceIn(0, 20))) }
        )

        // Import custom compiled libstockfish.so & NNUE network file
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onImportBinary,
                modifier = Modifier.weight(1f).height(48.dp).testTag("engine_import_so_btn")
            ) {
                Text("Import .so", color = ArenaColors.TacticalCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onImportNnue,
                modifier = Modifier.weight(1f).height(48.dp).testTag("engine_import_nnue_btn")
            ) {
                Text("Import .nnue", color = ArenaColors.GoldAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Action row: Stop / Clear / Restart
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onStopAnalysis,
                modifier = Modifier.weight(1f).height(48.dp).testTag("engine_stop_btn")
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null, tint = ArenaColors.DangerRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", color = ArenaColors.DangerRed, maxLines = 1)
            }
            OutlinedButton(
                onClick = onClearAnalysis,
                modifier = Modifier.weight(1f).height(48.dp).testTag("engine_clear_btn")
            ) {
                Icon(Icons.Filled.Clear, contentDescription = null, tint = ArenaColors.TextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear", color = ArenaColors.TextPrimary, maxLines = 1)
            }
            Button(
                onClick = onRestartProbe,
                colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                modifier = Modifier.weight(1f).height(48.dp).testTag("engine_restart_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Restart", maxLines = 1)
            }
        }

        // GPL-3.0 Notice link
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ArenaColors.BgDeepNavy)
                .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenGplDialog)
                .padding(horizontal = 12.dp)
                .testTag("stockfish_gpl_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Gavel, contentDescription = null, tint = ArenaColors.GoldAccent, modifier = Modifier.size(18.dp))
                Text(
                    text = "${DeviceEngineDefaults.TARGET_STOCKFISH_VERSION} • GPL-3.0 License & Setup",
                    style = MaterialTheme.typography.labelLarge,
                    color = ArenaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("VIEW", style = MaterialTheme.typography.labelSmall, color = ArenaColors.GoldAccent)
        }
    }
}

@Composable
fun StockfishGplNoticeDialog(
    noticeText: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ArenaColors.SurfaceDark,
        title = {
            Text(
                text = "Stockfish (master aa293168) — GPL-3.0 Notice",
                style = MaterialTheme.typography.titleMedium,
                color = ArenaColors.GoldAccent
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = noticeText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = ArenaColors.TextSecondary,
                    lineHeight = 16.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = ArenaColors.ElectricGreen)
            }
        }
    )
}

@Composable
private fun MiniTelemetryCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ArenaColors.BgDeepNavy)
            .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, fontSize = 9.sp)
        Text(value, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
    }
}

@Composable
private fun LabeledSliderControl(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (enabled) ArenaColors.TextSecondary else ArenaColors.TextMuted)
            Text(valueLabel, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = if (enabled) ArenaColors.GoldAccent else ArenaColors.TextMuted)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = ArenaColors.ElectricGreen,
                activeTrackColor = ArenaColors.ElectricGreen,
                inactiveTrackColor = ArenaColors.SurfaceHighlight
            )
        )
    }
}

private fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format("%.1fk", count / 1_000.0)
    else -> count.toString()
}
