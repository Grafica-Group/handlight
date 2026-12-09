package group.grafica.shakelight.torch

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Drives the flashlight through CameraManager.setTorchMode, which needs no CAMERA permission.
 * The torch state comes from the system's TorchCallback, not from what this class last asked for,
 * so the state stays right when another app or the quick-settings tile changes the torch, or when
 * a camera app takes the flash away.
 */
class TorchController(context: Context) {
    private val cameraManager = context.getSystemService(CameraManager::class.java)

    /** The back camera with a flash, else any camera with one, else null. */
    val cameraId: String? = findFlashCamera()
    val hasFlash: Boolean get() = cameraId != null

    private val state = MutableStateFlow(false)
    val isOn: StateFlow<Boolean> = state.asStateFlow()

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) state.value = enabled
        }

        override fun onTorchModeUnavailable(id: String) {
            if (id == cameraId) state.value = false
        }
    }
    private var registered = false

    private fun findFlashCamera(): String? = try {
        val withFlash = cameraManager.cameraIdList.filter {
            cameraManager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        withFlash.firstOrNull {
            cameraManager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    } catch (_: CameraAccessException) {
        null
    }

    fun start() {
        if (!registered && hasFlash) {
            cameraManager.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            registered = true
        }
    }

    fun stop() {
        if (registered) {
            cameraManager.unregisterTorchCallback(callback)
            registered = false
        }
    }

    /** Returns false when the torch could not be set, for example while a camera app holds it. */
    fun set(on: Boolean): Boolean {
        val id = cameraId ?: return false
        return try {
            cameraManager.setTorchMode(id, on)
            true
        } catch (_: CameraAccessException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun toggle(): Boolean = set(!state.value)
}
