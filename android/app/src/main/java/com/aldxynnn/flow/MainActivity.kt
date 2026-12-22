package com.aldxynnn.flow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.aldxynnn.flow.core.location.LocationService
import com.aldxynnn.flow.ui.FlowTheme
import com.aldxynnn.flow.ui.NightCabMode
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var openTripIdState by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splashViewProvider ->
            splashViewProvider.remove()
        }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openTripIdState = extractTripId(intent)

        setContent {
            var nightCabMode by rememberSaveable { mutableStateOf(NightCabMode.AUTO) }
            FlowTheme(nightCabMode = nightCabMode) {
                val vm: FlowViewModel = hiltViewModel()
                FlowApp(
                    vm = vm,
                    nightCabMode = nightCabMode,
                    onCycleNightCabMode = {
                        nightCabMode = when (nightCabMode) {
                            NightCabMode.AUTO -> NightCabMode.NIGHT
                            NightCabMode.NIGHT -> NightCabMode.DAY
                            NightCabMode.DAY -> NightCabMode.AUTO
                        }
                    },
                    initialTripId = openTripIdState,
                    onConsumedInitialTripId = { openTripIdState = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractTripId(intent)?.let { openTripIdState = it }
    }

    private fun extractTripId(intent: Intent?): Long? {
        val id = intent?.getLongExtra(LocationService.EXTRA_OPEN_TRIP_ID, -1L) ?: -1L
        return id.takeIf { it > 0L }
    }
}
