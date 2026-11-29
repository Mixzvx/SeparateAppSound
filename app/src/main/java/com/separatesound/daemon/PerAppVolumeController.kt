package com.separatesound.daemon

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.ServiceManager
import java.lang.reflect.Method
import kotlin.math.pow

/**
 * Controls per-app playback gain ([PlayerProxy.setVolume] + optional OEM [IAudioService.setPlayerVolume])
 * for separated UIDs under [com.separatesound.data.RoutingDirection.PHONE_DEFAULT].
 *
 * When Speaker stays default for media, Android ignores or drops external per-device volume updates
 * (and skips BT AVRCP when mA2dp is unbound). Attenuating matching playback configurations directly
 * changes the separated app's audio independently and restores 1.0f on stop or mode switch.
 */
class PerAppVolumeController(
    context: Context,
    private val mainHandler: Handler
) {
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val reflection: PlaybackReflection? = loadReflection()

    private var targetUids: Set<Int> = emptySet()
    private val touchedUids = HashSet<Int>()
    private var callbackRegistered = false
    private var suspendedForCall = false

    var currentPercent: Int = 100
        private set

    val isActive: Boolean
        get() = targetUids.isNotEmpty() && !suspendedForCall

    val hasPreservedSession: Boolean
        get() = targetUids.isNotEmpty()

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            if (targetUids.isEmpty() || suspendedForCall) return
            applyPercentToConfigs(configs.orEmpty(), currentPercent)
        }
    }

    fun setTargets(uids: IntArray) {
        val nextSet = uids.filter { it > 0 }.toHashSet()
        if (nextSet.isEmpty()) {
            restoreAll()
            return
        }

        suspendedForCall = false
        val removed = targetUids.filter { it !in nextSet }.toSet()
        if (removed.isNotEmpty()) {
            restoreUids(removed)
            touchedUids.removeAll(removed)
        }

        targetUids = nextSet
        registerCallbackIfNeeded()
        applyPercentToAll(currentPercent)
    }

    fun suspendForCall() {
        if (targetUids.isEmpty()) return
        suspendedForCall = true
        unregisterCallback()
        val toRestore = HashSet<Int>(touchedUids.size + targetUids.size).apply {
            addAll(touchedUids)
            addAll(targetUids)
        }
        if (toRestore.isNotEmpty()) {
            restoreUids(toRestore)
        }
    }

    fun setPercent(percent: Int): Int {
        currentPercent = percent.coerceIn(0, 100)
        if (targetUids.isNotEmpty() && !suspendedForCall) {
            registerCallbackIfNeeded()
            applyPercentToAll(currentPercent)
        }
        return currentPercent
    }

    fun restoreAll() {
        suspendedForCall = false
        unregisterCallback()
        val toRestore = HashSet<Int>(touchedUids.size + targetUids.size).apply {
            addAll(touchedUids)
            addAll(targetUids)
        }
        targetUids = emptySet()
        touchedUids.clear()
        currentPercent = 100
        if (toRestore.isNotEmpty()) {
            restoreUids(toRestore)
        }
    }

    private fun applyPercentToAll(percent: Int) {
        val configs = queryPlaybackConfigs()
        applyPercentToConfigs(configs, percent)
    }

    private fun applyPercentToConfigs(configs: List<AudioPlaybackConfiguration>, percent: Int) {
        if (targetUids.isEmpty() || configs.isEmpty()) return
        val api = reflection ?: return
        val gain = percentToPlaybackGain(percent)
        for (cfg in configs) {
            val uid = readClientUid(api, cfg) ?: continue
            if (uid !in targetUids) continue
            if (!isSeparatedUsage(cfg.audioAttributes)) continue
            if (applyGainToConfig(api, cfg, gain)) {
                touchedUids.add(uid)
            }
        }
    }

    private fun restoreUids(uids: Set<Int>) {
        val api = reflection ?: return
        val configs = queryPlaybackConfigs()
        for (cfg in configs) {
            val uid = readClientUid(api, cfg) ?: continue
            if (uid !in uids) continue
            if (!isSeparatedUsage(cfg.audioAttributes)) continue
            applyGainToConfig(api, cfg, 1.0f)
        }
    }

    private fun queryPlaybackConfigs(): List<AudioPlaybackConfiguration> {
        val fromAm = runCatching { audioManager?.activePlaybackConfigurations }.getOrNull()
        if (!fromAm.isNullOrEmpty()) return fromAm
        val api = reflection ?: return emptyList()
        val svc = api.audioService ?: return emptyList()
        val m = api.getActivePlaybackConfigsMethod ?: return emptyList()
        @Suppress("UNCHECKED_CAST")
        return runCatching { m.invoke(svc) as? List<AudioPlaybackConfiguration> }.getOrNull().orEmpty()
    }

    private fun readClientUid(api: PlaybackReflection, cfg: AudioPlaybackConfiguration): Int? {
        return runCatching { api.getClientUidMethod.invoke(cfg) as? Int }.getOrNull()
    }

    private fun applyGainToConfig(
        api: PlaybackReflection,
        cfg: AudioPlaybackConfiguration,
        gain: Float
    ): Boolean {
        var applied = false
        runCatching {
            val proxy = api.getPlayerProxyMethod.invoke(cfg)
            if (proxy != null) {
                api.playerSetVolumeMethod.invoke(proxy, gain)
                applied = true
            }
        }
        val svc = api.audioService
        val setPlayerVol = api.setPlayerVolumeMethod
        if (svc != null && setPlayerVol != null) {
            runCatching {
                setPlayerVol.invoke(svc, cfg, gain)
                applied = true
            }
        }
        return applied
    }

    private fun registerCallbackIfNeeded() {
        if (callbackRegistered) return
        val am = audioManager ?: return
        runCatching {
            am.registerAudioPlaybackCallback(playbackCallback, mainHandler)
            callbackRegistered = true
        }
    }

    private fun unregisterCallback() {
        if (!callbackRegistered) return
        callbackRegistered = false
        val am = audioManager ?: return
        runCatching {
            am.unregisterAudioPlaybackCallback(playbackCallback)
        }
    }

    private fun loadReflection(): PlaybackReflection? {
        return runCatching {
            val apcClass = AudioPlaybackConfiguration::class.java
            val proxyClass = Class.forName("android.media.PlayerProxy")
            val getClientUid = apcClass.getMethod("getClientUid")
            val getPlayerProxy = apcClass.getMethod("getPlayerProxy")
            val playerSetVol = proxyClass.getMethod("setVolume", Float::class.javaPrimitiveType)

            val service = runCatching {
                val binder = ServiceManager.getService(Context.AUDIO_SERVICE)
                if (binder != null) {
                    val stubClass = Class.forName("android.media.IAudioService\$Stub")
                    stubClass.getMethod("asInterface", android.os.IBinder::class.java)
                        .invoke(null, binder)
                } else {
                    null
                }
            }.getOrNull()

            val svcClass = service?.javaClass
            val getConfigs = svcClass?.let { cls ->
                runCatching { cls.getMethod("getActivePlaybackConfigurations") }.getOrNull()
            }
            val setPlayerVol = svcClass?.let { cls ->
                runCatching {
                    cls.getMethod("setPlayerVolume", apcClass, Float::class.javaPrimitiveType)
                }.getOrNull()
            }

            PlaybackReflection(
                getClientUidMethod = getClientUid,
                getPlayerProxyMethod = getPlayerProxy,
                playerSetVolumeMethod = playerSetVol,
                audioService = service,
                getActivePlaybackConfigsMethod = getConfigs,
                setPlayerVolumeMethod = setPlayerVol
            )
        }.getOrNull()
    }

    private class PlaybackReflection(
        val getClientUidMethod: Method,
        val getPlayerProxyMethod: Method,
        val playerSetVolumeMethod: Method,
        val audioService: Any?,
        val getActivePlaybackConfigsMethod: Method?,
        val setPlayerVolumeMethod: Method?
    )

    companion object {
        internal fun isSeparatedUsage(attrs: AudioAttributes?): Boolean {
            val usage = attrs?.usage ?: AudioAttributes.USAGE_MEDIA
            return usage == AudioAttributes.USAGE_MEDIA ||
                usage == AudioAttributes.USAGE_GAME ||
                usage == AudioAttributes.USAGE_UNKNOWN
        }

        internal fun percentToPlaybackGain(percent: Int): Float {
            val p = percent.coerceIn(0, 100)
            if (p <= 0) return 0f
            if (p >= 100) return 1f
            return (p / 100f).pow(2.0f).coerceIn(0f, 1f)
        }
    }
}
