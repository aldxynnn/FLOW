package com.aldxynnn.flowbackend.ops

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(
    val lat: Double,
    val lng: Double
)

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    /** Compass bearing in degrees [0, 360) where 0 = North, 90 = East. */
    fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val theta = Math.toDegrees(atan2(y, x))
        return (theta + 360.0) % 360.0
    }

    /** Generates a closed GeoJSON-compatible polygon ring `[lng, lat]` approximating a circle. */
    fun circlePolygon(centerLat: Double, centerLng: Double, radiusMeters: Double, vertices: Int = 24): List<List<Double>> {
        val latOffsetDeg = radiusMeters / 111_320.0
        val lngOffsetDeg = radiusMeters / (111_320.0 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.01))
        val ring = mutableListOf<List<Double>>()
        for (i in 0..vertices) {
            val angle = 2.0 * Math.PI * (i % vertices) / vertices
            val lat = centerLat + latOffsetDeg * sin(angle)
            val lng = centerLng + lngOffsetDeg * cos(angle)
            ring += listOf(lng, lat)
        }
        return ring
    }

    /** Ray-casting point-in-polygon check where polygon vertices are `[lng, lat]`. */
    fun pointInPolygon(lat: Double, lng: Double, polygon: List<List<Double>>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i][0]
            val yi = polygon[i][1]
            val xj = polygon[j][0]
            val yj = polygon[j][1]
            val intersect = ((yi > lat) != (yj > lat)) &&
                (lng < (xj - xi) * (lat - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }
}
