package com.holoai.assistant.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holoai.assistant.phone.PhoneBridge
import com.holoai.assistant.ui.theme.HoloColors
import kotlinx.coroutines.launch

@Composable
fun PhoneControlScreen() {
    val context = LocalContext.current
    val connected by PhoneBridge.connected.collectAsState()
    val nodes by PhoneBridge.lastNodes.collectAsState()
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HoloColors.DeepSpace)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Accessibility Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(HoloColors.GlassCard)
                .border(
                    1.dp,
                    if (connected) HoloColors.HoloEmerald else HoloColors.HoloWarn,
                    RoundedCornerShape(16.dp)
                )
                .padding(14.dp)
        ) {
            Text(
                text = if (connected) "ACCESSIBILITY CONTROL: ACTIVE" else "ACCESSIBILITY CONTROL: INACTIVE",
                color = if (connected) HoloColors.HoloEmerald else HoloColors.HoloWarn,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (connected) {
                    "HoloAI can read on-screen UI elements and perform taps, swipes, typing, and global navigation across your phone."
                } else {
                    "Android requires this one-time permission — no app can control the phone without you granting it. Tap below, open 'HoloAI Phone Controller', and turn it on. After that, HoloAI can navigate apps for you."
                },
                color = HoloColors.TextMuted,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = HoloColors.HoloCyan,
                    contentColor = Color(0xFF040712)
                )
            ) {
                Text(if (connected) "Accessibility Settings" else "Enable Accessibility Service")
            }
        }

        // Quick Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { PhoneBridge.globalAction("back") },
                modifier = Modifier.weight(1f)
            ) { Text("Back", color = HoloColors.TextPrimary) }
            OutlinedButton(
                onClick = { PhoneBridge.globalAction("home") },
                modifier = Modifier.weight(1f)
            ) { Text("Home", color = HoloColors.TextPrimary) }
            OutlinedButton(
                onClick = { PhoneBridge.globalAction("recents") },
                modifier = Modifier.weight(1f)
            ) { Text("Recents", color = HoloColors.TextPrimary) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { scope.launch { PhoneBridge.swipe("down") } },
                modifier = Modifier.weight(1f)
            ) { Text("Scroll ↓", color = HoloColors.TextPrimary) }
            OutlinedButton(
                onClick = { scope.launch { PhoneBridge.swipe("up") } },
                modifier = Modifier.weight(1f)
            ) { Text("Scroll ↑", color = HoloColors.TextPrimary) }
            Button(
                onClick = { PhoneBridge.readScreen() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = HoloColors.HoloViolet)
            ) { Text("Scan UI") }
        }

        Text(
            text = "Captured UI Elements (${nodes.size})",
            color = HoloColors.HoloCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(nodes) { node ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HoloColors.GlassSurface)
                        .border(1.dp, HoloColors.BorderGlow, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val title = node.text.ifEmpty { node.contentDesc.ifEmpty { node.viewId.ifEmpty { "(element)" } } }
                        Text(title, color = HoloColors.TextPrimary, fontSize = 13.sp)
                        Text(
                            "center=(${node.centerX}, ${node.centerY}) clickable=${node.clickable}",
                            color = HoloColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch { PhoneBridge.tap(node.centerX.toFloat(), node.centerY.toFloat()) }
                        }
                    ) {
                        Text("Tap", fontSize = 12.sp, color = HoloColors.HoloCyan)
                    }
                }
            }
        }
    }
}
