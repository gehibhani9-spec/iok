package com.holoai.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holoai.assistant.ai.ChatMessage
import com.holoai.assistant.ai.HoloOrbState
import com.holoai.assistant.ai.MessageRole
import com.holoai.assistant.ui.holo.HoloOrbView
import com.holoai.assistant.ui.theme.HoloColors
import kotlinx.coroutines.CancellationException

@Composable
fun HoloChatScreen(
    messages: List<ChatMessage>,
    orbState: HoloOrbState,
    providerLabel: String,
    hasApiKey: Boolean,
    onSend: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, messages.lastOrNull()?.content) {
        val targetIndex = messages.lastIndex
        if (targetIndex >= 0) {
            try {
                listState.animateScrollToItem(targetIndex)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Scroll target raced with a new message; the next update re-scrolls.
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF040712), Color(0xFF09112A), Color(0xFF040712))
                )
            )
    ) {
        // 3D Hologram Hero Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(215.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.radialGradient(
                        listOf(Color(0x551A2A5E), Color(0x99060B1A))
                    )
                )
                .border(1.dp, HoloColors.BorderGlow, RoundedCornerShape(20.dp))
        ) {
            HoloOrbView(
                orbState = orbState,
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "HOLO.AI // CORE",
                        color = HoloColors.HoloCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "$providerLabel • ${orbState.name}",
                        color = HoloColors.TextMuted,
                        fontSize = 11.sp
                    )
                }

                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear Chat",
                        tint = HoloColors.TextMuted
                    )
                }
            }

            if (!hasApiKey) {
                AssistChip(
                    onClick = onOpenSettings,
                    label = { Text("Add API Key in Settings", fontSize = 11.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color(0xAA2D1B4E),
                        labelColor = HoloColors.HoloCyan
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                )
            }
        }

        // Streaming Conversation
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                HoloMessageBubble(msg)
            }
        }

        // Quick Action Prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val quickPrompts = listOf(
                "Read my screen",
                "Open YouTube",
                "Search the web for AI news",
                "Browse wikipedia.org",
                "Explain quantum computing"
            )
            quickPrompts.forEach { prompt ->
                AssistChip(
                    onClick = { onSend(prompt) },
                    label = { Text(prompt, fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = HoloColors.GlassCard,
                        labelColor = HoloColors.TextPrimary
                    )
                )
            }
        }

        // Command Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask anything or command your phone...", color = HoloColors.TextMuted) },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HoloColors.HoloCyan,
                    unfocusedBorderColor = HoloColors.BorderGlow,
                    focusedContainerColor = HoloColors.GlassSurface,
                    unfocusedContainerColor = HoloColors.GlassSurface,
                    focusedTextColor = HoloColors.TextPrimary,
                    unfocusedTextColor = HoloColors.TextPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (input.isNotBlank()) {
                            onSend(input)
                            input = ""
                        }
                    }
                )
            )

            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        onSend(input)
                        input = ""
                    }
                },
                enabled = orbState == HoloOrbState.IDLE && input.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(HoloColors.HoloCyan, HoloColors.HoloViolet))
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = Color(0xFF040712)
                )
            }
        }
    }
}

@Composable
private fun HoloMessageBubble(msg: ChatMessage) {
    val isUser = msg.role == MessageRole.USER
    val isTool = msg.role == MessageRole.TOOL

    val bg = when {
        isUser -> Brush.linearGradient(listOf(Color(0xCC3B2878), Color(0xCC1E3A5F)))
        isTool -> Brush.linearGradient(listOf(Color(0xAA0A2A24), Color(0xAA081B1E)))
        else -> Brush.linearGradient(listOf(Color(0xCC111936), Color(0xCC0C1228)))
    }
    val border = when {
        isUser -> Color(0x66A855F7)
        isTool -> Color(0x5510B981)
        else -> HoloColors.BorderGlow
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.84f else 0.95f)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (!isUser && msg.providerLabel.isNotEmpty()) {
                Text(
                    text = if (msg.isStreaming) "${msg.providerLabel} • streaming" else msg.providerLabel,
                    color = if (isTool) HoloColors.HoloEmerald else HoloColors.HoloCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = msg.content,
                color = HoloColors.TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 20.sp
            )
        }
    }
}
