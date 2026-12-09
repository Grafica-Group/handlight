package group.grafica.shakelight.ui.theme

import kotlin.math.pow

/**
 * The app's colours as ARGB longs, kept free of Compose types so a JVM test can check every
 * text and control pair against WCAG 2.2 contrast (4.5:1 text, 3:1 non-text).
 */
object Palette {
    object Dark {
        const val BACKGROUND = 0xFF101418
        const val SURFACE = 0xFF1C2228
        const val ON_BACKGROUND = 0xFFF2F4F7
        const val MUTED = 0xFFB8C0CC
        const val PRIMARY = 0xFFFFC94D
        const val ON_PRIMARY = 0xFF1A1300
        const val OUTLINE = 0xFF8A94A3
    }

    object Light {
        const val BACKGROUND = 0xFFFAFAF7
        const val SURFACE = 0xFFFFFFFF
        const val ON_BACKGROUND = 0xFF15191E
        const val MUTED = 0xFF4A525C
        const val PRIMARY = 0xFF7A5200
        const val ON_PRIMARY = 0xFFFFFFFF
        const val OUTLINE = 0xFF6B7480
    }
}

object Contrast {
    private fun channel(v: Long): Double {
        val c = v / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(argb: Long): Double =
        0.2126 * channel((argb shr 16) and 0xFF) +
            0.7152 * channel((argb shr 8) and 0xFF) +
            0.0722 * channel(argb and 0xFF)

    fun ratio(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
