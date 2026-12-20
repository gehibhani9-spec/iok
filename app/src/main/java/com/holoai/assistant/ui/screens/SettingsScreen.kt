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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    onSave: (SettingsConfig) -> Unit
) {
    var provider by remember(config) { mutableStateOf(config.provider) }
    var geminiKey by remember(config) { mutableStateOf(config.geminiKey) }
    var claudeKey by remember(config) { mutableStateOf(config.claudeKey) }
    var openAiKey by remember(config) { mutableStateOf(config.openAiKey) }
    var openRouterKey by remember(config) { mutableStateOf(config.openRouterKey) }
    var modelOverride by remember(config) { mutableStateOf(config.modelOverride) }
    var customBaseUrl by remember(config) { mutableStateOf(config.customBaseUrl) }
    var systemPrompt by remember(config) { mutableStateOf(config.systemPrompt) }
    var extraKeys by remember(config) { mutableStateOf(config.apiKeys) }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HoloColors.DeepSpace)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "CLOUD AI BRAIN SETTINGS",
            color = HoloColors.HoloCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            letterSpacing = 1.2.sp
        )

        Text("Active Provider", color = HoloColors.TextMuted, fontSize = 12.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AiProvider.values().forEach { item ->
                ProviderChip(item, provider) { provider = it; savedBanner = false }
            }
        }

        if (provider.signupHint.isNotBlank()) {
            Text(provider.signupHint, color = HoloColors.TextMuted, fontSize = 12.sp)
        }
        if (provider.usesExtraKey) {
            SecretField(
                label = "${provider.displayName} API Key" + if (provider.requiresKey) "" else " (optional)",
                value = extraKeys[provider.name].orEmpty()
            ) {
                extraKeys = extraKeys + (provider.name to it)
                savedBanner = false
            }
        }

        SecretField("Google Gemini API Key", geminiKey) { geminiKey = it; savedBanner = false }
        SecretField("Anthropic Claude API Key", claudeKey) { claudeKey = it; savedBanner = false }
        SecretField("OpenAI API Key", openAiKey) { openAiKey = it; savedBanner = false }
        SecretField("OpenRouter API Key", openRouterKey) { openRouterKey = it; savedBanner = false }

        PlainField(
            label = "Model Override (default: ${provider.defaultModel})",
            value = modelOverride,
            onValueChange = { modelOverride = it; savedBanner = false }
        )

        if (provider.suggestedModels.isNotEmpty()) {
            Text("Suggested models (tap to use)", color = HoloColors.TextMuted, fontSize = 12.sp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                provider.suggestedModels.forEach { model ->
                    FilterChip(
                        selected = modelOverride.trim() == model,
                        onClick = { modelOverride = model; savedBanner = false },
                        label = { Text(model, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HoloColors.HoloCyan,
                            selectedLabelColor = Color(0xFF040712),
                            containerColor = HoloColors.GlassCard,
                            labelColor = HoloColors.TextPrimary
                        )
                    )
                }
            }
        }

        PlainField(
            label = "Custom Base URL (default: ${provider.defaultBaseUrl})",
            value = customBaseUrl,
            onValueChange = { customBaseUrl = it; savedBanner = false }
        )

        OutlinedTextField(
            value = systemPrompt,
            onValueChange = { systemPrompt = it; savedBanner = false },
            label = { Text("Agent System Prompt") },
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
            colors = holoFieldColors()
        )

        Button(
            onClick = {
                onSave(
                    SettingsConfig(
                        provider = provider,
                        geminiKey = geminiKey,
                        claudeKey = claudeKey,
                        openAiKey = openAiKey,
                        openRouterKey = openRouterKey,
                        modelOverride = modelOverride,
                        customBaseUrl = customBaseUrl,
                        systemPrompt = systemPrompt,
                        apiKeys = extraKeys
                    )
                )
                savedBanner = true
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = HoloColors.HoloCyan,
                contentColor = Color(0xFF040712)
            )
        ) {
            Text("Save Configuration", fontWeight = FontWeight.Bold)
        }

        if (savedBanner) {
            Text(
                text = "Saved! Active: ${provider.displayName} (${modelOverride.ifBlank { provider.defaultModel }})",
                color = HoloColors.HoloEmerald,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(HoloColors.GlassCard)
                    .border(1.dp, HoloColors.HoloEmerald, RoundedCornerShape(10.dp))
                    .padding(10.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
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
        label = { Text(item.displayName) },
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
