package group.grafica.shakelight.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import group.grafica.shakelight.R
import group.grafica.shakelight.detect.Calibrator
import group.grafica.shakelight.detect.SensorFit
import group.grafica.shakelight.detect.ShakeDetector
import group.grafica.shakelight.detect.TraceCsv
import group.grafica.shakelight.detect.TraceSample
import group.grafica.shakelight.onboarding.Onboarding
import group.grafica.shakelight.service.ShakeService
import group.grafica.shakelight.settings.SettingsStore
import group.grafica.shakelight.shakelog.ShakeLogStore
import group.grafica.shakelight.torch.TorchController
import group.grafica.shakelight.ui.theme.ShakeLightTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    enum class Screen { ONBOARDING, MAIN, CALIBRATE, ABOUT, LICENCE, LOG }

    private lateinit var torch: TorchController
    private lateinit var settingsStore: SettingsStore
    private lateinit var sensorManager: SensorManager
    private val notificationsDenied = mutableStateOf(false)
    private val screenState = mutableStateOf(Screen.MAIN)
    private val batteryExempt = mutableStateOf(true)
    private val export = mutableStateOf(ExportState.IDLE)
    private lateinit var logStore: ShakeLogStore

    // The one-button walk's memory for this launch: each thing is asked once (onboarding/Onboarding.kt).
    private var onboarding = false
    private var notificationsAsked = false
    private var batteryAsked = false
    private val calibration = mutableStateOf(CalibrationState())
    private val calibrationAttempt = mutableIntStateOf(0)
    private val trace = mutableStateOf<TraceState>(TraceState.Idle)
    private var recorded: List<TraceSample> = emptyList()
    private val handler = Handler(Looper.getMainLooper())

    // On Android 13+ the notification needs the user's permission. If it is refused, detection
    // still starts: Android allows it, the in-app Stop button still works, and the screen says
    // where the notification went.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsDenied.value = !granted
        if (onboarding) walkOnboarding() else ShakeService.start(this)
    }

    // The system's «let the app always run in the background?» dialog; its answer is read back from PowerManager.
    private val askBattery = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        batteryExempt.value = isBatteryExempt()
        Log.i(ShakeService.TAG, "onboarding: battery optimisation exempt ${batteryExempt.value}")
        if (onboarding) walkOnboarding()
    }

    // The shake log goes only where the user chooses, through the system's file picker.
    private val exportLog = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        export.value = if (uri != null && writeText(uri, logStore.csv())) ExportState.SAVED else ExportState.NOT_SAVED
    }

    // The trace goes only where the user chooses, through the system's own file picker: no storage permission.
    private val saveTrace = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        trace.value = if (uri != null && writeTrace(uri)) TraceState.Saved else TraceState.NotSaved
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        torch = TorchController(this)
        settingsStore = SettingsStore.get(this)
        logStore = ShakeLogStore.get(this)
        sensorManager = getSystemService(SensorManager::class.java)
        val hasProximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
        val bounds = SensorFit.bounds(sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.maximumRange?.toDouble() ?: 0.0)
        screenState.value = savedInstanceState?.getString(KEY_SCREEN)?.let { Screen.valueOf(it) }
            ?: if (settingsStore.settings.value.onboarded) Screen.MAIN else Screen.ONBOARDING
        batteryExempt.value = isBatteryExempt()
        val about = AboutState(
            versionName = versionName(),
            versionCode = versionCode(),
            licences = readLicences(),
            testerTools = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
        )
        val licenceText = resources.openRawResource(R.raw.apache_license_2_0).bufferedReader().use { it.readText() }

        setContent {
            ShakeLightTheme {
                var screen by screenState
                val detecting by ShakeService.running.collectAsStateWithLifecycle()
                val torchOn by torch.isOn.collectAsStateWithLifecycle()
                val settings by settingsStore.settings.collectAsStateWithLifecycle()
                val denied by notificationsDenied
                val calibrationState by calibration
                val attempt by calibrationAttempt
                val traceState by trace
                val exempt by batteryExempt
                val logEntries by logStore.entries.collectAsStateWithLifecycle()
                val exportState by export

                BackHandler(enabled = screen != Screen.MAIN && screen != Screen.ONBOARDING) {
                    screen = if (screen == Screen.LICENCE) Screen.ABOUT else Screen.MAIN
                    if (!settings.calibrationOffered) settingsStore.skipCalibration()
                }
                DisposableEffect(screen == Screen.CALIBRATE, attempt) {
                    val stop = if (screen == Screen.CALIBRATE) listenForCalibration() else ({})
                    onDispose { stop() }
                }

                Scaffold { insets ->
                    val modifier = Modifier.padding(insets)
                    when (screen) {
                        Screen.ONBOARDING -> OnboardingScreen(onStart = ::walkOnboarding, modifier = modifier)
                        Screen.LOG -> ShakeLogScreen(
                            entries = logEntries,
                            export = exportState,
                            onExport = {
                                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
                                exportLog.launch("handlight-shake-log-$stamp.csv")
                            },
                            onBack = {
                                export.value = ExportState.IDLE
                                screen = Screen.MAIN
                            },
                            modifier = modifier,
                        )
                        Screen.MAIN -> ShakeLightScreen(
                            state = ScreenState(
                                detecting = detecting,
                                torchOn = torchOn,
                                hasFlash = torch.hasFlash,
                                hasProximity = hasProximity,
                                thresholdG = SensorFit.clamp(settings.thresholdG, bounds),
                                calibrated = settings.calibrated,
                                pocketGuard = settings.pocketGuard,
                                notificationsDenied = denied,
                                batteryExempt = exempt,
                            ),
                            onToggleDetection = { if (detecting) ShakeService.stop(this) else startDetection() },
                            onToggleTorch = { torch.toggle() },
                            onCalibrate = {
                                calibrationAttempt.intValue++
                                screen = Screen.CALIBRATE
                            },
                            onAbout = { screen = Screen.ABOUT },
                            onPocketGuard = settingsStore::setPocketGuard,
                            modifier = modifier,
                            onBattery = ::requestBatteryExemption,
                            onLog = { screen = Screen.LOG },
                        )
                        Screen.CALIBRATE -> CalibrationScreen(
                            state = calibrationState.copy(alreadyCalibrated = settings.calibrated),
                            onDone = { screen = Screen.MAIN },
                            onAgain = { calibrationAttempt.intValue++ },
                            onSkip = {
                                settingsStore.skipCalibration()
                                screen = Screen.MAIN
                            },
                            modifier = modifier,
                        )
                        Screen.ABOUT -> AboutScreen(
                            state = about.copy(trace = traceState),
                            onBack = { screen = Screen.MAIN },
                            onReadLicence = { screen = Screen.LICENCE },
                            onBatterySettings = ::openBatterySettings,
                            onRecord = ::recordTrace,
                            onSave = {
                                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
                                saveTrace.launch("handlight-trace-$stamp.csv")
                            },
                            modifier = modifier,
                        )
                        Screen.LICENCE -> LicenceScreen(licenceText, onBack = { screen = Screen.ABOUT }, modifier = modifier)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        torch.start()
    }

    override fun onResume() {
        super.onResume()
        batteryExempt.value = isBatteryExempt()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SCREEN, screenState.value.name)
    }

    private fun notificationsGranted(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun isBatteryExempt(): Boolean = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    /** One step of the first launch's walk per call; the dialogs' answers call it again (Commission 2440). */
    private fun walkOnboarding() {
        onboarding = true
        val state = Onboarding.State(Build.VERSION.SDK_INT, notificationsGranted(), notificationsAsked, isBatteryExempt(), batteryAsked)
        val step = Onboarding.next(state)
        Log.i(ShakeService.TAG, "onboarding: $state -> $step")
        when (step) {
            Onboarding.Step.NOTIFICATIONS -> {
                notificationsAsked = true
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            Onboarding.Step.BATTERY -> {
                batteryAsked = true
                requestBatteryExemption()
            }
            Onboarding.Step.START -> {
                onboarding = false
                settingsStore.setOnboarded()
                notificationsDenied.value = !notificationsGranted()
                ShakeService.start(this)
                screenState.value = Screen.MAIN
            }
        }
    }

    // The direct request, not the settings list: Handlight is a foreground service the user keeps on, which is
    // the use Android's documentation names for it. The app is not on Play, whose policy limits the permission.
    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        try {
            askBattery.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Log.i(ShakeService.TAG, "onboarding: this phone has no battery-optimisation dialog; opening the settings list")
            openBatterySettings()
            if (onboarding) walkOnboarding()
        }
    }

    override fun onStop() {
        torch.stop()
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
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

    /** Feeds the accelerometer to a fresh Calibrator at 50 Hz; returns the function that stops it. */
    private fun listenForCalibration(): () -> Unit {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null) {
            calibration.value = CalibrationState(phase = CalibrationState.Phase.NO_SENSOR)
            return {}
        }
        val bounds = SensorFit.bounds(sensor.maximumRange.toDouble())
        val calibrator = Calibrator(bounds.floorG, bounds.ceilingG)
        calibration.value = CalibrationState(floorG = bounds.floorG)
        settingsStore.calibrating.value = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val th = calibrator.onSample(
                    event.timestamp,
                    event.values[0].toDouble(),
                    event.values[1].toDouble(),
                    event.values[2].toDouble(),
                )
                val peaks = calibrator.resultPeaksG
                calibration.value = when {
                    th != null && peaks != null -> {
                        settingsStore.saveCalibration(th, peaks)
                        Log.i(ShakeService.TAG, "calibration: peaks ${g2(peaks.first)} and ${g2(peaks.second)} g, threshold ${g2(th)} g")
                        CalibrationState(CalibrationState.Phase.DONE, calibrator.highestG, th, peaks, floorG = bounds.floorG)
                    }
                    calibration.value.phase == CalibrationState.Phase.DONE -> calibration.value
                    else -> CalibrationState(
                        phase = when (calibrator.lastRefusal) {
                            Calibrator.Refusal.ONE_STRIKE -> CalibrationState.Phase.ONE_STRIKE
                            Calibrator.Refusal.NO_THRESHOLD -> CalibrationState.Phase.NO_THRESHOLD
                            null -> CalibrationState.Phase.WAITING
                        },
                        highestG = calibrator.highestG,
                        floorG = bounds.floorG,
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, sensor, SAMPLING_PERIOD_US)
        Log.i(ShakeService.TAG, "calibration: listening")
        return {
            sensorManager.unregisterListener(listener)
            settingsStore.calibrating.value = false
            Log.i(ShakeService.TAG, "calibration: stopped")
        }
    }

    /** Records TRACE_SECONDS of the accelerometer, keeps it in the app's private files, and offers to save it. */
    private fun recordTrace() {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val samples = ArrayList<TraceSample>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                samples.add(
                    TraceSample(
                        event.timestamp,
                        event.values[0].toDouble(),
                        event.values[1].toDouble(),
                        event.values[2].toDouble(),
                    ),
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, sensor, SAMPLING_PERIOD_US)
        Log.i(ShakeService.TAG, "trace: recording ${TRACE_SECONDS} s")
        for (left in TRACE_SECONDS downTo 1) {
            handler.postDelayed({ trace.value = TraceState.Recording(left) }, (TRACE_SECONDS - left) * 1000L)
        }
        handler.postDelayed({
            sensorManager.unregisterListener(listener)
            recorded = samples.toList()
            val spanNanos = if (recorded.size > 1) recorded.last().tNanos - recorded.first().tNanos else 0L
            val perSecond = if (spanNanos > 0) ((recorded.size - 1) * 1_000_000_000L / spanNanos).toInt() else 0
            val peak = recorded.maxOfOrNull { ShakeDetector.magnitude(it.x, it.y, it.z) } ?: 0.0
            File(filesDir, "traces").mkdirs()
            File(filesDir, "traces/last.csv").writeText(traceText())
            Log.i(ShakeService.TAG, "trace: recorded ${recorded.size} samples, $perSecond per second, peak ${g2(peak)} g")
            trace.value = TraceState.Recorded(recorded.size, perSecond, peak)
        }, TRACE_SECONDS * 1000L)
    }

    private fun traceText(): String {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val settings = settingsStore.settings.value
        return TraceCsv.format(
            recorded,
            listOf(
                "Handlight ${versionName()} test trace, ${recorded.size} samples",
                "phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
                "accelerometer: ${sensor?.name} by ${sensor?.vendor}, requested period $SAMPLING_PERIOD_US us",
                "threshold: ${g2(settings.thresholdG)} g, ${if (settings.calibrated) "calibrated" else "default"}",
            ),
        )
    }

    private fun writeTrace(uri: Uri): Boolean = writeText(uri, traceText())

    private fun writeText(uri: Uri, text: String): Boolean = try {
        contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
    } catch (e: Exception) {
        Log.w(ShakeService.TAG, "export: not saved", e)
        false
    }

    private fun openBatterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun readLicences(): List<Licence> =
        resources.openRawResource(R.raw.open_source_licences).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }
                .map { it.split('\t') }
                .filter { it.size >= 3 }
                .map { Licence(it[1].trim(), it[2].trim()) }
                .distinct()
                .toList()
        }

    @Suppress("DEPRECATION")
    private fun packageInfo() = packageManager.getPackageInfo(packageName, 0)

    private fun versionName(): String = packageInfo().versionName ?: "?"

    private fun versionCode(): Int = PackageInfoCompat.getLongVersionCode(packageInfo()).toInt()

    private fun g2(v: Double) = String.format(Locale.ROOT, "%.2f", v)

    companion object {
        const val SAMPLING_PERIOD_US = 20_000
        const val TRACE_SECONDS = 10
        private const val KEY_SCREEN = "screen"
    }
}
