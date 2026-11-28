package com.separatesound.daemon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAppRankerTest {
    @Test
    fun prioritizesPlayingThenAudioSessionThenForegroundThenRecent() {
        val ranked = QuickAppRanker.buildCandidates(
            sessions = listOf(
                DaemonProtocol.QuickSessionDto("com.spotify.music", playing = true),
                DaemonProtocol.QuickSessionDto("com.google.android.youtube", playing = false)
            ),
            foregroundPackage = "com.zhiliaoapp.musically",
            selectedPackage = "org.telegram.messenger",
            recentPackages = listOf(
                "com.google.android.youtube",
                "com.android.chrome",
                "org.telegram.messenger"
            ),
            excludedPackage = "com.separatesound",
            maxCount = 5
        )

        assertEquals(
            listOf(
                "com.spotify.music",
                "com.google.android.youtube",
                "com.zhiliaoapp.musically",
                "org.telegram.messenger",
                "com.android.chrome"
            ),
            ranked.map { it.packageName }
        )
        assertTrue(ranked[0].isPlayingAudio)
        assertFalse(ranked[1].isPlayingAudio)
        assertTrue(ranked[1].isAudioSession)
        assertTrue(ranked[1].isRecent)
        assertTrue(ranked[2].isForeground)
    }

    @Test
    fun excludesSelfAndDeduplicatesAcrossSignals() {
        val ranked = QuickAppRanker.buildCandidates(
            sessions = listOf(
                DaemonProtocol.QuickSessionDto("com.separatesound", playing = true),
                DaemonProtocol.QuickSessionDto("com.example.game", playing = true)
            ),
            foregroundPackage = "com.example.game",
            selectedPackage = "com.example.game",
            recentPackages = listOf("com.example.game", "com.separatesound"),
            excludedPackage = "com.separatesound",
            maxCount = 6
        )

        assertEquals(1, ranked.size)
        assertEquals("com.example.game", ranked[0].packageName)
        assertTrue(ranked[0].isPlayingAudio)
        assertTrue(ranked[0].isForeground)
        assertTrue(ranked[0].isRecent)
    }
}
