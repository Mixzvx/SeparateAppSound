package com.separatesound.daemon

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/**
 * Temporarily binds Android audio product strategies (media, plus notifications/ringtones/alarms
 * when requested) to the phone's built-in speaker in Phone-Default mode, while backing up and
 * restoring any prior user/system preferences cleanly.
 */
internal class StrategyPreferenceController(private val audioManager: AudioManager) {

    private class StrategyBackup(
        val id: Int,
        val strategy: Any,
        val previousDevices: List<Any>
    )

    private class ReflectionApi(
        val strategyClass: Class<*>,
        val adaClass: Class<*>,
        val adaCtor: Constructor<*>,
        val getStrategiesMethod: Method,
        val getStrategyIdMethod: Method,
        val supportsAttrMethod: Method,
        val setPreferredDeviceMethod: Method,
        val setPreferredDevicesMethod: Method?,
        val removePreferredDeviceMethod: Method,
        val getPreferredDevicesMethod: Method?,
        val getPreferredDeviceMethod: Method?
    )

    private val api: ReflectionApi? by lazy { loadApi() }
    private val managedBackups = LinkedHashMap<Int, StrategyBackup>()

    val isApplied: Boolean
        get() = managedBackups.isNotEmpty()

    /**
     * Routes system media (and optionally notifications, ringtones, alarms, and UI clicks) to
     * [speaker] without touching call/telephony strategies. Throws if the core media strategy cannot
     * be redirected on this device.
     */
    fun applySpeakerDefaults(speaker: AudioDeviceInfo, includeAlerts: Boolean) {
        val r = api ?: error("AudioProductStrategy APIs unavailable on this Android build")
        val speakerAda = r.adaCtor.newInstance(speaker)
        val strategies = (r.getStrategiesMethod.invoke(null) as? List<*>).orEmpty()
        if (strategies.isEmpty()) error("No AudioProductStrategy entries available")

        val mediaMatches = findMatchingStrategies(r, strategies, MEDIA_USAGES)
        if (mediaMatches.isEmpty()) error("Media AudioProductStrategy not found")

        val alertMatches = if (includeAlerts) {
            findMatchingStrategies(r, strategies, ALERT_USAGES)
        } else {
            emptyList()
        }

        val desired = LinkedHashMap<Int, Any>(mediaMatches.size + alertMatches.size)
        for ((id, strat) in mediaMatches) desired[id] = strat
        for ((id, strat) in alertMatches) desired.putIfAbsent(id, strat)

        // Restore any strategy we previously managed that is no longer requested (e.g. alerts toggled off).
        val toRelease = managedBackups.keys.filter { it !in desired.keys }
        for (id in toRelease) {
            managedBackups.remove(id)?.let { restoreOne(r, it) }
        }

        val mediaIds = mediaMatches.map { it.first }.toSet()
        for ((id, strategy) in desired) {
            if (!managedBackups.containsKey(id)) {
                val previous = readPreviousDevices(r, strategy)
                managedBackups[id] = StrategyBackup(id = id, strategy = strategy, previousDevices = previous)
            }
            val applied = runCatching {
                r.setPreferredDeviceMethod.invoke(audioManager, strategy, speakerAda) as? Boolean ?: false
            }.getOrDefault(false)
            if (!applied && id in mediaIds) {
                restore()
                error("setPreferredDeviceForStrategy failed for media strategy (id=$id)")
            }
        }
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

    private fun restoreOne(r: ReflectionApi, backup: StrategyBackup) {
        runCatching {
            val prev = backup.previousDevices
            when {
                prev.isEmpty() -> {
                    r.removePreferredDeviceMethod.invoke(audioManager, backup.strategy)
                }
                r.setPreferredDevicesMethod != null -> {
                    r.setPreferredDevicesMethod.invoke(audioManager, backup.strategy, prev)
                }
                else -> {
                    r.setPreferredDeviceMethod.invoke(audioManager, backup.strategy, prev.first())
                }
            }
        }
    }

    private fun findMatchingStrategies(
        r: ReflectionApi,
        strategies: List<*>,
        usages: IntArray
    ): List<Pair<Int, Any>> {
        val out = ArrayList<Pair<Int, Any>>()
        val seenIds = HashSet<Int>()
        val attrs = usages.map { usage -> AudioAttributes.Builder().setUsage(usage).build() }
        for (raw in strategies) {
            val strategy = raw ?: continue
            val id = runCatching { r.getStrategyIdMethod.invoke(strategy) as Int }.getOrNull() ?: continue
            if (id in seenIds) continue
            val matches = attrs.any { attr ->
                runCatching { r.supportsAttrMethod.invoke(strategy, attr) as? Boolean ?: false }
                    .getOrDefault(false)
            }
            if (matches) {
                seenIds.add(id)
                out.add(id to strategy)
            }
        }
        return out
    }

    private fun readPreviousDevices(r: ReflectionApi, strategy: Any): List<Any> {
        if (r.getPreferredDevicesMethod != null) {
            val list = runCatching {
                r.getPreferredDevicesMethod.invoke(audioManager, strategy) as? List<*>
            }.getOrNull()
            if (list != null) return list.filterNotNull()
        }
        if (r.getPreferredDeviceMethod != null) {
            val single = runCatching { r.getPreferredDeviceMethod.invoke(audioManager, strategy) }.getOrNull()
            if (single != null) return listOf(single)
        }
        return emptyList()
    }

    private fun loadApi(): ReflectionApi? = runCatching {
        val stratCls = Class.forName("android.media.audiopolicy.AudioProductStrategy")
        val adaCls = Class.forName("android.media.AudioDeviceAttributes")
        val adaCtor = adaCls.getConstructor(AudioDeviceInfo::class.java)
        val getStrategies = AudioManager::class.java.getMethod("getAudioProductStrategies")
        val getId = stratCls.getMethod("getId")
        val supportsAttr = stratCls.getMethod("supportsAudioAttributes", AudioAttributes::class.java)
        val setPref = AudioManager::class.java.getMethod("setPreferredDeviceForStrategy", stratCls, adaCls)
        val setPrefs = runCatching {
            AudioManager::class.java.getMethod("setPreferredDevicesForStrategy", stratCls, List::class.java)
        }.getOrNull()
        val rmPref = AudioManager::class.java.getMethod("removePreferredDeviceForStrategy", stratCls)
        val getPrefs = runCatching {
            AudioManager::class.java.getMethod("getPreferredDevicesForStrategy", stratCls)
        }.getOrNull()
        val getPref = runCatching {
            AudioManager::class.java.getMethod("getPreferredDeviceForStrategy", stratCls)
        }.getOrNull()
        ReflectionApi(
            strategyClass = stratCls,
            adaClass = adaCls,
            adaCtor = adaCtor,
            getStrategiesMethod = getStrategies,
            getStrategyIdMethod = getId,
            supportsAttrMethod = supportsAttr,
            setPreferredDeviceMethod = setPref,
            setPreferredDevicesMethod = setPrefs,
            removePreferredDeviceMethod = rmPref,
            getPreferredDevicesMethod = getPrefs,
            getPreferredDeviceMethod = getPref
        )
    }.getOrNull()

    private companion object {
        val MEDIA_USAGES = intArrayOf(
            AudioAttributes.USAGE_MEDIA,
            AudioAttributes.USAGE_GAME
        )

        val ALERT_USAGES = intArrayOf(
            AudioAttributes.USAGE_NOTIFICATION,
            AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
            AudioAttributes.USAGE_ALARM,
            AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
        )
    }
}
