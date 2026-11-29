package com.separatesound.daemon

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import com.separatesound.data.QuickAppCandidate
import java.lang.reflect.Method

/**
 * Pure ranking helper for combining active audio sessions, foreground task, selected app, and recent picks.
 */
object QuickAppRanker {
    const val DEFAULT_MAX_CANDIDATES = 6

    fun buildCandidates(
        sessions: List<DaemonProtocol.QuickSessionDto>,
        foregroundPackage: String?,
        selectedPackage: String? = null,
        recentPackages: List<String>,
        excludedPackage: String? = null,
        maxCount: Int = DEFAULT_MAX_CANDIDATES,
        selectedPackages: List<String> = listOfNotNull(selectedPackage)
    ): List<QuickAppCandidate> {
        if (maxCount <= 0) return emptyList()

        val playingSet = LinkedHashSet<String>()
        val audioSessionSet = LinkedHashSet<String>()
        for (s in sessions) {
            val pkg = s.packageName.trim()
            if (pkg.isEmpty() || pkg == excludedPackage) continue
            if (s.playing) {
                playingSet.add(pkg)
            } else {
                audioSessionSet.add(pkg)
            }
        }

        val fg = foregroundPackage?.trim()?.takeIf { it.isNotEmpty() && it != excludedPackage }
        val selectedList = selectedPackages.map { it.trim() }.filter { it.isNotEmpty() && it != excludedPackage }
        val recentSet = LinkedHashSet<String>()
        for (pkg in recentPackages) {
            val trimmed = pkg.trim()
            if (trimmed.isNotEmpty() && trimmed != excludedPackage) {
                recentSet.add(trimmed)
            }
        }

        val orderedPkgs = LinkedHashSet<String>(maxCount * 2)
        playingSet.forEach { orderedPkgs.add(it) }
        audioSessionSet.forEach { orderedPkgs.add(it) }
        if (fg != null) orderedPkgs.add(fg)
        selectedList.forEach { orderedPkgs.add(it) }
        recentSet.forEach { orderedPkgs.add(it) }

        val result = ArrayList<QuickAppCandidate>(minOf(maxCount, orderedPkgs.size))
        for (pkg in orderedPkgs) {
            if (result.size >= maxCount) break
            result.add(
                QuickAppCandidate(
                    packageName = pkg,
                    isPlayingAudio = pkg in playingSet,
                    isAudioSession = pkg in playingSet || pkg in audioSessionSet,
                    isForeground = pkg == fg,
                    isRecent = pkg in recentSet
                )
            )
        }
        return result
    }
}

/**
 * Queries active media playback sessions and top foreground task on-demand inside the privileged daemon.
 */
class QuickStateCollector(
    private val context: Context,
    private val ownPackageName: String = "com.separatesound"
) {
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val activityManager: ActivityManager? = context.getSystemService(ActivityManager::class.java)
    private val pm: PackageManager = context.packageManager

    private val getClientUidMethod: Method? by lazy {
        runCatching { AudioPlaybackConfiguration::class.java.getMethod("getClientUid") }.getOrNull()
    }
    private val getPlayerStateMethod: Method? by lazy {
        runCatching { AudioPlaybackConfiguration::class.java.getMethod("getPlayerState") }.getOrNull()
    }

    data class Snapshot(
        val foregroundPackage: String?,
        val sessions: List<DaemonProtocol.QuickSessionDto>
    )

    fun collect(): Snapshot {
        val launchable = queryLaunchablePackages()
        val sessions = collectPlaybackSessions(launchable)
        val foreground = findTopForegroundPackage(launchable)
        return Snapshot(foregroundPackage = foreground, sessions = sessions)
    }

    private fun collectPlaybackSessions(launchable: Set<String>): List<DaemonProtocol.QuickSessionDto> {
        val am = audioManager ?: return emptyList()
        val getUid = getClientUidMethod ?: return emptyList()
        val configs = runCatching { am.activePlaybackConfigurations }.getOrNull().orEmpty()
        if (configs.isEmpty()) return emptyList()

        val byPkg = LinkedHashMap<String, Boolean>()
        for (cfg in configs) {
            val usage = cfg.audioAttributes.usage
            if (usage !in MEDIA_USAGES) continue
            val uid = runCatching { getUid.invoke(cfg) as? Int }.getOrNull() ?: continue
            if (!UidRoutingPlanner.isApplicationUid(uid)) continue
            val pkg = resolveBestPackageForUid(uid, launchable) ?: continue
            if (pkg == ownPackageName) continue

            val playerState = runCatching {
                getPlayerStateMethod?.invoke(cfg) as? Int
            }.getOrNull()
            val isPlaying = playerState == PLAYER_STATE_STARTED
            val prev = byPkg[pkg] ?: false
            byPkg[pkg] = prev || isPlaying
        }

        return byPkg.entries
            .sortedByDescending { it.value }
            .map { DaemonProtocol.QuickSessionDto(packageName = it.key, playing = it.value) }
    }

    @Suppress("DEPRECATION")
    private fun findTopForegroundPackage(launchable: Set<String>): String? {
        val am = activityManager ?: return null
        val tasks = runCatching { am.getRunningTasks(6) }.getOrNull().orEmpty()
        for (task in tasks) {
            val pkg = task.topActivity?.packageName?.trim().orEmpty()
            if (pkg.isEmpty() || pkg == ownPackageName || pkg == "com.android.systemui") continue
            if (pkg !in launchable) continue
            return pkg
        }
        return null
    }

    private fun resolveBestPackageForUid(uid: Int, launchable: Set<String>): String? {
        val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull().orEmpty()
        if (pkgs.isEmpty()) return null
        return pkgs.firstOrNull { it in launchable } ?: pkgs.firstOrNull()
    }

    private fun queryLaunchablePackages(): Set<String> {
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

        val out = HashSet<String>(resolved.size)
        for (info in resolved) {
            info.activityInfo?.packageName?.let { out.add(it) }
        }
        return out
    }

    private companion object {
        const val PLAYER_STATE_STARTED = 2
        val MEDIA_USAGES = setOf(
            AudioAttributes.USAGE_UNKNOWN,
            AudioAttributes.USAGE_MEDIA,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
            AudioAttributes.USAGE_ASSISTANT,
            AudioAttributes.USAGE_GAME
        )
    }
}
