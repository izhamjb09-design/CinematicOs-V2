package com.cinematic.os

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Official website of a streaming app. [watch] marks addresses of a title, which belong to the app itself. */
class Site(val home: String, val domain: String, val watch: Regex)

private fun site(home: String, domain: String, watch: String) = Site(home, domain, Regex(watch))
val sites = mapOf(
    "com.vuclip.viu" to site("https://www.viu.com/ott/my/", "viu.com", "/(vod|playlist)/"),
    "com.iqiyi.i18n" to site("https://www.iq.com/?lang=ms_my", "iq.com", "^/(play|album)/"),
    "com.netflix.mediaclient" to site("https://www.netflix.com/browse", "netflix.com", "/(title|watch)/"),
    "com.google.android.youtube" to site("https://m.youtube.com/", "youtube.com", "^/(watch|shorts/)"),
    "com.disney.disneyplus" to site("https://www.disneyplus.com/", "disneyplus.com", "/(play|video)/"),
    "com.amazon.avod.thirdpartyclient" to site("https://www.primevideo.com/", "primevideo.com", "/detail/"))

/** Official websites of music services, matched by name so changed versions of an app work too. A song opens in the app itself. */
fun musicSite(pkg: String): Site? = when {
    "youtube.music" in pkg -> site("https://music.youtube.com/", "youtube.com", "^/watch")
    "spotify" in pkg -> site("https://open.spotify.com/", "spotify.com", "/(track|episode)/")
    "joox" in pkg -> site("https://www.joox.com/my", "joox.com", "/single/")
    "soundcloud" in pkg -> site("https://m.soundcloud.com/discover", "soundcloud.com", "^/(?!discover|search|you|charts|pages|legal|signin)[^/]+/(?!sets|tracks|albums|likes|followers)[^/]+$")
    else -> null
}

private const val QUIET = "document.querySelectorAll('video,audio').forEach(function(m){m.pause()})"

fun Site.owns(uri: Uri) = uri.scheme == "https" && uri.host.orEmpty().let { it == domain || it.endsWith(".$domain") }

/** Opens the title in its own app; if the app does not take the address, the app simply opens. */
private fun openTitle(context: Context, pkg: String, uri: Uri) {
    val tries = listOfNotNull(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg), context.packageManager.getLaunchIntentForPackage(pkg))
    tries.any { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
}

/** Choose what fills the Movies tab. Apps without a website here open as usual. */
@Composable
fun SourceBar(apps: List<App>, chosen: String, choose: (String) -> Unit, open: (App) -> Unit, add: () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        FilterChip(chosen.isEmpty(), { choose("") }, { Text(say("Overview", "Ringkasan")) })
        apps.sortedByDescending { it.pkg in sites }.forEach { app ->
            FilterChip(chosen == app.pkg, { if (app.pkg in sites) choose(app.pkg) else open(app) }, { Text(app.name) },
                leadingIcon = { Image(app.icon, null, Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))) },
                trailingIcon = if (app.pkg in sites) null else ({ LineIcon("right", size = 14.dp) }))
        }
        AssistChip(add, { Text(say("Add app", "Tambah aplikasi")) }, leadingIcon = { LineIcon("plus", size = 16.dp) })
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SiteView(pkg: String, site: Site, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var failed by remember(pkg) { mutableStateOf(false) }
    var loading by remember(pkg) { mutableStateOf(true) }
    var canBack by remember(pkg) { mutableStateOf(false) }
    var attempt by remember(pkg) { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    BackHandler(canBack) { web?.goBack() }
    val lifecycle = (context as androidx.activity.ComponentActivity).lifecycle
    DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) web?.onPause() else if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) web?.onResume()
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    Box(modifier.clip(RoundedCornerShape(topStart = Radius.large, topEnd = Radius.large))) {
        key(pkg, attempt) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                WebView(c).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        private fun isTitle(uri: Uri) = site.owns(uri) && site.watch.containsMatchIn(uri.path.orEmpty())
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val uri = request.url
                            if (!request.isForMainFrame) return false
                            if (isTitle(uri)) { openTitle(context, pkg, uri); return true }
                            if (site.owns(uri)) return false
                            // Other websites go to the browser, and only after a real tap
                            if (request.hasGesture() && uri.scheme == "https") runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            return true
                        }
                        // These sites change page without loading, which only shows up here
                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canBack = view.canGoBack()
                            val uri = Uri.parse(url.orEmpty())
                            if (!isReload && isTitle(uri)) {
                                openTitle(context, pkg, uri)
                                view.post { if (view.canGoBack()) view.goBack() else view.loadUrl(site.home) }
                                // The app plays it, so the page itself stays silent
                                listOf(0L, 400L, 1200L, 2500L).forEach { ms -> view.postDelayed({ view.evaluateJavascript(QUIET, null) }, ms) }
                            }
                        }
                        override fun onPageFinished(view: WebView, url: String?) { loading = false }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) { failed = true; loading = false }
                        }
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { failed = true; attempt++; return true }
                    }
                    loadUrl(site.home)
                    web = this
                }
            }, onRelease = { if (web === it) web = null; it.stopLoading(); it.destroy() })
        }
        if (failed) Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text(say("This page could not load. Check the internet connection.", "Halaman ini tidak dapat dimuatkan. Semak sambungan internet."))
                Button({ failed = false; loading = true; attempt++ }) { Text(say("Try again", "Cuba lagi")) }
            }
        } else if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
    }
}
