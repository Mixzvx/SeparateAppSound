package com.separatesound.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.UserHandle
import androidx.core.content.ContextCompat

/** Watches package install/uninstall events across user profiles and invokes [onPackagesChanged] debounced. */
internal class PackageChangeWatcher(
    private val context: Context,
    private val handler: Handler,
    private val onPackagesChanged: () -> Unit
) {
    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)
    private var packageReceiverRegistered = false
    private var launcherCallbackRegistered = false

    private val debouncedRefresh = Runnable { onPackagesChanged() }

    private val launcherAppsCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = schedule()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = schedule()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = schedule()
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            if (!replacing) schedule()
        }
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            if (!replacing) schedule()
        }
    }

    private val packageBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val replacing = intent?.getBooleanExtra(Intent.EXTRA_REPLACING, false) == true
            if (!replacing) {
                schedule()
            }
        }
    }

    fun register() {
        if (!launcherCallbackRegistered) {
            runCatching {
                launcherApps?.registerCallback(launcherAppsCallback, handler)
                launcherCallbackRegistered = true
            }
        }
        if (!packageReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            }
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    packageBroadcastReceiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                packageReceiverRegistered = true
            }
        }
    }

    fun unregister() {
        handler.removeCallbacks(debouncedRefresh)
        if (launcherCallbackRegistered) {
            launcherCallbackRegistered = false
            runCatching { launcherApps?.unregisterCallback(launcherAppsCallback) }
        }
        if (packageReceiverRegistered) {
            packageReceiverRegistered = false
            runCatching { context.unregisterReceiver(packageBroadcastReceiver) }
        }
    }

    private fun schedule() {
        handler.removeCallbacks(debouncedRefresh)
        handler.postDelayed(debouncedRefresh, 450L)
    }
}
