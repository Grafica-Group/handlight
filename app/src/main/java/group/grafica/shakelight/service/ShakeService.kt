package group.grafica.shakelight.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import group.grafica.shakelight.R
import group.grafica.shakelight.detect.PocketGuard
import group.grafica.shakelight.detect.SamplingMode
import group.grafica.shakelight.detect.SamplingPolicy
import group.grafica.shakelight.detect.ShakeDetector
import group.grafica.shakelight.settings.Settings
import group.grafica.shakelight.settings.SettingsStore
import group.grafica.shakelight.torch.TorchController
import group.grafica.shakelight.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Listens to the accelerometer while the screen is off and toggles the torch on a shake.
 *
 * It runs as a foreground service of type specialUse, with a notification that says it is on and
 * carries a Stop action. It is only ever started from the visible screen, never at boot or from the
 * background. A partial wake lock keeps the CPU awake for the sensor while it runs; that is the
 * battery cost of the feature, shown to the user by the ongoing notification, and sampling drops
 * to 25 Hz on Battery Saver or a low battery and stops at a critical one.
 */
class ShakeService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var torch: TorchController
    private lateinit var settingsStore: SettingsStore
    private var wakeLock: PowerManager.WakeLock? = null
    private var accelerometer: Sensor? = null
    private var proximity: Sensor? = null
    private val detector = ShakeDetector()
    private var settings = Settings()
    private var near = false
    private var mode: SamplingMode? = null
    private var receiverRegistered = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = applySamplingMode()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SensorManager::class.java)
        torch = TorchController(this).also { it.start() }
        settingsStore = SettingsStore.get(this)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        proximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        scope.launch {
            settingsStore.settings.collect {
                settings = it
                detector.sensitivity = it.sensitivity
                updateProximityListener()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        acquireWakeLock()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
            ContextCompat.registerReceiver(this, powerReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        applySamplingMode()
        mutableRunning.value = true
        // Not sticky: a restart by the system would be a background start, which Android refuses
        // for this service type. If the process dies, detection stays off until the user starts it.
        return START_NOT_STICKY
    }

    private fun applySamplingMode() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val powerSave = getSystemService(PowerManager::class.java).isPowerSaveMode

        val next = SamplingPolicy.choose(powerSave, percent, plugged)
        if (next == SamplingMode.STOP) {
            stopSelf()
            return
        }
        if (next != mode) {
            mode = next
            sensorManager.unregisterListener(this, accelerometer)
            accelerometer?.let { sensorManager.registerListener(this, it, next.periodMicros) }
        }
    }

    private fun updateProximityListener() {
        val sensor = proximity ?: return
        sensorManager.unregisterListener(this, sensor)
        near = false
        if (settings.pocketGuard) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                near = PocketGuard.isNear(event.values[0], event.sensor.maximumRange)
                if (near) detector.reset()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (settings.pocketGuard && near) return
                if (detector.onSample(event.timestamp, event.values[0], event.values[1], event.values[2])) {
                    torch.toggle()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    // Held for as long as the user keeps detection on; released in onDestroy. A timeout would
    // silently end detection while the notification still says it is on.
    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShakeLight:detector")
            .apply {
                setReferenceCounted(false)
                acquire()
            }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.channel_description) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, ShakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(open)
            .addAction(R.drawable.ic_stop, getString(R.string.notification_stop), stop)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        if (receiverRegistered) unregisterReceiver(powerReceiver)
        wakeLock?.let { if (it.isHeld) it.release() }
        torch.stop()
        scope.cancel()
        mutableRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "group.grafica.shakelight.action.STOP"
        private const val CHANNEL_ID = "detection"
        private const val NOTIFICATION_ID = 1

        private val mutableRunning = MutableStateFlow(false)
        val running: StateFlow<Boolean> = mutableRunning.asStateFlow()

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, ShakeService::class.java))

        fun stop(context: Context) {
            context.stopService(Intent(context, ShakeService::class.java))
        }
    }
}
