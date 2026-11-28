package com.separatesound.daemon

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaemonProtocolTest {
    @Test
    fun startAndUpdateCommandsRoundtripUids() {
        val startJson = JSONObject(DaemonProtocol.startCommand(intArrayOf(10234, 10299)))
        assertEquals(DaemonProtocol.CMD_START, startJson.getString("cmd"))
        assertArrayEquals(intArrayOf(10234, 10299), DaemonProtocol.parseUids(startJson))

        val updateJson = JSONObject(DaemonProtocol.updateUidsCommand(intArrayOf(10555)))
        assertEquals(DaemonProtocol.CMD_UPDATE_UIDS, updateJson.getString("cmd"))
        assertArrayEquals(intArrayOf(10555), DaemonProtocol.parseUids(updateJson))
    }

    @Test
    fun appliedEventSerializesRoutingAndFocusFlags() {
        val eventJson = JSONObject(
            DaemonProtocol.appliedEvent(
                uids = intArrayOf(10234),
                active = true,
                multiFocus = true,
                speakerName = "Phone Speaker"
            )
        )
        assertEquals(DaemonProtocol.EVENT_APPLIED, eventJson.getString("type"))
        assertTrue(eventJson.getBoolean("active"))
        assertTrue(eventJson.getBoolean("multiFocus"))
        assertEquals(false, eventJson.getBoolean("pausedForCall"))
        assertEquals("Phone Speaker", eventJson.getString("speaker"))
        assertArrayEquals(intArrayOf(10234), DaemonProtocol.parseUids(eventJson))

        val callPausedJson = JSONObject(
            DaemonProtocol.appliedEvent(
                uids = intArrayOf(10234),
                active = false,
                multiFocus = true,
                speakerName = "Phone Speaker",
                pausedForCall = true
            )
        )
        assertEquals(false, callPausedJson.getBoolean("active"))
        assertTrue(callPausedJson.getBoolean("pausedForCall"))
    }

    @Test
    fun volumeCommandsAndEventsRoundtrip() {
        val getJson = JSONObject(DaemonProtocol.getVolumesCommand(8, "AA:BB:CC"))
        assertEquals(DaemonProtocol.CMD_GET_VOLUMES, getJson.getString("cmd"))
        assertEquals(8, getJson.getInt("extType"))
        assertEquals("AA:BB:CC", getJson.getString("extAddr"))

        val setJson = JSONObject(DaemonProtocol.setVolumeCommand(2, "", 150, 8, "AA:BB:CC"))
        assertEquals(DaemonProtocol.CMD_SET_VOLUME, setJson.getString("cmd"))
        assertEquals(2, setJson.getInt("deviceType"))
        assertEquals(100, setJson.getInt("percent"))

        val evJson = JSONObject(
            DaemonProtocol.volumesEvent(
                speakerPercent = 45,
                externalPercent = 80,
                supported = true,
                speakerSupported = true,
                externalSupported = true
            )
        )
        assertEquals(DaemonProtocol.EVENT_VOLUMES, evJson.getString("type"))
        assertEquals(45, evJson.getInt("speakerPercent"))
        assertEquals(80, evJson.getInt("externalPercent"))
        assertTrue(evJson.getBoolean("supported"))
        assertTrue(evJson.getBoolean("speakerSupported"))
        assertTrue(evJson.getBoolean("externalSupported"))

        val quickCmd = JSONObject(DaemonProtocol.getQuickAppsCommand())
        assertEquals(DaemonProtocol.CMD_GET_QUICK_APPS, quickCmd.getString("cmd"))
        val quickEv = JSONObject(
            DaemonProtocol.quickAppsEvent(
                foregroundPackage = "com.google.android.youtube",
                sessions = listOf(DaemonProtocol.QuickSessionDto("com.spotify.music", true))
            )
        )
        assertEquals(DaemonProtocol.EVENT_QUICK_APPS, quickEv.getString("type"))
        assertEquals("com.google.android.youtube", quickEv.getString("foreground"))
        assertEquals("com.spotify.music", quickEv.getJSONArray("sessions").getJSONObject(0).getString("pkg"))
        assertTrue(quickEv.getJSONArray("sessions").getJSONObject(0).getBoolean("playing"))

        // Xiaomi 0..150 scale and AOSP 0..15 scale mapping check
        assertEquals(75, DeviceVolumeController.percentToIndex(50, 0, 150))
        assertEquals(50, DeviceVolumeController.indexToPercent(75, 0, 150))
        assertEquals(0, DeviceVolumeController.percentToIndex(-10, 0, 15))
        assertEquals(15, DeviceVolumeController.percentToIndex(120, 0, 15))
    }

    @Test
    fun parseUidsHandlesMissingFieldGracefully() {
        val empty = JSONObject(DaemonProtocol.stopCommand())
        assertEquals(DaemonProtocol.CMD_STOP, empty.getString("cmd"))
        assertArrayEquals(IntArray(0), DaemonProtocol.parseUids(empty))
        assertEquals(DaemonProtocol.DIRECTION_EXTERNAL_DEFAULT, DaemonProtocol.parseDirection(empty))
        assertEquals(0, DaemonProtocol.parseExtDeviceType(empty))
        assertEquals("", DaemonProtocol.parseExtAddress(empty))
        assertTrue(DaemonProtocol.parseRouteAlertsToPhone(empty))
    }

    @Test
    fun phoneDefaultCommandAndAppliedEventRoundtrip() {
        val startJson = JSONObject(
            DaemonProtocol.startCommand(
                uids = intArrayOf(10239),
                direction = DaemonProtocol.DIRECTION_PHONE_DEFAULT,
                extDeviceType = 8,
                extAddress = "41:42:A9:B3:B2:7F",
                routeAlertsToPhone = false
            )
        )
        assertEquals(DaemonProtocol.CMD_START, startJson.getString("cmd"))
        assertEquals(DaemonProtocol.DIRECTION_PHONE_DEFAULT, DaemonProtocol.parseDirection(startJson))
        assertEquals(8, DaemonProtocol.parseExtDeviceType(startJson))
        assertEquals("41:42:A9:B3:B2:7F", DaemonProtocol.parseExtAddress(startJson))
        assertEquals(false, DaemonProtocol.parseRouteAlertsToPhone(startJson))

        val appliedJson = JSONObject(
            DaemonProtocol.appliedEvent(
                uids = intArrayOf(10239),
                active = true,
                multiFocus = false,
                speakerName = "Built-in Speaker",
                direction = DaemonProtocol.DIRECTION_PHONE_DEFAULT
            )
        )
        assertEquals(DaemonProtocol.DIRECTION_PHONE_DEFAULT, DaemonProtocol.parseDirection(appliedJson))
    }

    @Test
    fun micAndStopRoutingCommandsRoundtrip() {
        val stopRoutingJson = JSONObject(DaemonProtocol.stopRoutingCommand())
        assertEquals(DaemonProtocol.CMD_STOP_ROUTING, stopRoutingJson.getString("cmd"))

        val setMicJson = JSONObject(
            DaemonProtocol.setMicCommand(
                micKey = "15|back",
                deviceType = 15,
                address = "back",
                scope = DaemonProtocol.MIC_SCOPE_MEDIA_ONLY
            )
        )
        assertEquals(DaemonProtocol.CMD_SET_MIC, setMicJson.getString("cmd"))
        assertEquals("15|back", DaemonProtocol.parseMicKey(setMicJson))
        assertEquals(15, DaemonProtocol.parseMicDeviceType(setMicJson))
        assertEquals("back", DaemonProtocol.parseMicAddress(setMicJson))
        assertEquals(DaemonProtocol.MIC_SCOPE_MEDIA_ONLY, DaemonProtocol.parseMicScope(setMicJson))

        val clearMicJson = JSONObject(
            DaemonProtocol.setMicCommand(
                micKey = null,
                deviceType = 0,
                address = "",
                scope = DaemonProtocol.MIC_SCOPE_ALL
            )
        )
        assertEquals(null, DaemonProtocol.parseMicKey(clearMicJson))
        assertEquals(DaemonProtocol.MIC_SCOPE_ALL, DaemonProtocol.parseMicScope(clearMicJson))

        val micEvJson = JSONObject(
            DaemonProtocol.micAppliedEvent(
                active = true,
                micKey = "15|back",
                label = "Phone Mic (Back)",
                scope = DaemonProtocol.MIC_SCOPE_MEDIA_ONLY
            )
        )
        assertEquals(DaemonProtocol.EVENT_MIC_APPLIED, micEvJson.getString("type"))
        assertTrue(micEvJson.getBoolean("active"))
        assertEquals("15|back", micEvJson.getString("micKey"))
        assertEquals("Phone Mic (Back)", micEvJson.getString("label"))
        assertEquals(DaemonProtocol.MIC_SCOPE_MEDIA_ONLY, micEvJson.getString("micScope"))
    }
}
