package com.aldxynnn.flow.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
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
import com.aldxynnn.flow.ui.FlowMonoFamily
import com.aldxynnn.flow.ui.FlowThemeTokens
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private const val TAG = "TripMapCard"
private const val CONSOLE_TAG = "FlowMapWebView"
private const val MAP_ASSET_URL = "https://appassets.androidplatform.net/assets/flow_map.html"

/**
 * Launches Google Maps (or any installed maps/navigation app) directly to the trip's
 * real destination coordinates when available, falling back to the destination text address.
 */
fun launchExternalNavigation(context: Context, trip: Trip): Boolean {
    val destLat = trip.destinationLatitude
    val destLng = trip.destinationLongitude
    val geoUri = if (destLat != null && destLng != null && destLat.isFinite() && destLng.isFinite()) {
        val label = Uri.encode(trip.destination)
        Uri.parse("geo:$destLat,$destLng?q=$destLat,$destLng($label)")
    } else {
        Uri.parse("geo:0,0?q=${Uri.encode(trip.destination)}")
    }
    val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrElse {
        val webUrl = if (destLat != null && destLng != null) {
            "https://www.google.com/maps/dir/?api=1&destination=$destLat,$destLng"
        } else {
            "https://www.google.com/maps/search/?api=1&query=${Uri.encode(trip.destination)}"
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }
}

/**
 * Lightweight 2D WebView map mounted only on-demand in TripDetailScreen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Lightweight2DRouteMap(
    trip: Trip,
    locations: List<TripLocation>,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val orderedLocations = remember(locations) {
        locations.sortedBy { it.recordedAt }
    }

    val latest = orderedLocations.lastOrNull()
    val currentLatitude = latest?.latitude ?: trip.latitude
    val currentLongitude = latest?.longitude ?: trip.longitude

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

        val root = JSONObject()
            .put("points", pointsArray)
            .put("code", trip.code)
            .put("label", trip.vehiclePlate)

        if (currentLatitude != null && currentLongitude != null) {
            root.put(
                "center",
                JSONObject().put("latitude", currentLatitude).put("longitude", currentLongitude)
            )
        }
        if (trip.originLatitude != null && trip.originLongitude != null) {
            root.put(
                "origin",
                JSONObject().put("latitude", trip.originLatitude).put("longitude", trip.originLongitude)
            )
        }
        if (trip.destinationLatitude != null && trip.destinationLongitude != null) {
            root.put(
                "destination",
                JSONObject().put("latitude", trip.destinationLatitude).put("longitude", trip.destinationLongitude)
            )
        }
        return root.toString()
    }

    fun pushMapData(webView: WebView, isNightCab: Boolean) {
        if (!pageReady) return
        val safeJson = buildSafeMapJson()
        val quoted = JSONObject.quote(safeJson)
        webView.evaluateJavascript(
            "window.setFlowNightCab && window.setFlowNightCab($isNightCab); window.updateFlowMap && window.updateFlowMap(JSON.parse($quoted));",
            null
        )
    }

    LaunchedEffect(pageReady, orderedLocations, trip.id, trip.latitude, trip.longitude, colors.isNightCab) {
        if (pageReady) {
            mapWebView?.let { pushMapData(it, colors.isNightCab) }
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

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            WebView(viewContext).apply {
                val bgRgb = if (colors.isNightCab) {
                    AndroidColor.rgb(17, 15, 13)
                } else {
                    AndroidColor.rgb(247, 243, 238)
                }
                setBackgroundColor(bgRgb)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)

                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (consoleMessage != null) {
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
                    ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

                    override fun onPageFinished(view: WebView?, url: String?) {
                        pageReady = true
                        pushMapData(this@apply, colors.isNightCab)
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        Log.w(TAG, "WebView error url=${request?.url} code=${error?.errorCode}")
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        Log.w(TAG, "WebView HTTP ${errorResponse?.statusCode} url=${request?.url}")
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

/**
 * Lightweight route & navigation card for TripDetailScreen.
 * Does NOT allocate WebView memory unless the driver explicitly toggles the 2D GPS map preview.
 */
@Composable
fun TripMapCard(
    trip: Trip,
    locations: List<TripLocation>,
    totalDistanceMeters: Double? = null
) {
    val colors = FlowThemeTokens.colors
    val context = LocalContext.current
    val latest = remember(locations) { locations.maxByOrNull { it.recordedAt } }
    var showMapPreview by remember(trip.id) { mutableStateOf(false) }

    val distanceText = totalDistanceMeters
        ?.takeIf { it > 0.0 }
        ?.let { meters ->
            if (meters >= 1000.0) {
                String.format(Locale.US, "%.1f km", meters / 1000.0)
            } else {
                String.format(Locale.US, "%.0f m", meters)
            }
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ROUTE & NAVIGATION",
                        color = colors.coralInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = if (latest != null) {
                            val pointLabel = "${locations.size} GPS point${if (locations.size == 1) "" else "s"} recorded"
                            if (distanceText != null) "$pointLabel · $distanceText" else pointLabel
                        } else {
                            "GPS tracking ready"
                        },
                        color = colors.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { launchExternalNavigation(context, trip) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.coral),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.apricot,
                        contentColor = colors.coralInk
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Navigation,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Google Maps",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { showMapPreview = !showMapPreview },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.canvas,
                        contentColor = colors.ink
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Map,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (showMapPreview) "Hide 2D Map" else "Show 2D Map",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (showMapPreview) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Lightweight2DRouteMap(
                        trip = trip,
                        locations = locations,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (trip.destinationLatitude != null && trip.destinationLongitude != null) {
                Text(
                    text = String.format(
                        Locale.US,
                        "Destination pin: %.4f, %.4f",
                        trip.destinationLatitude,
                        trip.destinationLongitude
                    ),
                    color = colors.muted,
                    fontSize = 12.sp,
                    fontFamily = FlowMonoFamily
                )
            }
        }
    }
}
