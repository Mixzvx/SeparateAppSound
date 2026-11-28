package com.separatesound.daemon

import android.media.AudioManager
import android.media.audiopolicy.AudioPolicy
import java.lang.reflect.Method

internal object AudioManagerHidden {
    private val registerMethod: Method by lazy {
        AudioManager::class.java.getMethod("registerAudioPolicy", AudioPolicy::class.java)
    }

    private val unregisterMethod: Method by lazy {
        AudioManager::class.java.getMethod("unregisterAudioPolicy", AudioPolicy::class.java)
    }

    fun registerAudioPolicy(audioManager: AudioManager, policy: AudioPolicy): Int {
        return registerMethod.invoke(audioManager, policy) as Int
    }

    fun unregisterAudioPolicy(audioManager: AudioManager, policy: AudioPolicy) {
        unregisterMethod.invoke(audioManager, policy)
    }
}
