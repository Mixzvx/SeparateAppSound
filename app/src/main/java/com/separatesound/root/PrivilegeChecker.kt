package com.separatesound.root

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.separatesound.data.PrivilegeMode
import com.separatesound.data.PrivilegeStatus
import rikka.shizuku.Shizuku

/**
 * Evaluates Root and Shizuku availability according to the selected [PrivilegeMode].
 */
object PrivilegeChecker {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val SHIZUKU_PERMISSION_REQUEST_CODE = 10042

    fun evaluate(context: Context, mode: PrivilegeMode): PrivilegeStatus {
        val rootAvailable = if (mode == PrivilegeMode.SHIZUKU) {
            false
        } else {
            RootChecker.isRootAvailable()
        }
        val shizukuInstalled = isPackageInstalled(context.packageManager, SHIZUKU_PACKAGE)
        val shizukuAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val shizukuPermGranted = if (shizukuAlive) {
            runCatching {
                !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        return resolveStatus(
            mode = mode,
            rootAvailable = rootAvailable,
            shizukuInstalled = shizukuInstalled,
            shizukuAlive = shizukuAlive,
            shizukuPermGranted = shizukuPermGranted
        )
    }

    fun resolveStatus(
        mode: PrivilegeMode,
        rootAvailable: Boolean,
        shizukuInstalled: Boolean,
        shizukuAlive: Boolean,
        shizukuPermGranted: Boolean
    ): PrivilegeStatus {
        val shizukuState = when {
            shizukuAlive && shizukuPermGranted -> PrivilegeStatus.SHIZUKU_READY
            shizukuAlive -> PrivilegeStatus.SHIZUKU_PERMISSION_REQUIRED
            shizukuInstalled -> PrivilegeStatus.SHIZUKU_NOT_RUNNING
            else -> PrivilegeStatus.SHIZUKU_NOT_INSTALLED
        }

        return when (mode) {
            PrivilegeMode.ROOT -> {
                if (rootAvailable) PrivilegeStatus.ROOT_READY else PrivilegeStatus.UNAVAILABLE
            }
            PrivilegeMode.SHIZUKU -> shizukuState
            PrivilegeMode.AUTO -> {
                if (rootAvailable) PrivilegeStatus.ROOT_READY else shizukuState
            }
        }
    }

    fun activeBackendFor(status: PrivilegeStatus): PrivilegeMode? = when (status) {
        PrivilegeStatus.ROOT_READY -> PrivilegeMode.ROOT
        PrivilegeStatus.SHIZUKU_READY -> PrivilegeMode.SHIZUKU
        else -> null
    }

    fun requestShizukuPermission(): Boolean {
        return runCatching {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            true
        }.getOrDefault(false)
    }

    fun launchShizukuApp(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }
}
