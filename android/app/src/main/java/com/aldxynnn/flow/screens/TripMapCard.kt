package com.aldxynnn.flow.screens

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import com.aldxynnn.flow.BuildConfig
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAccent
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private const val TAG = "TripMapCard"
private const val CONSOLE_TAG = "FlowMapWebView"
private const val MAP_ASSET_URL = "https://appassets.androidplatform.net/assets/flow_map.html"
private const val FALLBACK_LATITUDE = -6.2088
private const val FALLBACK_LONGITUDE = 106.8456

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TripMapCard(
    trip: Trip,
    locations: List<TripLocation>,
    totalDistanceMeters: Double? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val orderedLocations = remember(locations) {
        locations.sortedBy { it.recordedAt }
    }

    val latest = orderedLocations.lastOrNull()
    val currentLatitude = latest?.latitude ?: trip.latitude
    val currentLongitude = latest?.longitude ?: trip.longitude
    val centerLatitude = currentLatitude ?: FALLBACK_LATITUDE
    val centerLongitude = currentLongitude ?: FALLBACK_LONGITUDE

    var mapWebView by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context.applicationContext))
            .build()
    }

    fun buildSafeMapJson(): String {
        val pointsArray = JSONArray()
        if (orderedLocations.isNotEmpty()) {
            orderedLocations.forEach { point ->
                if (point.latitude.isFinite() && point.longitude.isFinite()) {
                    pointsArray.put(
                        JSONObject()
                            .put("latitude", point.latitude)
                            .put("longitude", point.longitude)
                            .put("recordedAt", point.recordedAt)
                    )
                }
            }
        } else if (currentLatitude != null && currentLongitude != null &&
            currentLatitude.isFinite() && currentLongitude.isFinite()
        ) {
            pointsArray.put(
                JSONObject()
                    .put("latitude", currentLatitude)
                    .put("longitude", currentLongitude)
                    .put("recordedAt", trip.lastLocationAt.orEmpty())
            )
        }

        val centerObj = JSONObject()
            .put("latitude", centerLatitude)
            .put("longitude", centerLongitude)

        return JSONObject()
            .put("points", pointsArray)
            .put("center", centerObj)
            .put("code", trip.code)
            .toString()
    }

    fun pushMapData(webView: WebView) {
        if (!pageReady) return
        val safeJson = buildSafeMapJson()
        // Pass as a JSON string parsed via JSON.parse to prevent JS injection across any character set.
        val quoted = JSONObject.quote(safeJson)
        webView.evaluateJavascript("window.updateFlowMap && window.updateFlowMap(JSON.parse($quoted));", null)
    }

    LaunchedEffect(pageReady, orderedLocations, trip.latitude, trip.longitude, trip.lastLocationAt) {
        if (pageReady) {
            mapWebView?.let(::pushMapData)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val webView = mapWebView ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> webView.onResume()
                Lifecycle.Event.ON_PAUSE -> webView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mapWebView?.apply {
                stopLoading()
                loadUrl("about:blank")
                onPause()
                destroy()
            }
            mapWebView = null
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (trip.status == "IN_PROGRESS") "GPS UPDATES" else "ROUTE HISTORY",
                        color = FlowAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = if (trip.status == "IN_PROGRESS") "Last known position" else "Recorded route",
                        color = FlowInk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val distanceSuffix = totalDistanceMeters
                    ?.takeIf { it > 0.0 }
                    ?.let { meters ->
                        if (meters >= 1000.0) {
                            String.format(Locale.US, " · %.1f km", meters / 1000.0)
                        } else {
                            String.format(Locale.US, " · %.0f m", meters)
                        }
                    }
                    .orEmpty()

                Text(
                    text = "${locations.size} GPS points$distanceSuffix",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(235.dp)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            setBackgroundColor(AndroidColor.rgb(245, 245, 243))
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)

                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                    if (BuildConfig.DEBUG && consoleMessage != null) {
                                        val msg = "${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                                        when (consoleMessage.messageLevel()) {
                                            ConsoleMessage.MessageLevel.ERROR -> Log.e(CONSOLE_TAG, msg)
                                            ConsoleMessage.MessageLevel.WARNING -> Log.w(CONSOLE_TAG, msg)
                                            else -> Log.d(CONSOLE_TAG, msg)
                                        }
                                    }
                                    return true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): WebResourceResponse? {
                                    return assetLoader.shouldInterceptRequest(request.url)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    pageReady = true
                                    pushMapData(this@apply)
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (BuildConfig.DEBUG) {
                                        Log.w(
                                            TAG,
                                            "WebView error url=${request?.url} code=${error?.errorCode} desc=${error?.description}"
                                        )
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    if (BuildConfig.DEBUG) {
                                        Log.w(
                                            TAG,
                                            "WebView HTTP ${errorResponse?.statusCode} url=${request?.url}"
                                        )
                                    }
                                }
                            }

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                cacheMode = WebSettings.LOAD_DEFAULT
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }

                            if (BuildConfig.DEBUG) {
                                WebView.setWebContentsDebuggingEnabled(true)
                            }

                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )

                            loadUrl(MAP_ASSET_URL)
                            mapWebView = this
                        }
                    }
                )
            }
        }
    }
}
