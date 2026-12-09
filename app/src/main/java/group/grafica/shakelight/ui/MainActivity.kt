package group.grafica.shakelight.ui

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import group.grafica.shakelight.service.ShakeService
import group.grafica.shakelight.settings.SettingsStore
import group.grafica.shakelight.torch.TorchController
import group.grafica.shakelight.ui.theme.ShakeLightTheme

class MainActivity : ComponentActivity() {

    private lateinit var torch: TorchController
    private val notificationsDenied = mutableStateOf(false)

    // On Android 13+ the notification needs the user's permission. If it is refused, detection
    // still starts: Android allows it, the in-app Stop button still works, and the screen says
    // where the notification went.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsDenied.value = !granted
        ShakeService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        torch = TorchController(this)
        val settingsStore = SettingsStore.get(this)
        val hasProximity = getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_PROXIMITY) != null

        setContent {
            ShakeLightTheme {
                val detecting by ShakeService.running.collectAsStateWithLifecycle()
                val torchOn by torch.isOn.collectAsStateWithLifecycle()
                val settings by settingsStore.settings.collectAsStateWithLifecycle()
                val denied by notificationsDenied

                Scaffold { insets ->
                    ShakeLightScreen(
                        state = ScreenState(
                            detecting = detecting,
                            torchOn = torchOn,
                            hasFlash = torch.hasFlash,
                            hasProximity = hasProximity,
                            sensitivity = settings.sensitivity,
                            pocketGuard = settings.pocketGuard,
                            notificationsDenied = denied,
                        ),
                        onToggleDetection = { if (detecting) ShakeService.stop(this) else startDetection() },
                        onToggleTorch = { torch.toggle() },
                        onSensitivity = settingsStore::setSensitivity,
                        onPocketGuard = settingsStore::setPocketGuard,
                        modifier = Modifier.padding(insets),
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        torch.start()
    }

    override fun onStop() {
        torch.stop()
        super.onStop()
    }

    private fun startDetection() {
        val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsAsk) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            notificationsDenied.value = false
            ShakeService.start(this)
        }
    }
}
