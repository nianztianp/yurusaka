package io.github.nianztianp.yurusaka.ui.route

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.nianztianp.yurusaka.platform.gmaps.GoogleMapsLauncher
import io.github.nianztianp.yurusaka.ui.common.KeyboardAwareBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.nianztianp.yurusaka.R

/**
 * In-app WebView for the Google Maps **web** directions link (design §7.7). Used when a Custom Tab would be handed
 * to the Maps app, which drops the time. Everything stays in this WebView: links with other schemes
 * (`intent:`, `googlemaps:`, `market:`) are blocked, and the web page's 「アプリで開く」 banner is hidden after load.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapsWebScreen(url: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var progress by remember { mutableStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    // Set when the load failed or the page stayed empty (the WebView showed a blank page on the owner's phone).
    var failed by remember { mutableStateOf(false) }
    var finishedLoads by remember { mutableStateOf(0) }
    // A blank page leaves nothing to step back through, so Back / ← leave at once; otherwise they walk the page history first.
    fun goBack() {
        val w = webView
        if (!failed && w != null && w.canGoBack()) w.goBack() else onBack()
    }
    // After a load finishes, give the page a few seconds to draw; no visible text means a blank page.
    LaunchedEffect(finishedLoads) {
        if (finishedLoads == 0) return@LaunchedEffect
        delay(6000)
        webView?.evaluateJavascript("(document.body&&document.body.innerText||'').trim().length") { len ->
            if ((len?.toIntOrNull() ?: 0) < 20) failed = true
        }
    }
    KeyboardAwareBackHandler(enabled = true) { goBack() }
    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth()) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::goBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.web_back)) }
                    Text(stringResource(R.string.web_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { GoogleMapsLauncher.openInBrowser(context, webView?.url ?: url) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.web_open_browser))
                    }
                    IconButton(onClick = onBack) { Icon(Icons.Filled.Close, stringResource(R.string.web_close)) }
                }
                if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                // A WebView holds a lot of memory and its Activity: release it with the screen.
                onRelease = { view ->
                    view.stopLoading()
                    view.destroy()
                    webView = null
                },
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        // Google serves the full Maps page to Chrome, not to a WebView: drop the "wv" marker.
                        settings.userAgentString = settings.userAgentString.replace("; wv)", ")").replace(" Version/4.0", "")
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme
                                return scheme != "https" && scheme != "http" // never leave for the Maps app / Play Store
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                progress = 5
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }

                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                                if (request.isForMainFrame && errorResponse.statusCode >= 400) failed = true
                            }

                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                failed = true
                                return true // handled: don't kill the app
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                progress = 100
                                finishedLoads++
                                view.evaluateJavascript(HIDE_OPEN_IN_APP_JS, null)
                            }
                        }
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        // Japanese, always (design G2); `hl=ja` is already in the URL.
                        loadUrl(url, mapOf("Accept-Language" to "ja-JP,ja;q=0.9"))
                        webView = this
                    }
                },
            )
            if (failed) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.web_blank), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { GoogleMapsLauncher.openInBrowser(context, url) }) { Text(stringResource(R.string.web_open_browser)) }
                }
            }
            }
        }
    }
}

/** Hides banners that push to the app, which would lose the time. Best effort: the page is Google's. */
private const val HIDE_OPEN_IN_APP_JS = """
(function(){
  var re = /アプリで開く|アプリを開く|アプリを使用|Open app|Open in app|Use the app/i;
  function hide(){
    document.querySelectorAll('a,button,div[role=button]').forEach(function(e){
      var t=(e.innerText||e.getAttribute('aria-label')||'').trim();
      if(t && t.length<40 && re.test(t)){ e.style.display='none'; }
    });
  }
  hide(); setTimeout(hide,1500); setTimeout(hide,4000);
})();
"""
