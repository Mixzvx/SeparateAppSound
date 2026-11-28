package com.separatesound.service

import com.separatesound.data.NotificationCapabilities
import com.separatesound.data.NotificationDisplayMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationModeTest {

    @Test
    fun standardOnlyRomExposesNoEnhancedModesAndAlwaysResolvesStandard() {
        val caps = NotificationCapabilities(
            supportsLiveUpdate = false,
            liveUpdateGranted = false,
            supportsHyperIsland = false,
            hyperIslandProtocol = 0,
            hyperIslandGranted = false
        )
        assertFalse(caps.hasEnhancedModes)
        assertEquals(listOf(NotificationDisplayMode.STANDARD), caps.supportedModes())
        for (mode in NotificationDisplayMode.entries) {
            assertEquals(NotificationDisplayMode.STANDARD, caps.resolveEffectiveMode(mode))
        }
    }

    @Test
    fun android16NonXiaomiRomShowsAutoLiveAndStandard() {
        val caps = NotificationCapabilities(
            supportsLiveUpdate = true,
            liveUpdateGranted = true,
            supportsHyperIsland = false
        )
        assertTrue(caps.hasEnhancedModes)
        assertEquals(
            listOf(
                NotificationDisplayMode.AUTO,
                NotificationDisplayMode.LIVE_UPDATE,
                NotificationDisplayMode.STANDARD
            ),
            caps.supportedModes()
        )
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, caps.resolveEffectiveMode(NotificationDisplayMode.AUTO))
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, caps.resolveEffectiveMode(NotificationDisplayMode.LIVE_UPDATE))
        assertEquals(NotificationDisplayMode.STANDARD, caps.resolveEffectiveMode(NotificationDisplayMode.HYPER_ISLAND))
        assertEquals(NotificationDisplayMode.STANDARD, caps.resolveEffectiveMode(NotificationDisplayMode.STANDARD))
    }

    @Test
    fun hyperOs2And30RomShowsAutoIslandAndResolvesIslandWhenGranted() {
        val os2 = NotificationCapabilities(
            supportsLiveUpdate = false,
            supportsHyperIsland = true,
            hyperIslandProtocol = 2,
            hyperIslandGranted = true,
            systemBridgesLiveUpdates = false
        )
        assertEquals(NotificationDisplayMode.HYPER_ISLAND, os2.resolveEffectiveMode(NotificationDisplayMode.AUTO))
        assertEquals(NotificationDisplayMode.HYPER_ISLAND, os2.resolveEffectiveMode(NotificationDisplayMode.HYPER_ISLAND))
        assertEquals(NotificationDisplayMode.STANDARD, os2.resolveEffectiveMode(NotificationDisplayMode.LIVE_UPDATE))

        val os30WithLive = NotificationCapabilities(
            supportsLiveUpdate = true,
            liveUpdateGranted = true,
            supportsHyperIsland = true,
            hyperIslandProtocol = 3,
            hyperIslandGranted = true,
            systemBridgesLiveUpdates = false
        )
        assertEquals(NotificationDisplayMode.HYPER_ISLAND, os30WithLive.resolveEffectiveMode(NotificationDisplayMode.AUTO))
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, os30WithLive.resolveEffectiveMode(NotificationDisplayMode.LIVE_UPDATE))

        val os30FocusDenied = os30WithLive.copy(hyperIslandGranted = false)
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, os30FocusDenied.resolveEffectiveMode(NotificationDisplayMode.AUTO))
    }

    @Test
    fun hyperOs31PlusAndHyperOs4AutoPrefersSystemBridgedLiveUpdate() {
        val os31 = NotificationCapabilities(
            supportsLiveUpdate = true,
            liveUpdateGranted = true,
            supportsHyperIsland = true,
            hyperIslandProtocol = 3,
            hyperIslandGranted = true,
            systemBridgesLiveUpdates = true
        )
        assertEquals(
            listOf(
                NotificationDisplayMode.AUTO,
                NotificationDisplayMode.HYPER_ISLAND,
                NotificationDisplayMode.LIVE_UPDATE,
                NotificationDisplayMode.STANDARD
            ),
            os31.supportedModes()
        )
        assertEquals(NotificationDisplayMode.LIVE_UPDATE, os31.resolveEffectiveMode(NotificationDisplayMode.AUTO))
        assertEquals(NotificationDisplayMode.HYPER_ISLAND, os31.resolveEffectiveMode(NotificationDisplayMode.HYPER_ISLAND))
        assertEquals(NotificationDisplayMode.STANDARD, os31.resolveEffectiveMode(NotificationDisplayMode.STANDARD))
    }

    @Test
    fun parseHyperOsLiveBridgeSupportDetectsOs31AndFutureOs() {
        assertTrue(
            NotificationCapabilitiesHelper.parseHyperOsLiveBridgeSupport(
                osCode = 3,
                miOsName = "OS3.0",
                aiOsName = "OS3.1",
                incremental = "OS3.0.301.0.WOLTWXM",
                systemIncremental = "16OS3.1.260527.143013543.QCPEGL.S"
            )
        )
        assertTrue(
            NotificationCapabilitiesHelper.parseHyperOsLiveBridgeSupport(
                osCode = 3,
                miOsName = "OS3.0",
                aiOsName = "",
                incremental = "OS3.0.305.0.XYZ",
                systemIncremental = ""
            )
        )
        assertTrue(
            NotificationCapabilitiesHelper.parseHyperOsLiveBridgeSupport(
                osCode = 4,
                miOsName = "OS4.0",
                aiOsName = "",
                incremental = "OS4.0.1.0.ABC",
                systemIncremental = ""
            )
        )
        assertFalse(
            NotificationCapabilitiesHelper.parseHyperOsLiveBridgeSupport(
                osCode = 3,
                miOsName = "OS3.0",
                aiOsName = "",
                incremental = "OS3.0.12.0.WOLTWXM",
                systemIncremental = ""
            )
        )
        assertFalse(
            NotificationCapabilitiesHelper.parseHyperOsLiveBridgeSupport(
                osCode = 2,
                miOsName = "OS2.0",
                aiOsName = "",
                incremental = "OS2.0.200.0.XYZ",
                systemIncremental = ""
            )
        )
    }

    @Test
    fun shortPillTextCapsLengthAndFormatsVolumeOrRoutingState() {
        val activeWithVolume = HyperIslandPayloadBuilder.buildShortPillText(
            appLabel = "YouTube",
            externalName = "JL-892",
            routingActive = true,
            fallbackLabel = "Split Audio",
            volumeLabel = "Phone",
            volumePercent = 45
        )
        assertEquals("Phone 45%", activeWithVolume)
        assertTrue(activeWithVolume.length <= 22)

        val activeShort = HyperIslandPayloadBuilder.buildShortPillText(
            appLabel = "YouTube",
            externalName = "AirPods Pro",
            routingActive = true,
            fallbackLabel = "Split Audio"
        )
        assertEquals("YouTube → AirPods…", activeShort)
        assertTrue(activeShort.length <= 22)

        val idleWithApp = HyperIslandPayloadBuilder.buildShortPillText(
            appLabel = "YouTube Music Premium",
            externalName = "JL-892",
            routingActive = false,
            fallbackLabel = "Split Audio"
        )
        assertFalse(idleWithApp.contains("→"))
        assertTrue(idleWithApp.length <= 22)

        val idleNoApp = HyperIslandPayloadBuilder.buildShortPillText(
            appLabel = null,
            externalName = null,
            routingActive = false,
            fallbackLabel = "Split Audio"
        )
        assertEquals("Split Audio", idleNoApp)
    }

    @Test
    fun focusJsonGeneratesValidHyperIslandPayloadWithProgressBar() {
        val raw = HyperIslandPayloadBuilder.buildFocusJson(
            protocol = 3,
            title = "YouTube → JL-892",
            content = "App 70%  •  Phone 40%",
            pillText = "YouTube 70%",
            rightTitle = "JL-892",
            rightSubtitle = "Others → Speaker",
            actionKeys = listOf(
                "vol_down" to ("−10%" to 3),
                "vol_up" to ("+10%" to 3),
                "stop" to ("Stop" to 3)
            ),
            progressPercent = 70
        )
        val root = JSONObject(raw)
        assertTrue(root.getBoolean("isShowNotification"))
        val v2 = root.getJSONObject("param_v2")
        assertEquals(3, v2.getInt("protocol"))
        assertEquals("YouTube 70%", v2.getString("ticker"))

        val progressInfo = v2.getJSONObject("progressInfo")
        assertEquals(70, progressInfo.getInt("progress"))
        assertEquals("#00ACC1", progressInfo.getString("colorProgress"))

        val buttons = v2.getJSONArray("textButton")
        assertEquals(3, buttons.length())
        assertEquals("−10%", buttons.getJSONObject(0).getString("actionTitle"))
        assertEquals("+10%", buttons.getJSONObject(1).getString("actionTitle"))
        assertEquals("Stop", buttons.getJSONObject(2).getString("actionTitle"))
    }
}
