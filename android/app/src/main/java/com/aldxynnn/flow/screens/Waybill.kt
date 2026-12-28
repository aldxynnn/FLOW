package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.R
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.ui.*

@Composable
internal fun FreightLabel(label: String, ink: Color = Muted) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.size(20.dp, 10.dp)) {
            repeat(3) { i ->
                val x = (i * 7 + 1).dp.toPx()
                drawLine(FlowSignal, Offset(x, size.height), Offset(x + 4.dp.toPx(), 0f), 4.dp.toPx())
            }
        }
        Text(label.uppercase(), color = ink, fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 1.sp)
    }
}

@Composable
internal fun RefreshControl(loading: Boolean, onRefresh: () -> Unit) {
    OutlinedIconButton(
        onClick = onRefresh, enabled = !loading, modifier = Modifier.size(46.dp),
        shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Border),
        colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = FlowSurface)
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = FlowAccent, strokeWidth = 2.dp)
        else Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = FlowInk)
    }
}

@Composable
internal fun WaybillDivider() {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(Border, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
    }
}

@Composable
internal fun Waybill(trip: Trip, role: String, onOpen: (() -> Unit)? = null) {
    val active = trip.status == "IN_PROGRESS"
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = FlowSurface, border = BorderStroke(1.dp, Border)
    ) {
        Column {
            Box(Modifier.fillMaxWidth().background(FlowNight)) {
                Image(painterResource(R.drawable.flow_road), contentDescription = null,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(.51f)
                        .height(106.dp).padding(end = 4.dp),
                    alignment = Alignment.CenterEnd, contentScale = ContentScale.Fit)
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    .28f to FlowNight, .51f to FlowNight.copy(alpha = .85f), .72f to Color.Transparent)))
                Column(Modifier.fillMaxWidth(.61f).padding(start = 18.dp, top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FreightLabel(when (trip.status) {
                        "IN_PROGRESS" -> "In progress"
                        "ASSIGNED" -> "Assigned"
                        "COMPLETED" -> "Delivered"
                        else -> trip.status.replace('_', ' ')
                    }, Color.White)
                    Text(trip.vehiclePlate, color = Color.White, fontSize = 22.sp, lineHeight = 26.sp,
                        letterSpacing = (-.4).sp, fontWeight = FontWeight.Bold)
                    if ((active || trip.status == "ASSIGNED") && trip.etaMinutes > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Schedule, null, Modifier.size(15.dp), tint = FlowOrange)
                            Text("ETA ${trip.etaMinutes} min", color = Color.White, fontSize = 12.sp,
                                lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                RouteStops(trip)
                WaybillDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Outlined.Inventory2, null, Modifier.size(16.dp), tint = Muted)
                    Text(trip.code, color = FlowInkSoft, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
                }
                if (role != "DRIVER") {
                    Text("Driver · ${trip.driverUsername}", color = FlowInkSoft, fontSize = 13.sp)
                }
                if (onOpen != null) {
                    Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FlowSignal, contentColor = FlowNight)
                    ) {
                        Text(if (active) "Open active trip" else "Review assignment", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

// Original parcel and roadside cone, drawn in a common 200 × 100 viewport.
@Composable
internal fun WaybillIllustration(parcel: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(114.dp)) {
        val unit = minOf(size.width / 200f, size.height / 100f)
        withTransform({
            translate((size.width - 200f * unit) / 2, 0f)
            scale(unit, unit, Offset.Zero)
        }) {
            fun face(color: Color, vararg xy: Int) {
                val path = Path().apply {
                    moveTo(xy[0].toFloat(), xy[1].toFloat())
                    for (i in 2 until xy.size step 2) lineTo(xy[i].toFloat(), xy[i + 1].toFloat())
                    close()
                }
                drawPath(path, color)
            }
            drawOval(FlowSurfaceSubtle, Offset(30f, 69f), Size(140f, 20f))
            drawOval(Border, Offset(64f, 71f), Size(82f, 15f))
            val dashes = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
            drawLine(Muted, Offset(18f, 53f), Offset(182f, 53f), 1f, pathEffect = dashes)
            drawCircle(FlowSignal, 4f, Offset(16f, 53f))
            drawCircle(FlowSurface, 2f, Offset(16f, 53f))
            drawRect(FlowNight, Offset(180f, 49f), Size(8f, 8f))
            if (parcel) {
                face(FlowSignal, 64,27, 100,40, 100,87, 64,72)
                face(FlowAccent, 100,40, 136,27, 136,72, 100,87)
                face(FlowOrange, 64,27, 100,14, 136,27, 100,40)
                face(FlowNight, 80,21, 88,18, 124,31, 116,34)
                face(FlowInkSoft, 116,34, 124,31, 124,45, 116,48)
                face(FlowSurface, 70,44, 89,51, 89,65, 70,58)
                for (x in listOf(73, 75, 78, 79, 81, 84, 86)) {
                    val y = 48f + (x - 73) * .37f
                    drawLine(FlowNight, Offset(x.toFloat(), y), Offset(x.toFloat(), y + 8), 1f)
                }
            } else {
                face(FlowNight, 62,70, 100,59, 138,70, 138,77, 100,88, 62,77)
                face(FlowInkSoft, 62,70, 100,59, 138,70, 100,81)
                face(FlowSignal, 94,15, 106,15, 124,70, 100,76, 76,70)
                face(FlowAccent, 106,15, 124,70, 107,74)
                face(FlowSurface, 90,28, 110,28, 113,38, 87,38)
                face(FlowSurface, 83,50, 100,52, 117,50, 120,60, 100,63, 80,60)
            }
        }
    }
}
