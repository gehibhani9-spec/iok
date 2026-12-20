package com.holoai.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holoai.assistant.ai.AiProvider
import com.holoai.assistant.ai.SettingsConfig
import com.holoai.assistant.ui.theme.HoloColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: SettingsConfig,
    fetchedModels: Map<AiProvider, List<String>>,
    statusMessage: Pair<Boolean, String>?,
    isBusy: Boolean,
    onSave: (SettingsConfig) -> Unit,
    onFetchModels: (SettingsConfig) -> Unit,
    onTestConnection: (SettingsConfig) -> Unit
) {
    var provider by remember(config) { mutableStateOf(config.provider) }
    var geminiKey by remember(config) { mutableStateOf(config.geminiKey) }
    var claudeKey by remember(config) { mutableStateOf(config.claudeKey) }
    var openAiKey by remember(config) { mutableStateOf(config.openAiKey) }
    var openRouterKey by remember(config) { mutableStateOf(config.openRouterKey) }
    var extraKeys by remember(config) { mutableStateOf(config.apiKeys) }
    var modelsMap by remember(config) { mutableStateOf(config.modelsByProvider) }
    var baseUrlsMap by remember(config) { mutableStateOf(config.baseUrlsByProvider) }
    var systemPrompt by remember(config) { mutableStateOf(config.systemPrompt) }
    var localSavedNote by remember { mutableStateOf<String?>(null) }

    fun buildConfig(targetProvider: AiProvider = provider): SettingsConfig = SettingsConfig(
        provider = targetProvider,
        geminiKey = geminiKey,
        claudeKey = claudeKey,
        openAiKey = openAiKey,
        openRouterKey = openRouterKey,
        modelsByProvider = modelsMap,
        baseUrlsByProvider = baseUrlsMap,
        systemPrompt = systemPrompt,
        apiKeys = extraKeys
    )

    val currentModel = modelsMap[provider].orEmpty()
    val currentBaseUrl = baseUrlsMap[provider].orEmpty()
    val modelChips = (fetchedModels[provider].orEmpty() + provider.suggestedModels).distinct()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HoloColors.DeepSpace)
    ) {
        // Sticky Action Header so changes are always 1 tap away
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(HoloColors.GlassSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CLOUD AI BRAIN SETTINGS",
                    color = HoloColors.HoloCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.2.sp
                )
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = HoloColors.HoloCyan
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val c = buildConfig()
                        onSave(c)
                        localSavedNote = "Saved ${c.provider.displayName} (${c.activeModel()})"
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HoloColors.HoloCyan,
                        contentColor = Color(0xFF040712)
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        localSavedNote = null
                        onFetchModels(buildConfig())
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Fetch Models", color = HoloColors.TextPrimary, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        localSavedNote = null
                        onTestConnection(buildConfig())
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test", color = HoloColors.HoloEmerald, fontSize = 12.sp)
                }
            }

            val banner = statusMessage ?: localSavedNote?.let { true to it }
            if (banner != null) {
                val (ok, msg) = banner
                val tint = if (ok) HoloColors.HoloEmerald else HoloColors.HoloWarn
                Text(
                    text = msg,
                    color = tint,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HoloColors.GlassCard)
                        .border(1.dp, tint, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Active Provider", color = HoloColors.TextMuted, fontSize = 12.sp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProvider.entries.forEach { item ->
                    ProviderChip(item, provider) {
                        provider = it
                        onSave(buildConfig(it))
                    }
                }
            }

            if (provider.signupHint.isNotBlank()) {
                Text(provider.signupHint, color = HoloColors.HoloCyan, fontSize = 12.sp)
            }

            // Active Provider's API Key right at the top
            when (provider) {
                AiProvider.GEMINI -> SecretField("Google Gemini API Key", geminiKey) {
                    geminiKey = it; localSavedNote = null
                }
                AiProvider.CLAUDE -> SecretField("Anthropic Claude API Key", claudeKey) {
                    claudeKey = it; localSavedNote = null
                }
                AiProvider.OPENAI -> SecretField("OpenAI API Key", openAiKey) {
                    openAiKey = it; localSavedNote = null
                }
                AiProvider.OPENROUTER, AiProvider.OPENROUTER_FREE ->
                    SecretField("OpenRouter API Key", openRouterKey) {
                        openRouterKey = it; localSavedNote = null
                    }
                else -> SecretField(
                    label = "${provider.displayName} API Key" + if (provider.requiresKey) "" else " (optional)",
                    value = extraKeys[provider.name].orEmpty()
                ) {
                    extraKeys = extraKeys + (provider.name to it)
                    localSavedNote = null
                }
            }

            // Per-Provider Model Input + Clickable Presets / Fetched Models
            PlainField(
                label = "${provider.displayName} Model (default: ${provider.defaultModel})",
                value = currentModel,
                onValueChange = {
                    modelsMap = modelsMap + (provider to it)
                    localSavedNote = null
                }
            )

            if (modelChips.isNotEmpty()) {
                Text(
                    text = "Tap a model to select (${if (fetchedModels[provider] != null) "live + presets" else "presets — tap Fetch Models for full list"}):",
                    color = HoloColors.TextMuted,
                    fontSize = 11.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val activeModelName = currentModel.trim().ifEmpty { provider.defaultModel }
                    modelChips.forEach { modelId ->
                        FilterChip(
                            selected = activeModelName == modelId,
                            onClick = {
                                modelsMap = modelsMap + (provider to modelId)
                                val updated = buildConfig()
                                onSave(updated)
                                localSavedNote = "Selected model: $modelId"
                            },
                            label = { Text(modelId, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HoloColors.HoloViolet,
                                selectedLabelColor = Color.White,
                                containerColor = HoloColors.GlassCard,
                                labelColor = HoloColors.TextPrimary
                            )
                        )
                    }
                }
            }

            val basePlaceholder = provider.defaultBaseUrl.ifEmpty { "https://host/v1" }
            PlainField(
                label = "${provider.displayName} Base URL (default: $basePlaceholder)",
                value = currentBaseUrl,
                onValueChange = {
                    baseUrlsMap = baseUrlsMap + (provider to it)
                    localSavedNote = null
                }
            )

            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { systemPrompt = it; localSavedNote = null },
                label = { Text("Agent System Prompt") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                colors = holoFieldColors()
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ProviderChip(
    item: AiProvider,
    selected: AiProvider,
    onSelect: (AiProvider) -> Unit
) {
    FilterChip(
        selected = item == selected,
        onClick = { onSelect(item) },
        label = { Text(item.displayName, fontSize = 12.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = HoloColors.HoloCyan,
            selectedLabelColor = Color(0xFF040712),
            containerColor = HoloColors.GlassCard,
            labelColor = HoloColors.TextPrimary
        )
    )
}

@Composable
private fun SecretField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
        colors = holoFieldColors()
    )
}

@Composable
private fun PlainField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = holoFieldColors()
    )
}

@Composable
private fun holoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = HoloColors.HoloCyan,
    unfocusedBorderColor = HoloColors.BorderGlow,
    focusedContainerColor = HoloColors.GlassSurface,
    unfocusedContainerColor = HoloColors.GlassSurface,
    focusedTextColor = HoloColors.TextPrimary,
    unfocusedTextColor = HoloColors.TextPrimary,
    focusedLabelColor = HoloColors.HoloCyan,
    unfocusedLabelColor = HoloColors.TextMuted
)
