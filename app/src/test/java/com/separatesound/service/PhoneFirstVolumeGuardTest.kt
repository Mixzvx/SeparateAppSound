package com.separatesound.service

import com.separatesound.daemon.PerAppVolumeController
import com.separatesound.data.RoutingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneFirstVolumeGuardTest {
    @Test
    fun phoneFirstBlocksReadingActiveStreamAsExternalWhilePendingOrActive() {
        assertFalse(
            SeparateSoundService.shouldReadActiveStreamAsExternal(
                hasExternal = true,
                enabled = true,
                routingActive = false,
                direction = RoutingDirection.PHONE_DEFAULT
            )
        )
        assertFalse(
            SeparateSoundService.shouldReadActiveStreamAsExternal(
                hasExternal = true,
                enabled = false,
                routingActive = true,
                direction = RoutingDirection.PHONE_DEFAULT
            )
        )
        assertTrue(
            SeparateSoundService.shouldReadActiveStreamAsExternal(
                hasExternal = true,
                enabled = false,
                routingActive = false,
                direction = RoutingDirection.PHONE_DEFAULT
            )
        )
        assertTrue(
            SeparateSoundService.shouldReadActiveStreamAsExternal(
                hasExternal = true,
                enabled = true,
                routingActive = true,
                direction = RoutingDirection.EXTERNAL_DEFAULT
            )
        )
    }

    @Test
    fun directStreamFallbackBlockedInPhoneFirstOrWhileRoutingEnabled() {
        assertFalse(
            SeparateSoundService.shouldAllowDirectStreamFallback(
                isSpeaker = false,
                enabled = false,
                routingActive = false,
                direction = RoutingDirection.PHONE_DEFAULT
            )
        )
        assertFalse(
            SeparateSoundService.shouldAllowDirectStreamFallback(
                isSpeaker = false,
                enabled = true,
                routingActive = false,
                direction = RoutingDirection.EXTERNAL_DEFAULT
            )
        )
        assertFalse(
            SeparateSoundService.shouldAllowDirectStreamFallback(
                isSpeaker = true,
                enabled = false,
                routingActive = false,
                direction = RoutingDirection.EXTERNAL_DEFAULT
            )
        )
        assertTrue(
            SeparateSoundService.shouldAllowDirectStreamFallback(
                isSpeaker = false,
                enabled = false,
                routingActive = false,
                direction = RoutingDirection.EXTERNAL_DEFAULT
            )
        )
    }

    @Test
    fun volumeEventGuardDropsOutdatedRepliesDuringRapidTaps() {
        assertFalse(SeparateSoundService.shouldApplyVolumeEvent(eventSeq = 1L, latestLocalSeq = 3L, lastAckedSeq = 0L))
        assertFalse(SeparateSoundService.shouldApplyVolumeEvent(eventSeq = 0L, latestLocalSeq = 3L, lastAckedSeq = 1L))
        assertTrue(SeparateSoundService.shouldApplyVolumeEvent(eventSeq = 3L, latestLocalSeq = 3L, lastAckedSeq = 1L))
        assertTrue(SeparateSoundService.shouldApplyVolumeEvent(eventSeq = 0L, latestLocalSeq = 3L, lastAckedSeq = 3L))
    }

    @Test
    fun perAppVolumeCurveMapsZeroFullAndMidSmoothly() {
        assertEquals(0f, PerAppVolumeController.percentToPlaybackGain(0), 0.0001f)
        assertEquals(0.25f, PerAppVolumeController.percentToPlaybackGain(50), 0.0001f)
        assertEquals(1f, PerAppVolumeController.percentToPlaybackGain(100), 0.0001f)
    }
}
