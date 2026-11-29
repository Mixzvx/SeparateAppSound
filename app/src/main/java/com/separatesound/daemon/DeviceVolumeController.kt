package com.separatesound.daemon

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.IAudioService
import android.os.Build
import android.os.Process
import android.os.ServiceManager
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import kotlin.math.roundToInt

import android.media.AudioAttributes

/**
 * Reads and updates independent STREAM_MUSIC device volumes for the built-in speaker and an
 * external device. Active media sinks use AudioManager.setStreamVolume (because AOSP
 * IAudioService.setDeviceVolume skips `[device in use]`), while inactive sinks (e.g. Speaker
 * receiving an AudioPolicyMix) use IAudioService.setDeviceVolume on Android 13+.
 */
class DeviceVolumeController(private val context: Context) {
    data class VolumeSnapshot(
        val speakerPercent: Int,
        val externalPercent: Int,
        val supported: Boolean,
        val speakerSupported: Boolean = supported,
        val externalSupported: Boolean = supported
    )

    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)

    private val audioService: IAudioService? by lazy {
        ServiceManager.getService(Context.AUDIO_SERVICE)?.let { IAudioService.Stub.asInterface(it) }
    }

    private val reflection: ReflectionApi? by lazy { loadReflectionApi() }

    private val mediaAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    fun getVolumes(
        externalDeviceType: Int,
        externalAddress: String,
        appVolumeController: PerAppVolumeController? = null
    ): VolumeSnapshot {
        val am = audioManager ?: return VolumeSnapshot(100, 100, supported = false)
        val range = resolveStreamRange(am, reflection, audioService)
            ?: return VolumeSnapshot(100, 100, supported = false)
        val activeTypes = resolveActiveMediaDeviceTypes(externalDeviceType)
        val streamPct = runCatching {
            indexToPercent(am.getStreamVolume(AudioManager.STREAM_MUSIC), range.first, range.second)
        }.getOrNull()

        val api = reflection
        val service = audioService

        val resolvedExternalAddr = if (externalDeviceType > 0) {
            resolveOutputAddress(am, externalDeviceType, externalAddress)
        } else {
            ""
        }

        val speakerPct: Int? = if (AudioDeviceInfo.TYPE_BUILTIN_SPEAKER in activeTypes) {
            streamPct
        } else if (api != null && service != null) {
            readPercent(api, service, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "", range)
        } else {
            null
        }

        val externalPct: Int? = when {
            appVolumeController?.hasPreservedSession == true -> appVolumeController.currentPercent
            externalDeviceType <= 0 -> null
            externalDeviceType in activeTypes -> streamPct
            api != null && service != null -> {
                if (resolvedExternalAddr.isNotEmpty()) {
                    readPercent(api, service, externalDeviceType, resolvedExternalAddr, range)
                } else {
                    null
                } ?: readPercent(api, service, externalDeviceType, "", range)
            }
            else -> null
        }

        val speakerSupported = speakerPct != null
        val externalSupported = externalPct != null
        return VolumeSnapshot(
            speakerPercent = speakerPct ?: 100,
            externalPercent = externalPct ?: 100,
            supported = speakerSupported || externalSupported,
            speakerSupported = speakerSupported,
            externalSupported = externalSupported
        )
    }

    fun setVolume(
        deviceType: Int,
        address: String,
        percent: Int,
        externalDeviceType: Int,
        externalAddress: String,
        appVolumeController: PerAppVolumeController? = null
    ): VolumeSnapshot {
        val am = audioManager ?: return VolumeSnapshot(100, 100, supported = false)
        val range = resolveStreamRange(am, reflection, audioService)
            ?: return VolumeSnapshot(100, 100, supported = false)

        val clamped = percent.coerceIn(0, 100)
        if (deviceType != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER && appVolumeController?.hasPreservedSession == true) {
            appVolumeController.setPercent(clamped)
            return getVolumes(externalDeviceType, externalAddress, appVolumeController)
        }

        val targetIndex = percentToIndex(clamped, range.first, range.second)
        val activeTypes = resolveActiveMediaDeviceTypes(externalDeviceType)
        val resolvedAddr = if (deviceType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
            ""
        } else {
            resolveOutputAddress(am, deviceType, address)
        }

        if (deviceType in activeTypes) {
            // Active stream output must use setStreamVolume; IAudioService.setDeviceVolume skips [device in use].
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0) }
        } else {
            val api = reflection
            val service = audioService
            if (api != null && service != null) {
                val written = if (resolvedAddr.isNotEmpty()) {
                    writeIndex(api, service, deviceType, resolvedAddr, targetIndex, range.first, range.second)
                } else {
                    false
                }
                if (!written) {
                    writeIndex(api, service, deviceType, "", targetIndex, range.first, range.second)
                }
            }
        }
        return getVolumes(externalDeviceType, externalAddress, appVolumeController)
    }

    private fun resolveOutputAddress(am: AudioManager, deviceType: Int, fallbackAddress: String): String {
        val trimmed = fallbackAddress.trim()
        if (trimmed.isNotEmpty()) return trimmed
        return runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.isSink && it.type == deviceType }
                ?.address
                ?.trim()
                .orEmpty()
        }.getOrDefault("")
    }

    private fun resolveActiveMediaDeviceTypes(externalDeviceType: Int): Set<Int> {
        val api = reflection
        val am = audioManager
        if (api?.getDevicesForAttributesMethod != null && api.adaGetTypeMethod != null && am != null) {
            val types = runCatching {
                val attrs = api.getDevicesForAttributesMethod.invoke(am, mediaAttributes) as? List<*>
                val out = HashSet<Int>()
                attrs?.forEach { ada ->
                    if (ada != null) {
                        (api.adaGetTypeMethod.invoke(ada) as? Int)?.let { out.add(it) }
                    }
                }
                out
            }.getOrNull()
            if (!types.isNullOrEmpty()) return types
        }
        return if (externalDeviceType > 0) {
            setOf(externalDeviceType)
        } else {
            setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        }
    }

    private fun readPercent(
        api: ReflectionApi,
        service: IAudioService,
        deviceType: Int,
        address: String,
        range: Pair<Int, Int>
    ): Int? {
        return runCatching {
            val deviceAttr = api.adaCtor.newInstance(ROLE_OUTPUT, deviceType, address)
            val queryBuilder = api.viBuilderCtor.newInstance(AudioManager.STREAM_MUSIC)
            val queryInfo = api.viBuildMethod.invoke(queryBuilder)
            val curInfo = api.getDeviceVolumeMethod.invoke(service, queryInfo, deviceAttr, opPackage())
                ?: return null
            val idx = api.getVolumeIndexMethod.invoke(curInfo) as Int
            indexToPercent(idx, range.first, range.second)
        }.getOrNull()
    }

    private fun writeIndex(
        api: ReflectionApi,
        service: IAudioService,
        deviceType: Int,
        address: String,
        index: Int,
        minIdx: Int,
        maxIdx: Int
    ): Boolean {
        return runCatching {
            val deviceAttr = api.adaCtor.newInstance(ROLE_OUTPUT, deviceType, address)
            val builder = api.viBuilderCtor.newInstance(AudioManager.STREAM_MUSIC)
            api.setMinVolumeIndexMethod.invoke(builder, minIdx)
            api.setMaxVolumeIndexMethod.invoke(builder, maxIdx)
            api.setVolumeIndexMethod.invoke(builder, index)
            val volInfo = api.viBuildMethod.invoke(builder)
            api.setDeviceVolumeMethod.invoke(service, volInfo, deviceAttr, opPackage())
            true
        }.getOrDefault(false)
    }

    private fun resolveStreamRange(
        am: AudioManager,
        api: ReflectionApi?,
        service: IAudioService?
    ): Pair<Int, Int>? {
        val amRange = runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val min = am.getStreamMinVolume(AudioManager.STREAM_MUSIC)
            if (max > min) Pair(min, max) else null
        }.getOrNull()
        if (amRange != null) return amRange
        if (api == null || service == null) return null
        return runCatching {
            val max = api.getStreamMaxVolumeMethod.invoke(service, AudioManager.STREAM_MUSIC) as Int
            val min = runCatching {
                api.getStreamMinVolumeMethod.invoke(service, AudioManager.STREAM_MUSIC) as Int
            }.getOrDefault(0)
            if (max > min) Pair(min, max) else null
        }.getOrNull()
    }

    private fun opPackage(): String = when (Process.myUid()) {
        Process.SHELL_UID -> "com.android.shell"
        Process.SYSTEM_UID, 0 -> "android"
        else -> context.opPackageName.ifBlank { "android" }
    }

    private fun loadReflectionApi(): ReflectionApi? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching {
            val adaClass = Class.forName("android.media.AudioDeviceAttributes")
            val viClass = Class.forName("android.media.VolumeInfo")
            val vibClass = Class.forName("android.media.VolumeInfo\$Builder")
            val asClass = IAudioService::class.java
            val getDevicesForAttrs = runCatching {
                AudioManager::class.java.getMethod("getDevicesForAttributes", AudioAttributes::class.java)
            }.getOrElse {
                runCatching {
                    AudioManager::class.java.getMethod("getAudioDevicesForAttributes", AudioAttributes::class.java)
                }.getOrNull()
            }
            val adaGetType = runCatching { adaClass.getMethod("getType") }.getOrNull()
            ReflectionApi(
                adaCtor = adaClass.getConstructor(
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    String::class.java
                ),
                viBuilderCtor = vibClass.getConstructor(Int::class.javaPrimitiveType),
                setVolumeIndexMethod = vibClass.getMethod("setVolumeIndex", Int::class.javaPrimitiveType),
                setMinVolumeIndexMethod = vibClass.getMethod("setMinVolumeIndex", Int::class.javaPrimitiveType),
                setMaxVolumeIndexMethod = vibClass.getMethod("setMaxVolumeIndex", Int::class.javaPrimitiveType),
                viBuildMethod = vibClass.getMethod("build"),
                getVolumeIndexMethod = viClass.getMethod("getVolumeIndex"),
                getDeviceVolumeMethod = asClass.getMethod(
                    "getDeviceVolume",
                    viClass,
                    adaClass,
                    String::class.java
                ),
                setDeviceVolumeMethod = asClass.getMethod(
                    "setDeviceVolume",
                    viClass,
                    adaClass,
                    String::class.java
                ),
                getStreamMinVolumeMethod = asClass.getMethod(
                    "getStreamMinVolume",
                    Int::class.javaPrimitiveType
                ),
                getStreamMaxVolumeMethod = asClass.getMethod(
                    "getStreamMaxVolume",
                    Int::class.javaPrimitiveType
                ),
                getDevicesForAttributesMethod = getDevicesForAttrs,
                adaGetTypeMethod = adaGetType
            )
        }.getOrNull()
    }

    private class ReflectionApi(
        val adaCtor: Constructor<*>,
        val viBuilderCtor: Constructor<*>,
        val setVolumeIndexMethod: Method,
        val setMinVolumeIndexMethod: Method,
        val setMaxVolumeIndexMethod: Method,
        val viBuildMethod: Method,
        val getVolumeIndexMethod: Method,
        val getDeviceVolumeMethod: Method,
        val setDeviceVolumeMethod: Method,
        val getStreamMinVolumeMethod: Method,
        val getStreamMaxVolumeMethod: Method,
        val getDevicesForAttributesMethod: Method?,
        val adaGetTypeMethod: Method?
    )

    companion object {
        private const val ROLE_OUTPUT = 2

        fun percentToIndex(percent: Int, minIdx: Int, maxIdx: Int): Int {
            if (maxIdx <= minIdx) return minIdx
            val p = percent.coerceIn(0, 100) / 100f
            return (minIdx + p * (maxIdx - minIdx)).roundToInt().coerceIn(minIdx, maxIdx)
        }

        fun indexToPercent(index: Int, minIdx: Int, maxIdx: Int): Int {
            if (maxIdx <= minIdx) return 0
            val ratio = (index - minIdx).toFloat() / (maxIdx - minIdx).toFloat()
            return (ratio * 100f).roundToInt().coerceIn(0, 100)
        }
    }
}
