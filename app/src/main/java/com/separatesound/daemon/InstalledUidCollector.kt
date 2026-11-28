package com.separatesound.daemon

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import java.lang.reflect.Method

/** Collects installed application metadata across user profiles for UID audio routing planning. */
internal class InstalledUidCollector(private val context: Context) {
    private val isResourceOverlayMethod: Method? by lazy {
        runCatching { ApplicationInfo::class.java.getMethod("isResourceOverlay") }.getOrNull()
    }

    fun collectInstalledAppUids(): List<UidRoutingPlanner.AppUidInfo> {
        val result = ArrayList<UidRoutingPlanner.AppUidInfo>(256)
        val runningUids = collectRunningUids()
        val profiles: List<UserHandle> = resolveAllUserHandles()

        if (profiles.isEmpty()) {
            appendAppsFromPackageManager(context.packageManager, runningUids, result)
            return result
        }

        val createCtxAsUser = runCatching {
            Context::class.java.getMethod(
                "createContextAsUser",
                UserHandle::class.java,
                Int::class.javaPrimitiveType
            )
        }.getOrNull()

        if (createCtxAsUser != null) {
            for (profile in profiles) {
                val userContext = runCatching {
                    createCtxAsUser.invoke(context, profile, 0) as? Context
                }.getOrNull() ?: continue
                appendAppsFromPackageManager(userContext.packageManager, runningUids, result)
            }
        }

        return if (result.isNotEmpty()) {
            result
        } else {
            appendAppsFromPackageManager(context.packageManager, runningUids, result)
            result
        }
    }

    private fun collectRunningUids(): Set<Int> {
        val am = context.getSystemService(ActivityManager::class.java) ?: return emptySet()
        val procs = runCatching { am.runningAppProcesses }.getOrNull().orEmpty()
        val uids = HashSet<Int>(procs.size)
        for (proc in procs) {
            if (proc.uid > 0) uids.add(proc.uid)
        }
        return uids
    }

    @Suppress("UNCHECKED_CAST")
    private fun resolveAllUserHandles(): List<UserHandle> {
        val um = context.getSystemService(UserManager::class.java) ?: return emptyList()
        val allUsers = runCatching {
            UserManager::class.java
                .getMethod("getUserHandles", Boolean::class.javaPrimitiveType)
                .invoke(um, true) as? List<UserHandle>
        }.getOrNull()
        if (!allUsers.isNullOrEmpty()) return allUsers
        return runCatching { um.userProfiles }.getOrDefault(emptyList())
    }

    private fun appendAppsFromPackageManager(
        pm: PackageManager,
        runningUids: Set<Int>,
        out: MutableList<UidRoutingPlanner.AppUidInfo>
    ) {
        val launchablePkgs = queryLaunchablePackages(pm)
        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        for (app in apps) {
            val pkg = app.packageName.orEmpty()
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val hasCode = (app.flags and ApplicationInfo.FLAG_HAS_CODE) != 0
            val isOverlay = runCatching {
                isResourceOverlayMethod?.invoke(app) as? Boolean ?: false
            }.getOrDefault(false)

            out.add(
                UidRoutingPlanner.AppUidInfo(
                    uid = app.uid,
                    packageName = pkg,
                    isSystemApp = isSystem,
                    hasCode = hasCode,
                    isResourceOverlay = isOverlay,
                    isLaunchable = pkg in launchablePkgs,
                    isRunning = app.uid in runningUids
                )
            )
        }
    }

    private fun queryLaunchablePackages(pm: PackageManager): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }
        }.getOrDefault(emptyList())

        val result = HashSet<String>(resolved.size)
        for (info in resolved) {
            info.activityInfo?.packageName?.let { result.add(it) }
        }
        return result
    }
}
