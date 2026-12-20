package com.holoai.assistant.browser

import android.net.Uri
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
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

    /**
     * Page snapshot for the AI: visible text plus every visible button/link/field,
     * so it can act on the page by visible text (the in-app equivalent of browser automation).
     */
    suspend fun snapshotPage(): String = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext "Built-in browser is not open yet; open the Browser tab or load a URL first."
        delay(1000)
        val script = """
            (function() {
                function label(el) {
                    return (el.getAttribute('aria-label') || el.innerText || el.value || el.placeholder || el.name || el.id || '')
                        .trim().replace(/\s+/g, ' ').slice(0, 80);
                }
                function visible(el) {
                    var r = el.getBoundingClientRect();
                    return r.width > 0 && r.height > 0;
                }
                var els = Array.from(document.querySelectorAll('a[href],button,input,select,textarea,[role="button"]'))
                    .filter(visible).slice(0, 60);
                var items = els.map(function(el, i) {
                    return (i + 1) + '. <' + el.tagName.toLowerCase() + (el.type ? (':' + el.type) : '') + '> ' + label(el);
                }).join('\n');
                var body = document.body ? document.body.innerText : '';
                return 'Title: ' + document.title + '\nURL: ' + location.href + '\n\nVisible text:\n' + body.slice(0, 3000)
                    + '\n\nActionable elements:\n' + items;
            })();
        """.trimIndent()
        evalJsOnMain(wv, script)
    }

    suspend fun clickByText(target: String): String = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext "Built-in browser is not open yet."
        delay(800)
        val raw = JSONObject.quote(target)
        val script = """
            (function() {
                var raw = $raw;
                var q = raw.toLowerCase();
                function label(el) {
                    return (el.getAttribute('aria-label') || el.innerText || el.value || el.placeholder || el.name || el.id || '')
                        .trim().replace(/\s+/g, ' ');
                }
                var els = Array.from(document.querySelectorAll('a[href],button,input,[role="button"]')).filter(function(el) {
                    var r = el.getBoundingClientRect();
                    return r.width > 0 && r.height > 0;
                });
                for (var i = 0; i < els.length; i++) {
                    if (label(els[i]).toLowerCase().indexOf(q) >= 0) {
                        els[i].scrollIntoView({ block: 'center' });
                        els[i].click();
                        return 'Clicked: ' + label(els[i]);
                    }
                }
                return 'No visible element matching "' + raw + '". Visible options: '
                    + els.slice(0, 25).map(label).join(' | ');
            })();
        """.trimIndent()
        evalJsOnMain(wv, script)
    }

    suspend fun fillField(target: String, value: String): String = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext "Built-in browser is not open yet."
        delay(800)
        val rawTarget = JSONObject.quote(target)
        val rawValue = JSONObject.quote(value)
        val script = """
            (function() {
                var rawTarget = $rawTarget;
                var rawValue = $rawValue;
                var q = rawTarget.toLowerCase();
                function setVal(el, val) {
                    try {
                        var proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                        var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                        if (desc && desc.set) { desc.set.call(el, val); } else { el.value = val; }
                    } catch (e) { el.value = val; }
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                function fieldLabel(el) {
                    return (el.getAttribute('aria-label') || el.placeholder || el.name || el.id || el.type || '').toLowerCase();
                }
                var fields = Array.from(document.querySelectorAll('input,textarea,select')).filter(function(el) {
                    var r = el.getBoundingClientRect();
                    return r.width > 0 && r.height > 0;
                });
                for (var i = 0; i < fields.length; i++) {
                    if (fieldLabel(fields[i]).indexOf(q) >= 0) {
                        fields[i].focus();
                        setVal(fields[i], rawValue);
                        return 'Filled "' + fieldLabel(fields[i]) + '" with: ' + rawValue;
                    }
                }
                return 'No field matching "' + rawTarget + '". Fields on page: '
                    + fields.slice(0, 20).map(fieldLabel).join(' | ');
            })();
        """.trimIndent()
        evalJsOnMain(wv, script)
    }

    suspend fun submitPage(): String = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext "Built-in browser is not open yet."
        delay(800)
        val script = """
            (function() {
                if (document.forms && document.forms.length > 0) {
                    var f = document.forms[0];
                    if (f.requestSubmit) { f.requestSubmit(); } else { f.submit(); }
                    return 'Submitted the first form on the page.';
                }
                var els = Array.from(document.querySelectorAll('button,input[type="submit"]'));
                for (var i = 0; i < els.length; i++) {
                    var t = (els[i].innerText || els[i].value || '').toLowerCase();
                    if (t.indexOf('submit') >= 0 || t.indexOf('search') >= 0) {
                        els[i].click();
                        return 'Clicked: ' + (els[i].innerText || els[i].value);
                    }
                }
                return 'No form or submit button found on this page.';
            })();
        """.trimIndent()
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
