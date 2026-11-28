package com.separatesound.service

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.net.toUri
import com.separatesound.data.NotificationCapabilities

object NotificationCapabilitiesHelper {
    private const val FOCUS_URI = "content://miui.statusbar.notification.public"
    private const val PROP_ISLAND_FEATURE = "persist.sys.feature.island"
    private const val SETTING_FOCUS_PROTOCOL = "notification_focus_protocol"
    private val OS_VERSION_REGEX = Regex("""OS(\d+)\.(\d+)(?:\.(\d+))?""", RegexOption.IGNORE_CASE)

    fun detect(context: Context): NotificationCapabilities {
        val supportsLive = Build.VERSION.SDK_INT >= 36
        val liveGranted = if (supportsLive) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.canPostPromotedNotifications() == true
            }.getOrDefault(false)
        } else {
            false
        }

        val isXiaomi = isXiaomiFamily()
        val islandFeature = isXiaomi && readSystemPropertyBoolean(PROP_ISLAND_FEATURE, false)
        val protocol = if (isXiaomi) readFocusProtocolVersion(context) else 0
        val supportsIsland = isXiaomi && islandFeature && protocol >= 2
        val islandGranted = if (supportsIsland) queryCanShowFocus(context) else false
        val systemBridgesLive = isXiaomi && supportsLive && parseHyperOsLiveBridgeSupport(
            osCode = readSystemPropertyInt("ro.mi.os.version.code", 0),
            miOsName = readSystemPropertyString("ro.mi.os.version.name"),
            aiOsName = readSystemPropertyString("ro.ai.os.version.name"),
            incremental = readSystemPropertyString("ro.mi.os.version.incremental")
                .ifEmpty { readSystemPropertyString("ro.build.version.incremental") },
            systemIncremental = readSystemPropertyString("ro.system.build.version.incremental")
        )

        return NotificationCapabilities(
            supportsLiveUpdate = supportsLive,
            liveUpdateGranted = liveGranted,
            supportsHyperIsland = supportsIsland,
            hyperIslandProtocol = protocol,
            hyperIslandGranted = islandGranted,
            systemBridgesLiveUpdates = systemBridgesLive
        )
    }

    internal fun parseHyperOsLiveBridgeSupport(
        osCode: Int,
        miOsName: String?,
        aiOsName: String?,
        incremental: String?,
        systemIncremental: String?
    ): Boolean {
        if (osCode >= 4) return true
        val versionStrings = listOfNotNull(miOsName, aiOsName, incremental, systemIncremental)
        for (raw in versionStrings) {
            val m = OS_VERSION_REGEX.find(raw) ?: continue
            val major = m.groupValues[1].toIntOrNull() ?: continue
            val minor = m.groupValues[2].toIntOrNull() ?: 0
            val patch = m.groupValues[3].toIntOrNull() ?: 0
            if (major >= 4) return true
            if (major == 3 && minor >= 1) return true
            // Xiaomi HyperOS 3.1 incremental builds use OS3.0.3xx.x (e.g. OS3.0.301.0)
            if (major == 3 && minor == 0 && patch >= 300) return true
        }
        return false
    }

    fun openPromotionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 36) {
            val promoIntent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(promoIntent) }.isSuccess) return
        }
        openAppNotificationSettings(context)
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun isXiaomiFamily(): Boolean {
        val m = Build.MANUFACTURER.orEmpty()
        val b = Build.BRAND.orEmpty()
        return m.equals("Xiaomi", ignoreCase = true) ||
            m.equals("Redmi", ignoreCase = true) ||
            m.equals("POCO", ignoreCase = true) ||
            b.equals("Xiaomi", ignoreCase = true) ||
            b.equals("Redmi", ignoreCase = true) ||
            b.equals("POCO", ignoreCase = true)
    }

    private fun readFocusProtocolVersion(context: Context): Int = runCatching {
        Settings.System.getInt(context.contentResolver, SETTING_FOCUS_PROTOCOL, 0)
    }.getOrDefault(0)

    private fun queryCanShowFocus(context: Context): Boolean = runCatching {
        val extras = Bundle().apply { putString("package", context.packageName) }
        val res = context.contentResolver.call(FOCUS_URI.toUri(), "canShowFocus", null, extras)
        res?.getBoolean("canShowFocus", false) == true
    }.getOrDefault(false)

    @SuppressLint("PrivateApi")
    private fun readSystemPropertyBoolean(key: String, defaultValue: Boolean): Boolean = runCatching {
        val sp = Class.forName("android.os.SystemProperties")
        val method = sp.getDeclaredMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
        method.invoke(null, key, defaultValue) as? Boolean ?: defaultValue
    }.getOrDefault(defaultValue)

    @SuppressLint("PrivateApi")
    private fun readSystemPropertyInt(key: String, defaultValue: Int): Int = runCatching {
        val sp = Class.forName("android.os.SystemProperties")
        val method = sp.getDeclaredMethod("getInt", String::class.java, Int::class.javaPrimitiveType)
        method.invoke(null, key, defaultValue) as? Int ?: defaultValue
    }.getOrDefault(defaultValue)

    @SuppressLint("PrivateApi")
    private fun readSystemPropertyString(key: String): String = runCatching {
        val sp = Class.forName("android.os.SystemProperties")
        val method = sp.getDeclaredMethod("get", String::class.java, String::class.java)
        (method.invoke(null, key, "") as? String).orEmpty()
    }.getOrDefault("")
}
