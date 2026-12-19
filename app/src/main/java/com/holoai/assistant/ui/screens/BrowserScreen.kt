package com.holoai.assistant.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.holoai.assistant.browser.BrowserController
import com.holoai.assistant.ui.theme.HoloColors
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    browserController: BrowserController,
    onAskAiAboutPage: () -> Unit
) {
    val state by browserController.state.collectAsState()
    var urlInput by remember { mutableStateOf(state.url) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.url) {
        urlInput = state.url
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HoloColors.DeepSpace)
    ) {
        // Holographic Address & Controls Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(HoloColors.GlassSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { browserController.goBack() }, enabled = state.canGoBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (state.canGoBack) HoloColors.HoloCyan else HoloColors.TextMuted
                    )
                }
                IconButton(onClick = { browserController.goForward() }, enabled = state.canGoForward) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = if (state.canGoForward) HoloColors.HoloCyan else HoloColors.TextMuted
                    )
                }
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("Enter URL or search...", fontSize = 13.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HoloColors.HoloCyan,
                        unfocusedBorderColor = HoloColors.BorderGlow,
                        focusedContainerColor = HoloColors.DeepSpace,
                        unfocusedContainerColor = HoloColors.DeepSpace,
                        focusedTextColor = HoloColors.TextPrimary,
                        unfocusedTextColor = HoloColors.TextPrimary
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { scope.launch { browserController.loadUrl(urlInput) } }
                    )
                )
                IconButton(onClick = { browserController.reload() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reload",
                        tint = HoloColors.HoloCyan
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.title.take(40),
                    color = HoloColors.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onAskAiAboutPage,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HoloColors.HoloViolet,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("Ask AI", fontSize = 12.sp)
                }
            }
        }

        if (state.progress in 1..99) {
            LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = HoloColors.HoloCyan,
                trackColor = HoloColors.DeepSpace
            )
        }

        // Native WebView
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(6.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, HoloColors.BorderGlow, RoundedCornerShape(14.dp)),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            browserController.updateMeta(
                                url = url,
                                title = view?.title,
                                progress = 15,
                                back = view?.canGoBack() == true,
                                forward = view?.canGoForward() == true
                            )
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            browserController.updateMeta(
                                url = url,
                                title = view?.title,
                                progress = 100,
                                back = view?.canGoBack() == true,
                                forward = view?.canGoForward() == true
                            )
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            browserController.updateMeta(
                                url = view?.url,
                                title = view?.title,
                                progress = newProgress,
                                back = view?.canGoBack() == true,
                                forward = view?.canGoForward() == true
                            )
                        }
                    }

                    browserController.attachWebView(this)
                    loadUrl(state.url)
                }
            }
        )
    }
}
