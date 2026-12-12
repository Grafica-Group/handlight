package group.grafica.shakelight.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.ForegroundServiceStartNotAllowedException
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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import group.grafica.shakelight.R
import group.grafica.shakelight.detect.PocketGuard
import group.grafica.shakelight.detect.RateMeter
import group.grafica.shakelight.detect.SensorFit
import group.grafica.shakelight.detect.SamplingMode
import group.grafica.shakelight.detect.SamplingPolicy
import group.grafica.shakelight.detect.ShakeDetector
import group.grafica.shakelight.settings.Settings
import group.grafica.shakelight.settings.SettingsStore
import group.grafica.shakelight.shakelog.ShakeLogEntry
import group.grafica.shakelight.shakelog.ShakeLogStore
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Listens to the accelerometer, with the screen on or off, and toggles the torch on the double strike.
 *
 * It runs as a foreground service of type specialUse, with a notification that says it is on, names the last
 * detection, and carries Stop and «Not a shake». The user starts it from the visible screen, never at boot; if its
 * process dies, Android restarts it (START_STICKY) and it resumes only while the user still wants detection on
 * (Commission 2440). Android's documentation lists the battery-optimisation exemption among the exemptions from
 * background start restrictions; on the API 35 emulator the restart happened with and without it (CI run
 * 49031280043), so where a phone refuses it, the refusal is caught and detection stays off. A partial wake lock keeps the CPU awake for the sensor while it runs; that is the
 * battery cost of the feature, shown to the user by the ongoing notification, and sampling drops
 * to 25 Hz on Battery Saver or a low battery and stops at a critical one.
 *
 * Closing the app (Back, Home, or swiping it away from the recent apps) does not stop it: a started
 * service outlives its activity, and the manifest leaves stopWithTask false. Only the in-app button, the
 * notification's Stop, a critical battery, or the system ends it. CI proves the swipe case against a build
 * patched to stopWithTask="true" (Commission 2403). Some makers' battery managers (Honor's App launch, for
 * one) kill it anyway; that cannot be reproduced on the emulator.
 */
class ShakeService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var torch: TorchController
    private lateinit var settingsStore: SettingsStore
    private lateinit var logStore: ShakeLogStore
    private val handler = Handler(Looper.getMainLooper())
    private val strikePeaks = ArrayDeque<Double>()
    private var refusalsLogged = 0
    private var pending: ShakeLogEntry? = null
    private var lastEntry: ShakeLogEntry? = null
    private var foreground = false
    private val pendingTimeout = Runnable { pending?.let { resolve(it, toggled = false, reason = "no torch callback within 1 s") } }
    private var wakeLock: PowerManager.WakeLock? = null
    private var accelerometer: Sensor? = null
    private var proximity: Sensor? = null
    private var detector = ShakeDetector()
    private var strikesLogged = 0
    private var refusalLogged: String? = null
    private var blockedLogged = false
    private val guard = PocketGuard()
    private var settings = Settings()
    private var discarding = false
    private var peakSecondStart = 0L
    private var peakG = 0f
    private var mode: SamplingMode? = null
    private var bounds = SensorFit.Bounds(ShakeDetector.FLOOR_G, ShakeDetector.CEILING_G)
    private val rateMeter = RateMeter()
    private var askedMicros = 0
    private var loggedHz = 0.0
    private var receiverRegistered = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON -> Log.i(TAG, "screen: ${intent.action}")
                else -> applySamplingMode()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SensorManager::class.java)
        torch = TorchController(this).also { it.start() }
        settingsStore = SettingsStore.get(this)
        logStore = ShakeLogStore.get(this)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        proximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        bounds = SensorFit.bounds(accelerometer?.maximumRange?.toDouble() ?: 0.0)
        Log.i(TAG, "create: accelerometer ${describe(accelerometer)}; proximity ${describe(proximity)}; flash ${torch.hasFlash}")
        Log.i(TAG, "fit: threshold between ${fmt(bounds.floorG)} and ${fmt(bounds.ceilingG)} g on this accelerometer")
        scope.launch {
            settingsStore.settings.collect {
                settings = it
                val th = SensorFit.clamp(it.thresholdG, bounds)
                if (th != detector.thresholdG) newDetector(th)
                Log.i(
                    TAG,
                    "settings: threshold ${fmt(th)} g (${if (it.calibrated) "calibrated" else "default"}" +
                        "${if (th != it.thresholdG) ", stored ${fmt(it.thresholdG)} g held to this sensor" else ""}), " +
                        "quiet level ${fmt(ShakeDetector.quietLevel(th))} g, pocket guard ${it.pocketGuard}",
                )
                updateProximityListener()
            }
        }
        scope.launch {
            torch.isOn.collect { on ->
                Log.i(TAG, "torch state: ${if (on) "on" else "off"}")
                pending?.let { if (it.torchOn == on) resolve(it, toggled = true, reason = "") }
            }
        }
    }

    private fun newDetector(thresholdG: Double) {
        detector = ShakeDetector(thresholdG)
        strikesLogged = 0
        refusalsLogged = 0
        strikePeaks.clear()
        refusalLogged = null
        blockedLogged = false
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.i(TAG, "task removed: the app was swiped away; detection continues")
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                settingsStore.setDetectionWanted(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_NOT_A_SHAKE -> {
                notAShake()
                if (!foreground) stopSelf()
                return if (foreground) START_STICKY else START_NOT_STICKY
            }
        }
        // A null intent is Android restarting the service after its process died (START_STICKY, Commission 2440).
        val restarted = intent == null
        if (restarted && !settingsStore.settings.value.detectionWanted) {
            Log.i(TAG, "start: restarted by the system, but detection was turned off; stopping")
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        try {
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
        } catch (e: IllegalStateException) {
            // Android 12+ refuses a foreground start from the background unless the app is exempt from battery
            // optimisation; a restart after the process died is such a start.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                Log.i(TAG, "start: refused by Android (${e.message}); detection stays off until the app starts it")
                stopSelf()
                return START_NOT_STICKY
            }
            throw e
        }
        foreground = true
        acquireWakeLock()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            ContextCompat.registerReceiver(this, powerReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        val exempt = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        Log.i(TAG, "start: foreground service on${if (restarted) ", restarted by the system" else ""}; battery optimisation exempt $exempt")
        applySamplingMode()
        mutableRunning.value = true
        // Sticky: if the process dies, Android restarts the service. Where Android 12+ refuses the restart's
        // startForeground (a background start), the refusal is caught above.
        return START_STICKY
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
            Log.i(TAG, "sampling: battery $percent %, not charging: stopping")
            settingsStore.setDetectionWanted(false)
            stopSelf()
            return
        }
        if (next != mode) {
            mode = next
            Log.i(TAG, "sampling: $next, ${next.periodMicros} us (battery $percent %, saver $powerSave, plugged $plugged)")
            registerAccelerometer(next.periodMicros)
        }
    }

    private fun registerAccelerometer(periodMicros: Int) {
        askedMicros = periodMicros
        rateMeter.reset()
        loggedHz = 0.0
        sensorManager.unregisterListener(this, accelerometer)
        accelerometer?.let { sensorManager.registerListener(this, it, periodMicros) }
    }

    // What the phone delivers, from the sensor's timestamps; under 0.8 of the mode's rate, ask for twice as fast.
    private fun checkRate(nanos: Long) {
        val hz = rateMeter.feed(nanos) ?: return
        val m = mode ?: return
        val faster = SensorFit.fasterPeriodMicros(m.periodMicros, askedMicros, hz, accelerometer?.minDelay ?: 0)
        if (faster != null || loggedHz == 0.0 || kotlin.math.abs(hz - loggedHz) > 0.2 * loggedHz) {
            Log.i(TAG, "rate: delivered ${fmt(hz)} Hz, asked $askedMicros us${if (faster != null) "; asking $faster us" else ""}")
            loggedHz = hz
        }
        if (faster != null) registerAccelerometer(faster)
    }

    private fun updateProximityListener() {
        val sensor = proximity ?: return
        sensorManager.unregisterListener(this, sensor)
        guard.restart()
        discarding = false
        if (settings.pocketGuard) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            Log.i(TAG, "pocket guard: proximity registered, its first reading decides trust")
        } else {
            Log.i(TAG, "pocket guard: off in settings, proximity not read")
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val decided = guard.onReading(event.values[0], event.sensor.maximumRange)
                Log.i(
                    TAG,
                    "proximity: ${fmt(event.values[0])} cm of max ${fmt(event.sensor.maximumRange)}, near ${guard.near}, " +
                        "trust ${guard.trust}${if (decided) " (decided by this first reading)" else ""}, blocking ${guard.blocking}",
                )
                if (guard.blocking) newDetector(detector.thresholdG)
            }
            Sensor.TYPE_ACCELEROMETER -> onAcceleration(event)
        }
    }

    private fun onAcceleration(event: SensorEvent) {
        checkRate(event.timestamp)
        if (settingsStore.calibrating.value) return
        if (settings.pocketGuard && guard.blocking) {
            if (!discarding) Log.i(TAG, "accelerometer: discarded, the pocket guard reads near")
            discarding = true
            return
        }
        if (discarding) Log.i(TAG, "accelerometer: read again, the pocket guard reads far")
        discarding = false

        val fired = detector.onSample(
            event.timestamp,
            event.values[0].toDouble(),
            event.values[1].toDouble(),
            event.values[2].toDouble(),
        )
        val g = detector.lastMagnitudeG
        logPeak(event.timestamp, g.toFloat())
        if (detector.strikeCount > strikesLogged) {
            strikesLogged = detector.strikeCount
            detector.lastStrike?.let {
                strikePeaks.addLast(it.peakG)
                if (strikePeaks.size > 2) strikePeaks.removeFirst()
                Log.i(
                    TAG,
                    "strike: ${fmt(it.peakG)} g, ${it.widthNanos / 1_000_000} ms wide, threshold ${fmt(detector.thresholdG)} g",
                )
            }
        }
        if (detector.blocked != blockedLogged) {
            blockedLogged = detector.blocked
            if (blockedLogged) Log.i(TAG, "free fall: strikes ignored for 1.5 s")
        }
        val refusal = detector.lastRefusal
        if (refusal != null && refusal != refusalLogged) Log.i(TAG, "pair refused: $refusal")
        refusalLogged = refusal
        if (detector.refusalCount > refusalsLogged) {
            refusalsLogged = detector.refusalCount
            logStore.add(
                ShakeLogEntry(System.currentTimeMillis(), ShakeLogEntry.REFUSED, pairPeak(), detector.thresholdG, false, null, refusal ?: ""),
            )
        }
        if (fired) {
            val target = !torch.isOn.value
            val ok = torch.set(target)
            Log.i(TAG, "shake: two strikes; torch ${if (target) "on" else "off"} requested, accepted $ok")
            val entry = ShakeLogEntry(System.currentTimeMillis(), ShakeLogEntry.FIRE, pairPeak(), detector.thresholdG, false, target, "")
            pending?.let { resolve(it, toggled = false, reason = "superseded by the next fire") }
            when {
                !torch.hasFlash -> resolve(entry, toggled = false, reason = "no flash")
                !ok -> resolve(entry, toggled = false, reason = "the camera service refused the torch")
                else -> {
                    pending = entry
                    handler.postDelayed(pendingTimeout, 1_000L)
                }
            }
        }
    }

    private fun pairPeak(): Double = strikePeaks.maxOrNull() ?: detector.lastMagnitudeG

    // Writes a fire to the shake log once the torch callback confirmed it, or did not within a second.
    private fun resolve(entry: ShakeLogEntry, toggled: Boolean, reason: String) {
        if (pending === entry) {
            pending = null
            handler.removeCallbacks(pendingTimeout)
        }
        val done = entry.copy(toggled = toggled, reason = reason)
        logStore.add(done)
        lastEntry = done
        Log.i(TAG, "log: fire, peak ${fmt(done.peakG)} g, toggled $toggled${if (reason.isNotEmpty()) " ($reason)" else ""}")
        updateNotification()
    }

    // Re-posts the ongoing notification with the last detection; only while in the foreground and allowed to post.
    private fun updateNotification() {
        if (!foreground) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    // «Not a shake» from the notification: marks the last fire, and puts the torch back if that fire set it.
    private fun notAShake() {
        val e = logStore.markNotAShake()
        if (e == null) {
            Log.i(TAG, "not a shake: no fire to mark")
            return
        }
        var back = false
        if (e.toggled && e.torchOn != null && torch.isOn.value == e.torchOn) back = torch.set(!e.torchOn)
        Log.i(TAG, "not a shake: the fire of ${e.timeMillis} marked; torch put back $back")
        lastEntry = null
        updateNotification()
    }

    // The highest magnitude of each second that reached PEAK_LOG_G, so a real shake's size can be read
    // from the log without logging every sample.
    private fun logPeak(nanos: Long, g: Float) {
        if (nanos - peakSecondStart >= 1_000_000_000L) {
            if (peakG >= PEAK_LOG_G) Log.i(TAG, "peak of the last second: ${fmt(peakG)} g")
            peakSecondStart = nanos
            peakG = 0f
        }
        if (g > peakG) peakG = g
    }

    private fun describe(sensor: Sensor?): String = sensor?.let {
        "${it.name} by ${it.vendor}, max ${fmt(it.maximumRange)}, resolution ${fmt(it.resolution)}"
    } ?: "absent"

    private fun fmt(value: Float) = String.format(Locale.ROOT, "%.2f", value)

    private fun fmt(value: Double) = String.format(Locale.ROOT, "%.2f", value)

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
        val last = lastEntry
        val text = if (last == null) {
            getString(R.string.notification_text)
        } else {
            getString(
                R.string.notification_last,
                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(last.timeMillis)),
                fmt(last.peakG),
                getString(
                    when {
                        !last.toggled -> R.string.notification_last_not_toggled
                        last.torchOn == true -> R.string.notification_last_on
                        else -> R.string.notification_last_off
                    },
                ),
            )
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(open)
            .addAction(R.drawable.ic_stop, getString(R.string.notification_stop), stop)
        if (last != null) {
            val notShake = PendingIntent.getService(
                this,
                2,
                Intent(this, ShakeService::class.java).setAction(ACTION_NOT_A_SHAKE),
                PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(R.drawable.ic_stop, getString(R.string.notification_not_a_shake), notShake)
        }
        return builder
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onDestroy() {
        Log.i(TAG, "destroy: detection stops")
        foreground = false
        handler.removeCallbacksAndMessages(null)
        pending?.let { resolve(it, toggled = false, reason = "detection stopped before the torch answered") }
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
        const val ACTION_NOT_A_SHAKE = "group.grafica.shakelight.action.NOT_A_SHAKE"
        private const val CHANNEL_ID = "detection"
        private const val NOTIFICATION_ID = 1
        const val TAG = "Handlight"
        private const val PEAK_LOG_G = 1.5f

        private val mutableRunning = MutableStateFlow(false)
        val running: StateFlow<Boolean> = mutableRunning.asStateFlow()

        fun start(context: Context) {
            SettingsStore.get(context).setDetectionWanted(true)
            ContextCompat.startForegroundService(context, Intent(context, ShakeService::class.java))
        }

        fun stop(context: Context) {
            SettingsStore.get(context).setDetectionWanted(false)
            context.stopService(Intent(context, ShakeService::class.java))
        }
    }
}
