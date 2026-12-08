package com.aldxynnn.flowbackend.geofence

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.concurrent.atomic.AtomicReference

/**
 * PostGIS spatial evaluator for geofence polygons (SRID 4326).
 * Automatically detects whether the PostGIS extension and `geofences.geom` column are
 * installed in the active PostgreSQL instance; returns `null` from spatial lookups when
 * PostGIS is absent so callers fall back seamlessly to deterministic ray-casting.
 */
interface GeofenceSpatialEvaluator {
    fun isPostGisEnabled(): Boolean
    fun syncGeometry(geofenceId: Long, closedRing: List<List<Double>>)
    fun findContainingActiveGeofenceIds(latitude: Double, longitude: Double): Set<Long>?
}

@Repository
class PostGisGeofenceSpatialDao(
    private val jdbcTemplate: JdbcTemplate,
    private val objectMapper: ObjectMapper
) : GeofenceSpatialEvaluator {

    private val log = LoggerFactory.getLogger(javaClass)
    private val postGisAvailableCache = AtomicReference<Boolean?>(null)

    override fun isPostGisEnabled(): Boolean {
        postGisAvailableCache.get()?.let { return it }
        val available = runCatching {
            val hasExt = jdbcTemplate.queryForObject(
                "select exists (select 1 from pg_extension where extname = 'postgis')",
                Boolean::class.java
            ) == true
            val hasCol = jdbcTemplate.queryForObject(
                """
                select exists (
                    select 1 from information_schema.columns
                    where table_name = 'geofences' and column_name = 'geom'
                )
                """.trimIndent(),
                Boolean::class.java
            ) == true
            hasExt && hasCol
        }.getOrDefault(false)

        postGisAvailableCache.compareAndSet(null, available)
        log.info(
            "Geofence spatial backend initialized: {}",
            if (available) "PostGIS ST_Contains (SRID 4326 + GIST)" else "Kotlin Ray-Casting Fallback (PostGIS extension unavailable)"
        )
        return available
    }

    override fun syncGeometry(geofenceId: Long, closedRing: List<List<Double>>) {
        if (!isPostGisEnabled()) return
        val geoJson = objectMapper.writeValueAsString(
            mapOf(
                "type" to "Polygon",
                "coordinates" to listOf(closedRing)
            )
        )
        runCatching {
            jdbcTemplate.update(
                "update geofences set geom = ST_SetSRID(ST_GeomFromGeoJSON(?), 4326) where id = ?",
                geoJson,
                geofenceId
            )
        }.onFailure { err ->
            log.warn("Failed to sync PostGIS geometry for geofence {}: {}", geofenceId, err.message)
        }
    }

    override fun findContainingActiveGeofenceIds(latitude: Double, longitude: Double): Set<Long>? {
        if (!isPostGisEnabled()) return null
        return runCatching {
            val ids = jdbcTemplate.queryForList(
                """
                select id from geofences
                where active = true
                  and geom is not null
                  and ST_Contains(geom, ST_SetSRID(ST_MakePoint(?, ?), 4326))
                """.trimIndent(),
                Long::class.java,
                longitude,
                latitude
            )
            ids.toSet()
        }.onFailure { err ->
            log.debug("PostGIS ST_Contains lookup fell back to ray-casting: {}", err.message)
        }.getOrNull()
    }
}
