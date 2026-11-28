package com.separatesound.daemon

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import com.separatesound.data.MicScope
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/**
 * Sets a soft system-wide preferred microphone via `setPreferredDeviceForCapturePreset`
 * (`DEVICE_ROLE_PREFERRED`), backing up and restoring prior capture preset defaults.
 * Because it sets a preferred role rather than blocking devices (`DEVICE_ROLE_DISABLED`), apps that
 * explicitly specify `AudioRecord.setPreferredDevice` retain priority without conflicts, and Android
 * falls back automatically if the chosen device disconnects.
 */
internal class MicPreferenceController(private val context: Context) {
    data class ApplyResult(
        val active: Boolean,
        val micKey: String?,
        val label: String,
        val scope: MicScope
    )

    private class PresetBackup(
        val preset: Int,
        val previousDevices: List<Any>
    )

    private class ReflectionApi(
        val adaCtor: Constructor<*>,
        val setPreferredMethod: Method,
        val setPreferredListMethod: Method?,
        val clearMethod: Method,
        val getPreferredMethod: Method?
    )

    private val audioManager: AudioManager =
        context.getSystemService(AudioManager::class.java)
            ?: error("AudioManager unavailable in system context")

    private val api: ReflectionApi? by lazy { loadApi() }
    private val managedBackups = LinkedHashMap<Int, PresetBackup>()

    val isApplied: Boolean
        get() = managedBackups.isNotEmpty()

    fun apply(
        micKey: String?,
        deviceType: Int,
        address: String,
        scope: MicScope
    ): ApplyResult {
        if (micKey.isNullOrBlank() || deviceType <= 0) {
            restore()
            return ApplyResult(active = false, micKey = null, label = "", scope = scope)
        }

        val inputDevice = findInputMic(deviceType, address)
            ?: run {
                restore()
                return ApplyResult(active = false, micKey = micKey, label = "", scope = scope)
            }

        val r = api ?: error("CapturePreset preference APIs unavailable on this Android build")
        val ada = r.adaCtor.newInstance(inputDevice)

        val desiredPresets = ArrayList<Int>(MEDIA_PRESETS.size + CALL_PRESETS.size).apply {
            for (p in MEDIA_PRESETS) add(p)
            if (scope == MicScope.ALL) {
                for (p in CALL_PRESETS) add(p)
            }
        }

        // Release any preset no longer in the desired scope (e.g. switching ALL -> MEDIA_ONLY).
        val toRelease = managedBackups.keys.filter { it !in desiredPresets }
        for (preset in toRelease) {
            managedBackups.remove(preset)?.let { restoreOne(r, it) }
        }

        var coreApplied = false
        for (preset in desiredPresets) {
            if (!managedBackups.containsKey(preset)) {
                val previous = readPreviousDevices(r, preset)
                managedBackups[preset] = PresetBackup(preset = preset, previousDevices = previous)
            }
            val ok = runCatching {
                r.setPreferredMethod.invoke(audioManager, preset, ada) as? Boolean ?: false
            }.getOrDefault(false)
            if (ok && (preset == MediaRecorder.AudioSource.MIC || preset == MediaRecorder.AudioSource.VOICE_COMMUNICATION)) {
                coreApplied = true
            }
        }

        if (!coreApplied) {
            restore()
            error("setPreferredDeviceForCapturePreset was rejected for deviceType=$deviceType")
        }

        val displayLabel = inputDevice.productName?.toString().orEmpty().ifBlank { micKey }
        return ApplyResult(
            active = true,
            micKey = micKey,
            label = displayLabel,
            scope = scope
        )
    }

    fun restore() {
        if (managedBackups.isEmpty()) return
        val r = api ?: run {
            managedBackups.clear()
            return
        }
        val backups = managedBackups.values.toList()
        managedBackups.clear()
        for (backup in backups) {
            restoreOne(r, backup)
        }
    }

    private fun restoreOne(r: ReflectionApi, backup: PresetBackup) {
        runCatching {
            val prev = backup.previousDevices
            when {
                prev.isEmpty() -> {
                    r.clearMethod.invoke(audioManager, backup.preset)
                }
                r.setPreferredListMethod != null -> {
                    r.setPreferredListMethod.invoke(audioManager, backup.preset, prev)
                }
                else -> {
                    r.setPreferredMethod.invoke(audioManager, backup.preset, prev.first())
                }
            }
        }
    }

    private fun readPreviousDevices(r: ReflectionApi, preset: Int): List<Any> {
        val getMethod = r.getPreferredMethod ?: return emptyList()
        val list = runCatching {
            getMethod.invoke(audioManager, preset) as? List<*>
        }.getOrNull() ?: return emptyList()
        return list.filterNotNull()
    }

    private fun findInputMic(targetType: Int, targetAddress: String): AudioDeviceInfo? {
        val sources = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).filter { it.isSource }
        if (targetAddress.isNotEmpty()) {
            sources.firstOrNull {
                it.type == targetType && runCatching { it.address }.getOrNull().orEmpty() == targetAddress
            }?.let { return it }
            // Built-in sub-mics (bottom vs back) share type=15 and are disambiguated strictly by address.
            if (targetType == AudioDeviceInfo.TYPE_BUILTIN_MIC) return null
        }
        return sources.firstOrNull { it.type == targetType }
    }

    private fun loadApi(): ReflectionApi? = runCatching {
        val adaCls = Class.forName("android.media.AudioDeviceAttributes")
        val adaCtor = adaCls.getConstructor(AudioDeviceInfo::class.java)
        val setPreferred = AudioManager::class.java.getMethod(
            "setPreferredDeviceForCapturePreset",
            Int::class.javaPrimitiveType,
            adaCls
        )
        val setPreferredList = runCatching {
            AudioManager::class.java.getMethod(
                "setPreferredDevicesForCapturePreset",
                Int::class.javaPrimitiveType,
                List::class.java
            )
        }.getOrNull()
        val clear = AudioManager::class.java.getMethod(
            "clearPreferredDevicesForCapturePreset",
            Int::class.javaPrimitiveType
        )
        val getPreferred = runCatching {
            AudioManager::class.java.getMethod(
                "getPreferredDevicesForCapturePreset",
                Int::class.javaPrimitiveType
            )
        }.getOrNull()
        ReflectionApi(
            adaCtor = adaCtor,
            setPreferredMethod = setPreferred,
            setPreferredListMethod = setPreferredList,
            clearMethod = clear,
            getPreferredMethod = getPreferred
        )
    }.getOrNull()

    private companion object {
        val MEDIA_PRESETS = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.CAMCORDER,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_PERFORMANCE
        )

        val CALL_PRESETS = intArrayOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION
        )
    }
}
