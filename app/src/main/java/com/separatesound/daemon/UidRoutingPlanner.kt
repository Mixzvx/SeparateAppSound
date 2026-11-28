package com.separatesound.daemon

/**
 * Computes speaker-routed target UID batches for [AudioPolicyController].
 *
 * Uses smart priority tiers inside Android's 1000-UID limit (50 mixes x 20 UIDs):
 * - Excludes packages with no executable code (`hasCode == false`) or pure RRO overlays
 *   while preserving any UID shared with a code-bearing package.
 * - Tier 1 prioritizes user-installed apps, launchable apps, and active RAM processes.
 * - Tier 2 fills remaining capacity with other code-bearing system packages.
 */
object UidRoutingPlanner {
    const val FIRST_APPLICATION_UID = 10_000
    const val PER_USER_RANGE = 100_000
    const val MAX_UIDS_PER_MIX = 20
    const val MAX_MIXES_PER_POLICY = 50
    const val MAX_TOTAL_UIDS = MAX_UIDS_PER_MIX * MAX_MIXES_PER_POLICY

    data class AppUidInfo(
        val uid: Int,
        val packageName: String,
        val isSystemApp: Boolean,
        val hasCode: Boolean = true,
        val isResourceOverlay: Boolean = false,
        val isLaunchable: Boolean = false,
        val isRunning: Boolean = false
    )

    private class UidAggregate(
        var isExcluded: Boolean = false,
        var hasExecutableCode: Boolean = false,
        var isUserApp: Boolean = false,
        var isActiveOrLaunchable: Boolean = false
    )

    fun isApplicationUid(uid: Int): Boolean {
        return uid > 0 && (uid % PER_USER_RANGE) >= FIRST_APPLICATION_UID
    }

    private fun resolveSeedSets(
        installedApps: Collection<AppUidInfo>,
        seedUids: IntArray
    ): Pair<Set<Int>, Set<String>> {
        val uidSet = HashSet<Int>(seedUids.size)
        for (uid in seedUids) {
            if (uid > 0) uidSet.add(uid)
        }
        val pkgSet = HashSet<String>()
        for (app in installedApps) {
            if (app.uid in uidSet && app.packageName.isNotEmpty()) {
                pkgSet.add(app.packageName)
            }
        }
        return uidSet to pkgSet
    }

    /**
     * Collects all valid application UIDs matching the selected [seedUids] across user/work/clone
     * profiles, falling back to any valid seed UIDs directly when package metadata is absent.
     */
    fun selectMatchingPackageUids(
        installedApps: Collection<AppUidInfo>,
        seedUids: IntArray,
        maxTotalUids: Int = MAX_TOTAL_UIDS
    ): IntArray {
        if (maxTotalUids <= 0 || seedUids.isEmpty()) return IntArray(0)
        val (seedSet, seedPackages) = resolveSeedSets(installedApps, seedUids)
        val ordered = LinkedHashSet<Int>(seedSet.size)
        for (uid in seedUids) {
            if (isApplicationUid(uid)) ordered.add(uid)
        }
        for (app in installedApps) {
            if (!isApplicationUid(app.uid)) continue
            if (app.uid in seedSet || app.packageName in seedPackages) {
                ordered.add(app.uid)
            }
        }
        return ordered.take(maxTotalUids).toIntArray()
    }

    /**
     * Collects unique application UIDs to route to the phone speaker, prioritizing:
     * 1) non-system user-installed apps,
     * 2) launchable or currently running system apps (e.g. Chrome, TTS, MediaProvider),
     * 3) remaining code-bearing system packages,
     * while excluding overlays without executable code and selected external-output UIDs.
     */
    fun selectTargetUids(
        installedApps: Collection<AppUidInfo>,
        excludedUids: IntArray,
        maxTotalUids: Int = MAX_TOTAL_UIDS
    ): IntArray {
        if (maxTotalUids <= 0 || installedApps.isEmpty()) return IntArray(0)

        val (excludedUidSet, excludedPackages) = resolveSeedSets(installedApps, excludedUids)

        val groups = LinkedHashMap<Int, UidAggregate>(installedApps.size)
        for (app in installedApps) {
            if (!isApplicationUid(app.uid)) continue
            val agg = groups.getOrPut(app.uid) { UidAggregate() }
            if (app.uid in excludedUidSet || app.packageName in excludedPackages) {
                agg.isExcluded = true
            }
            if (app.hasCode && !app.isResourceOverlay) {
                agg.hasExecutableCode = true
            }
            if (!app.isSystemApp) {
                agg.isUserApp = true
            }
            if (app.isLaunchable || app.isRunning) {
                agg.isActiveOrLaunchable = true
            }
        }

        val userApps = ArrayList<Int>(groups.size)
        val activeSystem = ArrayList<Int>(groups.size)
        val otherSystem = ArrayList<Int>(groups.size)
        for ((uid, agg) in groups) {
            if (agg.isExcluded || !agg.hasExecutableCode) continue
            when {
                agg.isUserApp -> userApps.add(uid)
                agg.isActiveOrLaunchable -> activeSystem.add(uid)
                else -> otherSystem.add(uid)
            }
        }

        val limit = minOf(maxTotalUids, userApps.size + activeSystem.size + otherSystem.size)
        val result = IntArray(limit)
        var outIdx = 0
        for (bucket in arrayOf(userApps, activeSystem, otherSystem)) {
            for (uid in bucket) {
                if (outIdx >= limit) return result
                result[outIdx++] = uid
            }
        }
        return result
    }

    fun chunkUids(
        uids: IntArray,
        chunkSize: Int = MAX_UIDS_PER_MIX,
        maxChunks: Int = MAX_MIXES_PER_POLICY
    ): List<IntArray> {
        if (uids.isEmpty() || chunkSize <= 0 || maxChunks <= 0) return emptyList()

        val limit = minOf(uids.size, chunkSize * maxChunks)
        val chunks = ArrayList<IntArray>((limit + chunkSize - 1) / chunkSize)
        var index = 0
        while (index < limit) {
            val end = minOf(limit, index + chunkSize)
            chunks.add(uids.copyOfRange(index, end))
            index = end
        }
        return chunks
    }
}
