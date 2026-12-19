package com.holoai.assistant.browser

import android.net.Uri
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

data class BrowserState(
    val url: String = "https://duckduckgo.com",
    val title: String = "HoloBrowser",
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false
)

class BrowserController {
    private val _state = MutableStateFlow(BrowserState())
    val state: StateFlow<BrowserState> = _state.asStateFlow()

    @Volatile
    private var webView: WebView? = null

    fun attachWebView(wv: WebView) {
        webView = wv
    }

    fun updateMeta(url: String?, title: String?, progress: Int, back: Boolean, forward: Boolean) {
        _state.value = _state.value.copy(
            url = url ?: _state.value.url,
            title = title?.ifBlank { url ?: "HoloBrowser" } ?: _state.value.title,
            progress = progress,
            canGoBack = back,
            canGoForward = forward
        )
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://duckduckgo.com"
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else if (trimmed.contains('.') && !trimmed.contains(' ')) {
            "https://$trimmed"
        } else {
            "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
        }
    }

    suspend fun loadUrl(raw: String): String = withContext(Dispatchers.Main) {
        val normalized = normalizeUrl(raw)
        _state.value = _state.value.copy(url = normalized)
        webView?.loadUrl(normalized)
        normalized
    }

    suspend fun search(query: String): String {
        val url = "https://duckduckgo.com/?q=${Uri.encode(query.trim())}"
        return loadUrl(url)
    }

    fun goBack() {
        webView?.post { if (webView?.canGoBack() == true) webView?.goBack() }
    }

    fun goForward() {
        webView?.post { if (webView?.canGoForward() == true) webView?.goForward() }
    }

    fun reload() {
        webView?.post { webView?.reload() }
    }

    suspend fun readPageText(): String = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext "Built-in browser is not open yet; open the Browser tab or load a URL first."
        val script = """
            (function() {
                var title = document.title || '';
                var body = document.body ? document.body.innerText : '';
                var links = Array.from(document.querySelectorAll('a[href]'))
                    .slice(0, 15)
                    .map(function(a, i) { return (i+1) + '. ' + (a.innerText || a.href).trim() + ' -> ' + a.href; })
                    .join('\n');
                return 'Title: ' + title + '\nURL: ' + location.href + '\n\n' + body.slice(0, 3500) + (links ? '\n\nTop Links:\n' + links : '');
            })();
        """.trimIndent()
        evalJsOnMain(wv, script)
    }

    suspend fun evalJs(script: String): String = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext "Browser WebView is not attached yet."
        evalJsOnMain(wv, script)
    }

    private suspend fun evalJsOnMain(wv: WebView, script: String): String =
        suspendCancellableCoroutine { cont ->
            wv.evaluateJavascript(script) { result ->
                if (cont.isActive) {
                    val cleaned = result
                        ?.removeSurrounding("\"")
                        ?.replace("\\n", "\n")
                        ?.replace("\\\"", "\"")
                        .orEmpty()
                    cont.resume(cleaned)
                }
            }
        }
}
