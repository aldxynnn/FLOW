package com.aldxynnn.flow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import com.aldxynnn.flow.core.location.LocationService
import com.aldxynnn.flow.screens.FlowSplashScreen
import com.aldxynnn.flow.ui.FlowTheme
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
        openTripIdState = extractTripId(intent)

        setContent {
            FlowTheme {
                var showSplash by rememberSaveable {
                    mutableStateOf(true)
                }

                val vm: FlowViewModel = hiltViewModel()

                if (showSplash) {
                    FlowSplashScreen(
                        onFinished = {
                            showSplash = false
                        }
                    )
                } else {
                    FlowApp(
                        vm = vm,
                        initialTripId = openTripIdState,
                        onConsumedInitialTripId = { openTripIdState = null }
                    )
                }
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
