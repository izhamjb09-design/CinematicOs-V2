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
    "com.disney.disneyplus" to site("https://www.disneyplus.com/", "disneyplus.com", "/(play|video)/"),
    "com.amazon.avod.thirdpartyclient" to site("https://www.primevideo.com/", "primevideo.com", "/detail/"))

fun Site.owns(uri: Uri) = uri.scheme == "https" && uri.host.orEmpty().let { it == domain || it.endsWith(".$domain") }
