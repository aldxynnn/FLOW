package com.aldxynnn.flow.core.location

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.aldxynnn.flow.MainActivity
import com.aldxynnn.flow.R
import com.aldxynnn.flow.core.data.TripRepository
import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest as GmsLocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@AndroidEntryPoint
class LocationService : Service() {

    @Inject
    lateinit var tripRepository: TripRepository

    @Inject
    lateinit var fusedLocationClient: FusedLocationProviderClient

    @Inject
    lateinit var offlineQueueStore: OfflineQueueStore

    @Inject
    lateinit var trackingStateHolder: LocationTrackingStateHolder

    @Inject
    lateinit var drivingSafetyMonitor: DrivingSafetyMonitor

    private var callback: LocationCallback? = null
    private var pendingObserverJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeTripId: Long? = null

    @Volatile
    private var activeTripCode: String? = null

    @Volatile
    private var lastPendingCount: Int = 0

    @Volatile
    private var lastUpdateTimeText: String? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking(null)
            stopSelf()
            return START_NOT_STICKY
        }

        val tripId = intent?.getLongExtra(EXTRA_TRIP_ID, -1L) ?: -1L
        val tripCode = intent?.getStringExtra(EXTRA_TRIP_CODE)?.takeIf { it.isNotBlank() }

        if (tripId <= 0L || !hasLocationPermission()) {
            val error = if (!hasLocationPermission()) {
                "Location permission is required for GPS tracking."
            } else {
                null
            }
            stopTracking(error)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(
            tripId = tripId,
            tripCode = tripCode ?: activeTripCode,
            pendingCount = lastPendingCount,
            lastUpdateTime = lastUpdateTimeText
        )

        val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundServiceType)
        } catch (error: SecurityException) {
            stopTracking(error.message ?: "Foreground location service denied by system.")
            stopSelf()
            return START_NOT_STICKY
        } catch (error: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                error is ForegroundServiceStartNotAllowedException
            ) {
                stopTracking("GPS tracking cannot be started while the app is in the background.")
                stopSelf()
                return START_NOT_STICKY
            }
            throw error
        }

        if (activeTripId != tripId) {
            stopLocationUpdates()
            activeTripId = tripId
            activeTripCode = tripCode
            trackingStateHolder.setTrackingStarted(tripId, tripCode)
            drivingSafetyMonitor.reset()
            drivingSafetyMonitor.start()
            observePendingCount(tripId)
            startLocationUpdates(tripId)
        } else if (tripCode != null && activeTripCode != tripCode) {
            activeTripCode = tripCode
            trackingStateHolder.setTrackingStarted(tripId, tripCode)
            refreshNotification()
        }

        return START_REDELIVER_INTENT
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopTracking("Foreground location service time limit reached.")
        stopSelf()
        super.onTimeout(startId, fgsType)
    }

    private fun observePendingCount(tripId: Long) {
        pendingObserverJob?.cancel()
        pendingObserverJob = scope.launch {
            offlineQueueStore.observePendingCountForTrip(tripId).collectLatest { count ->
                lastPendingCount = count
                refreshNotification()
            }
        }
    }

    private fun hasLocationPermission(): Boolean =
        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun startLocationUpdates(tripId: Long) {
        val hasFine = ActivityCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ActivityCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return

        val request = GmsLocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 15_000L)
            .setMinUpdateIntervalMillis(8_000L)
            .setWaitForAccurateLocation(false)
            .build()

        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val speedKmh = if (location.hasSpeed()) location.speed * 3.6 else null
                if (speedKmh != null) {
                    drivingSafetyMonitor.onGpsSpeedKmh(speedKmh)
                }
                dispatchLocation(tripId, location.latitude, location.longitude, speedKmh)
            }
        }
        callback = locationCallback
        fusedLocationClient.requestLocationUpdates(request, locationCallback, mainLooper)

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null && activeTripId == tripId && isFreshAndAccurate(location)) {
                val speedKmh = if (location.hasSpeed()) location.speed * 3.6 else null
                if (speedKmh != null) {
                    drivingSafetyMonitor.onGpsSpeedKmh(speedKmh)
                }
                dispatchLocation(tripId, location.latitude, location.longitude, speedKmh)
            }
        }
    }

    private fun isFreshAndAccurate(location: Location): Boolean {
        val ageMs = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L
        if (ageMs < 0L || ageMs > MAX_LAST_LOCATION_AGE_MS) {
            return false
        }
        if (location.hasAccuracy() && location.accuracy > MAX_LAST_LOCATION_ACCURACY_METERS) {
            return false
        }
        return true
    }

    private fun dispatchLocation(
        tripId: Long,
        latitude: Double,
        longitude: Double,
        speedKmh: Double? = null
    ) {
        scope.launch {
            val delta = drivingSafetyMonitor.drainPendingDelta()
            val result = tripRepository.updateLocation(
                id = tripId,
                latitude = latitude,
                longitude = longitude,
                speedKmh = speedKmh,
                harshBrakingCount = delta.harshBrakingCount,
                rapidAccelerationCount = delta.rapidAccelerationCount,
                overspeedCount = delta.overspeedCount
            )
            if (result.isFailure) {
                drivingSafetyMonitor.recreditPendingDelta(delta)
                return@launch
            }
            trackingStateHolder.recordFix(tripId)
            lastUpdateTimeText = TIME_FORMATTER.format(Instant.now())
            refreshNotification()
        }
    }

    private fun refreshNotification() {
        val tripId = activeTripId ?: return
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(
            NOTIFICATION_ID,
            buildNotification(
                tripId = tripId,
                tripCode = activeTripCode,
                pendingCount = lastPendingCount,
                lastUpdateTime = lastUpdateTimeText
            )
        )
    }

    private fun buildNotification(
        tripId: Long,
        tripCode: String?,
        pendingCount: Int,
        lastUpdateTime: String?
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TRIP_ID, tripId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            tripId.toInt(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val label = tripCode ?: "Trip #$tripId"
        val details = buildString {
            append("GPS active for ").append(label)
            if (!lastUpdateTime.isNullOrBlank()) {
                append(" · Last fix ").append(lastUpdateTime)
            }
            if (pendingCount > 0) {
                append(" · ").append(pendingCount).append(" queued offline")
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_flow_location)
            .setContentTitle("FLOW Live Tracking")
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun stopLocationUpdates() {
        callback?.let { fusedLocationClient.removeLocationUpdates(it) }
        callback = null
    }

    private fun stopTracking(error: String?) {
        pendingObserverJob?.cancel()
        pendingObserverJob = null
        stopLocationUpdates()
        drivingSafetyMonitor.stop()
        activeTripId = null
        activeTripCode = null
        trackingStateHolder.setStopped(error)
    }

    override fun onDestroy() {
        stopTracking(null)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FLOW GPS Tracking",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Foreground notification for active trip GPS tracking"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val EXTRA_TRIP_ID = "trip_id"
        const val EXTRA_TRIP_CODE = "trip_code"
        const val EXTRA_OPEN_TRIP_ID = "open_trip_id"
        const val ACTION_STOP = "com.aldxynnn.flow.action.STOP_TRACKING"

        private const val CHANNEL_ID = "flow_tracking"
        private const val NOTIFICATION_ID = 7001
        private const val MAX_LAST_LOCATION_AGE_MS = 60_000L
        private const val MAX_LAST_LOCATION_ACCURACY_METERS = 100f

        private val TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
    }
}
