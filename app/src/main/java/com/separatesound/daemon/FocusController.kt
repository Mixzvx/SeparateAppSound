package com.separatesound.daemon

import android.content.Context
import android.media.IAudioService
import android.os.Process
import android.os.ServiceManager
import android.provider.Settings

/**
 * Enables concurrent media playback across apps while routing separation is active,
 * and restores the original setting when stopped.
 */
class FocusController(private val context: Context) {
    private val audioService: IAudioService? by lazy {
        ServiceManager.getService(Context.AUDIO_SERVICE)?.let { IAudioService.Stub.asInterface(it) }
    }

    private var appliedByUs = false
    private var shouldDisableOnStop = false

    val isEnabled: Boolean
        get() = appliedByUs

    fun enable(): Boolean {
        val uid = Process.myUid()
        if (uid != 0 && uid != Process.SYSTEM_UID) {
            // AOSP AudioService.setMultiAudioFocusEnabled writes Settings using pkg="android" without
            // clearing calling identity, which throws SecurityException inside system_server for UID 2000.
            return false
        }
        val service = audioService ?: return false
        if (!appliedByUs) {
            val prev = runCatching {
                Settings.System.getInt(context.contentResolver, KEY_MULTI_AUDIO_FOCUS, 0)
            }.getOrDefault(0)
            shouldDisableOnStop = (prev == 0)
        }
        return runCatching {
            service.setMultiAudioFocusEnabled(true)
            appliedByUs = true
            true
        }.getOrDefault(false)
    }

    fun restore() {
        if (!appliedByUs) return
        val shouldDisable = shouldDisableOnStop
        appliedByUs = false
        shouldDisableOnStop = false
        if (shouldDisable) {
            runCatching {
                audioService?.setMultiAudioFocusEnabled(false)
            }
        }
    }

    private companion object {
        const val KEY_MULTI_AUDIO_FOCUS = "multi_audio_focus_enabled"
    }
}
