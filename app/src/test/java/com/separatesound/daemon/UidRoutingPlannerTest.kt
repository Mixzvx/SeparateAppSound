package com.separatesound.daemon

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidRoutingPlannerTest {
    @Test
    fun excludesNoCodePackagesAndOverlaysUnlessSharedWithCodePackage() {
        val apps = listOf(
            // Pure overlay with no code -> excluded
            UidRoutingPlanner.AppUidInfo(
                uid = 10_210,
                packageName = "com.miui.theme.overlay",
                isSystemApp = true,
                hasCode = false,
                isResourceOverlay = true
            ),
            // Resource overlay sharing UID 10_220 with a code-bearing package -> kept
            UidRoutingPlanner.AppUidInfo(
                uid = 10_220,
                packageName = "com.vendor.overlay",
                isSystemApp = true,
                hasCode = false,
                isResourceOverlay = true
            ),
            UidRoutingPlanner.AppUidInfo(
                uid = 10_220,
                packageName = "com.vendor.mediaplayer",
                isSystemApp = true,
                hasCode = true,
                isResourceOverlay = false,
                isLaunchable = true
            ),
            // Flagged overlay even if hasCode set -> excluded
            UidRoutingPlanner.AppUidInfo(
                uid = 10_230,
                packageName = "com.android.systemui.rro",
                isSystemApp = true,
                hasCode = true,
                isResourceOverlay = true
            )
        )

        val result = UidRoutingPlanner.selectTargetUids(apps, IntArray(0))
        assertArrayEquals(intArrayOf(10_220), result)
    }

    @Test
    fun excludesSelectedPackagesAcrossProfilesAndCoreUids() {
        val apps = listOf(
            UidRoutingPlanner.AppUidInfo(uid = 1000, packageName = "android", isSystemApp = true),
            UidRoutingPlanner.AppUidInfo(uid = 2000, packageName = "com.android.shell", isSystemApp = true),
            UidRoutingPlanner.AppUidInfo(uid = 10_200, packageName = "com.android.chrome", isSystemApp = true, isLaunchable = true),
            UidRoutingPlanner.AppUidInfo(uid = 10_239, packageName = "com.spotify.music", isSystemApp = false, isLaunchable = true),
            UidRoutingPlanner.AppUidInfo(uid = 1010_239, packageName = "com.spotify.music", isSystemApp = false, isLaunchable = true),
            UidRoutingPlanner.AppUidInfo(uid = 10_475, packageName = "com.facebook.katana", isSystemApp = false, isLaunchable = true),
            UidRoutingPlanner.AppUidInfo(uid = 99910_475, packageName = "com.facebook.katana", isSystemApp = false, isLaunchable = true)
        )

        val result = UidRoutingPlanner.selectTargetUids(apps, intArrayOf(10_239))
        assertArrayEquals(intArrayOf(10_475, 99910_475, 10_200), result)
    }

    @Test
    fun prioritizesUserLaunchableAndRunningAppsBeforeIdleSystemPackages() {
        val apps = listOf(
            UidRoutingPlanner.AppUidInfo(uid = 11_001, packageName = "sys.idle.bg", isSystemApp = true, isLaunchable = false, isRunning = false),
            UidRoutingPlanner.AppUidInfo(uid = 11_002, packageName = "sys.running.tts", isSystemApp = true, isLaunchable = false, isRunning = true),
            UidRoutingPlanner.AppUidInfo(uid = 11_003, packageName = "sys.launchable.chrome", isSystemApp = true, isLaunchable = true, isRunning = false),
            UidRoutingPlanner.AppUidInfo(uid = 12_001, packageName = "user.app", isSystemApp = false, isLaunchable = true, isRunning = false)
        )

        val capped = UidRoutingPlanner.selectTargetUids(apps, intArrayOf(), maxTotalUids = 3)
        // User app comes first, then running TTS & launchable Chrome ahead of idle system package
        assertArrayEquals(intArrayOf(12_001, 11_002, 11_003), capped)
    }

    @Test
    fun chunksUidsAtMaxMixSizeAndCapsMixCount() {
        val uids = IntArray(45) { 10_000 + it }
        val chunks = UidRoutingPlanner.chunkUids(uids, chunkSize = 20, maxChunks = 50)

        assertEquals(3, chunks.size)
        assertEquals(20, chunks[0].size)
        assertEquals(20, chunks[1].size)
        assertEquals(5, chunks[2].size)

        val capped = UidRoutingPlanner.chunkUids(IntArray(1500) { 10_000 + it })
        assertEquals(UidRoutingPlanner.MAX_MIXES_PER_POLICY, capped.size)
        assertTrue(capped.all { it.size == UidRoutingPlanner.MAX_UIDS_PER_MIX })
    }

    @Test
    fun recognizesMultiUserApplicationUidsOnly() {
        assertFalse(UidRoutingPlanner.isApplicationUid(0))
        assertFalse(UidRoutingPlanner.isApplicationUid(1000))
        assertFalse(UidRoutingPlanner.isApplicationUid(2000))
        assertFalse(UidRoutingPlanner.isApplicationUid(100_000))
        assertFalse(UidRoutingPlanner.isApplicationUid(101_000))
        assertTrue(UidRoutingPlanner.isApplicationUid(10_000))
        assertTrue(UidRoutingPlanner.isApplicationUid(10_239))
        assertTrue(UidRoutingPlanner.isApplicationUid(10_010_239))
        assertTrue(UidRoutingPlanner.isApplicationUid(99_910_475))
    }

    @Test
    fun selectsAllMatchingProfileUidsForPhoneDefaultMode() {
        val apps = listOf(
            UidRoutingPlanner.AppUidInfo(uid = 1000, packageName = "android", isSystemApp = true),
            UidRoutingPlanner.AppUidInfo(uid = 10_239, packageName = "com.google.android.youtube", isSystemApp = false),
            UidRoutingPlanner.AppUidInfo(uid = 99_910_239, packageName = "com.google.android.youtube", isSystemApp = false),
            UidRoutingPlanner.AppUidInfo(uid = 10_342, packageName = "com.exteragram.messenger", isSystemApp = false)
        )

        val matched = UidRoutingPlanner.selectMatchingPackageUids(apps, intArrayOf(10_239))
        assertArrayEquals(intArrayOf(10_239, 99_910_239), matched)

        // Falls back to valid app seed UID directly when package list doesn't contain it
        val fallback = UidRoutingPlanner.selectMatchingPackageUids(emptyList(), intArrayOf(10_555, 1000))
        assertArrayEquals(intArrayOf(10_555), fallback)
    }

    @Test
    fun resolvesPreferredMixSampleRateAcrossDevices() {
        assertEquals(48_000, AudioPolicyController.resolvePreferredMixSampleRate(null))
        assertEquals(48_000, AudioPolicyController.resolvePreferredMixSampleRate(intArrayOf()))
        assertEquals(48_000, AudioPolicyController.resolvePreferredMixSampleRate(intArrayOf(44_100, 48_000)))
        assertEquals(44_100, AudioPolicyController.resolvePreferredMixSampleRate(intArrayOf(44_100)))
        assertEquals(96_000, AudioPolicyController.resolvePreferredMixSampleRate(intArrayOf(96_000)))
    }
}
