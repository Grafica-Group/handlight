package group.grafica.shakelight.onboarding

/**
 * The one button on first launch (Commission 2440): each tap of «Start Handlight» walks this list, asking for
 * one thing at a time, and ends by starting detection. Pure Kotlin, tested on the JVM.
 *
 * - Notifications, on Android 13 (API 33) and later only, where the foreground service's notification needs
 *   the user's permission. Asked once: a refusal does not stop the walk, because Android still runs the service
 *   without its notification and the in-app switch still stops it.
 * - The battery-optimisation exemption, against Doze and battery managers. «The user turns off battery
 *   optimizations for your app» is one of the exemptions from background start restrictions on Android 12+
 *   (developer.android.com, «Restrictions on starting a foreground service from the background», read 12 December
 *   2026). On the API 35 emulator a killed service came back with and without it (CI run 49031280043), so its
 *   effect on a phone is unmeasured. Asked once too.
 * - Then start.
 */
object Onboarding {
    const val NOTIFICATIONS_FROM_API = 33

    enum class Step { NOTIFICATIONS, BATTERY, START }

    data class State(
        val sdk: Int,
        val notificationsGranted: Boolean,
        val notificationsAsked: Boolean,
        val batteryExempt: Boolean,
        val batteryAsked: Boolean,
    )

    fun next(s: State): Step = when {
        s.sdk >= NOTIFICATIONS_FROM_API && !s.notificationsGranted && !s.notificationsAsked -> Step.NOTIFICATIONS
        !s.batteryExempt && !s.batteryAsked -> Step.BATTERY
        else -> Step.START
    }
}
