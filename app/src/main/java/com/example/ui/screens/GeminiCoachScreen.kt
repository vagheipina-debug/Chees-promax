package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.CoachChatMessage
import com.example.ai.CoachRequestState
import com.example.ai.GeminiCoachUiState
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.ComicBadgePill
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel

@Composable
fun GeminiCoachScreen(
    state: GeminiCoachUiState,
    currentFen: String,
    currentEvalLabel: String,
    fairPlayGuardActive: Boolean,
    onSendPrompt: (String) -> Unit,
    onToggleBoardContext: () -> Unit,
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isBusy = state.requestState is CoachRequestState.Loading || state.requestState is CoachRequestState.Streaming

    val quickPrompts = remember {
        listOf(
            "Explain this position",
            "Top threats & tactics",
            "Opening plan ideas",
            "How to beat 3000+ Elo?",
            "Endgame checklist"
        )
    }

    LaunchedEffect(state.messages.size, state.requestState) {
        val count = state.messages.size + if (state.requestState !is CoachRequestState.Idle) 1 else 0
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Comic Header Banner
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .comicPanel(
                                background = ArenaColors.TacticalCyan,
                                borderColor = ArenaColors.InkOutline,
                                cornerRadius = 10.dp,
                                borderWidth = 2.dp,
                                shadowOffset = 2.dp
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Gemini AI Coach",
                            tint = ArenaColors.TextOnAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "GEMINI AI COACH",
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                style = MaterialTheme.typography.titleMedium,
                                color = ArenaColors.TextPrimary
                            )
                            ComicBadgePill(
                                text = "FREE TIER",
                                background = ArenaColors.ElectricGreen,
                                textColor = ArenaColors.TextOnAccent
                            )
                        }
                        Text(
                            text = "${state.lastModelUsed} • Auto-failover • No API key",
                            style = MaterialTheme.typography.labelSmall,
                            color = ArenaColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onClearChat,
                    enabled = state.messages.isNotEmpty(),
                    modifier = Modifier.testTag("gemini_clear_chat_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Clear chat",
                        tint = if (state.messages.isNotEmpty()) ArenaColors.DangerRed else ArenaColors.TextMuted
                    )
                }
            }

            // Live FEN context toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ArenaColors.BgDeepNavy)
                    .border(1.5.dp, ArenaColors.InkOutline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (fairPlayGuardActive) {
                            Icon(Icons.Filled.Shield, contentDescription = "Fair-Play Guard active", tint = ArenaColors.GoldAccent, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = if (state.attachBoardContext) "Attach Board FEN ($currentEvalLabel)" else "General Chess Q&A Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = ArenaColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = currentFen,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = ArenaColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = state.attachBoardContext,
                    onCheckedChange = { onToggleBoardContext() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ArenaColors.TextOnAccent,
                        checkedTrackColor = ArenaColors.TacticalCyan
                    ),
                    modifier = Modifier.testTag("gemini_context_switch")
                )
            }
        }

        // Quick Prompt Ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEachIndexed { idx, prompt ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .comicPanel(
                            background = ArenaColors.SurfaceElevated,
                            borderColor = ArenaColors.InkOutline,
                            cornerRadius = 10.dp,
                            borderWidth = 1.5.dp,
                            shadowOffset = 2.dp
                        )
                        .clickable(enabled = !isBusy) { onSendPrompt(prompt) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("gemini_quick_prompt_$idx")
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isBusy) ArenaColors.TextMuted else ArenaColors.TacticalCyan,
                        maxLines = 1
                    )
                }
            }
        }

        // Error Banner (transparent error propagation, never swallowed)
        if (state.requestState is CoachRequestState.Error) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = Color(0xFF3D1728),
                        borderColor = ArenaColors.DangerRed,
                        cornerRadius = 12.dp,
                        borderWidth = 2.dp,
                        shadowOffset = 2.5.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ArenaColors.DangerRed, modifier = Modifier.size(20.dp))
                Text(
                    text = state.requestState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismissError) {
                    Text("DISMISS", color = ArenaColors.ElectricGreen)
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.messages.isEmpty() && state.requestState is CoachRequestState.Idle) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .comicPanel(
                                background = ArenaColors.SurfaceDark,
                                borderColor = ArenaColors.InkOutline,
                                cornerRadius = 14.dp
                            )
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ComicSectionHeader(title = "ASK YOUR CHESS COACH", accent = ArenaColors.ElectricGreen)
                        Text(
                            text = "Tap any quick chip above or ask about openings, tactics, endgames, or how to analyze your board position.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ArenaColors.TextSecondary
                        )
                    }
                }
            }

            items(state.messages, key = { it.id }) { msg ->
                CoachMessageBubble(message = msg)
            }

            when (val req = state.requestState) {
                is CoachRequestState.Loading -> {
                    item(key = "coach_loading") {
                        Row(
                            modifier = Modifier
                                .comicPanel(
                                    background = ArenaColors.SurfaceDark,
                                    borderColor = ArenaColors.InkOutline,
                                    cornerRadius = 12.dp,
                                    borderWidth = 2.dp,
                                    shadowOffset = 2.5.dp
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.5.dp,
                                color = ArenaColors.ElectricGreen
                            )
                            Text("Thinking with Gemini…", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                        }
                    }
                }

                is CoachRequestState.Streaming -> {
                    item(key = "coach_streaming") {
                        CoachMessageBubble(
                            message = CoachChatMessage(
                                id = -1L,
                                isUser = false,
                                text = req.partialText,
                                modelLabel = "${req.modelLabel} • live"
                            )
                        )
                    }
                }

                else -> Unit
            }
        }

        // Bottom Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .comicPanel(
                    background = ArenaColors.SurfaceDark,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 14.dp,
                    borderWidth = 2.5.dp,
                    shadowOffset = 3.dp
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Ask Gemini about chess…", color = ArenaColors.TextMuted) },
                singleLine = false,
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArenaColors.ElectricGreen,
                    unfocusedBorderColor = ArenaColors.BorderHairline,
                    focusedTextColor = ArenaColors.TextPrimary,
                    unfocusedTextColor = ArenaColors.TextPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("gemini_prompt_input")
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .comicPanel(
                        background = if (draft.isNotBlank() && !isBusy) ArenaColors.ElectricGreen else ArenaColors.SurfaceHighlight,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 12.dp,
                        borderWidth = 2.dp,
                        shadowOffset = 2.dp
                    )
                    .clickable(enabled = draft.isNotBlank() && !isBusy) {
                        val text = draft
                        draft = ""
                        onSendPrompt(text)
                    }
                    .testTag("gemini_send_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send question",
                    tint = if (draft.isNotBlank() && !isBusy) ArenaColors.TextOnAccent else ArenaColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun CoachMessageBubble(message: CoachChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .comicPanel(
                    background = if (message.isUser) ArenaColors.TacticalCyan else ArenaColors.SurfaceElevated,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 14.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!message.isUser && !message.modelLabel.isNullOrBlank()) {
                Text(
                    text = message.modelLabel.uppercase(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = ArenaColors.ElectricGreen
                )
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isUser) ArenaColors.TextOnAccent else ArenaColors.TextPrimary
            )
        }
    }
}
