package com.separatesound.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Build

class AppRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager

    fun loadLaunchableApps(): List<AppEntry> {
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }
        val byPackage = LinkedHashMap<String, AppEntry>()
        for (info in resolved) {
            val appInfo = info.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName ?: continue
            if (pkg == context.packageName || byPackage.containsKey(pkg)) continue
            val label = appInfo.loadLabel(pm).toString().trim().ifEmpty { pkg }
            byPackage[pkg] = AppEntry(
                packageName = pkg,
                label = label,
                uid = appInfo.uid
            )
        }
        return byPackage.values.sortedBy { it.label.lowercase() }
    }

    fun resolveApp(packageName: String?): AppEntry? {
        if (packageName.isNullOrBlank()) return null
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            val label = appInfo.loadLabel(pm).toString().trim().ifEmpty { packageName }
            AppEntry(packageName = packageName, label = label, uid = appInfo.uid)
        }.getOrNull()
    }

    fun resolveApps(packageNames: List<String>): List<AppEntry> {
        if (packageNames.isEmpty()) return emptyList()
        val seen = HashSet<String>(packageNames.size)
        val result = ArrayList<AppEntry>(packageNames.size)
        for (raw in packageNames) {
            val pkg = raw.trim()
            if (pkg.isEmpty() || !seen.add(pkg)) continue
            resolveApp(pkg)?.let { result.add(it) }
        }
        return result.sortedBy { it.label.lowercase() }
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
    }
}
