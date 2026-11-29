package com.separatesound.data

import com.separatesound.daemon.QuickAppRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiAppRouteStateTest {
    private val spotify = AppEntry(packageName = "com.spotify.music", label = "Spotify", uid = 10101)
    private val youtube = AppEntry(packageName = "com.google.android.youtube", label = "YouTube", uid = 10102)
    private val telegram = AppEntry(packageName = "org.telegram.messenger", label = "Telegram", uid = 10103)

    @Test
    fun serviceStatusSelectedAppReturnsFirstSelectedApp() {
        assertNull(ServiceStatus().selectedApp)
        val status = ServiceStatus(selectedApps = listOf(spotify, youtube))
        assertEquals(spotify, status.selectedApp)
        assertEquals(2, status.selectedApps.size)
    }

    @Test
    fun formatSummaryLabelsHandleEmptySingleAndMultipleApps() {
        assertEquals("", emptyList<AppEntry>().formatSummaryLabel())
        assertEquals("", emptyList<AppEntry>().formatCompactSummaryLabel())

        assertEquals("Spotify", listOf(spotify).formatSummaryLabel())
        assertEquals("Spotify", listOf(spotify).formatCompactSummaryLabel())

        val twoApps = listOf(spotify, youtube)
        assertEquals("Spotify, YouTube", twoApps.formatSummaryLabel())
        assertEquals("Spotify +1", twoApps.formatCompactSummaryLabel())

        val threeApps = listOf(spotify, youtube, telegram)
        assertEquals("Spotify +2", threeApps.formatSummaryLabel())
        assertEquals("Spotify +2", threeApps.formatCompactSummaryLabel())
    }

    @Test
    fun quickRankerRetainsMultipleSelectedPackagesWithoutDuplicates() {
        val candidates = QuickAppRanker.buildCandidates(
            sessions = emptyList(),
            foregroundPackage = "org.telegram.messenger",
            selectedPackages = listOf("com.spotify.music", "com.google.android.youtube"),
            recentPackages = listOf("com.spotify.music", "org.mozilla.firefox")
        )
        val pkgNames = candidates.map { it.packageName }
        assertTrue(pkgNames.containsAll(listOf("com.spotify.music", "com.google.android.youtube")))
        assertEquals(pkgNames.distinct().size, pkgNames.size)
    }
}
