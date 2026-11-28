package com.separatesound.service

import com.separatesound.data.ExternalDeviceSummary
import com.separatesound.data.ExternalOutputMode
import com.separatesound.data.ExternalSinkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalOutputModeTest {
    private val btHeadset = ExternalDeviceSummary(
        name = "JL-892",
        typeLabel = "Bluetooth A2DP",
        kind = ExternalSinkKind.BLUETOOTH,
        deviceType = 8,
        address = "41:42:A9:B3:B2:7F"
    )

    private val usbHeadset = ExternalDeviceSummary(
        name = "USB-C DAC",
        typeLabel = "USB Headset",
        kind = ExternalSinkKind.WIRED,
        deviceType = 22,
        address = "card=1;device=0"
    )

    @Test
    fun bluetoothOnlyActivatesWhenOnlyBluetoothConnected() {
        val snap = BluetoothAudioMonitor.evaluateConnectedSinks(
            listOf(btHeadset),
            ExternalOutputMode.BLUETOOTH_ONLY
        )
        assertFalse(snap.pausedForWiredPrivacy)
        assertEquals(listOf(btHeadset), snap.activeTargets)
    }

    @Test
    fun bluetoothOnlyPausesForPrivacyWhenWiredOrUsbPlugsIn() {
        val withBoth = BluetoothAudioMonitor.evaluateConnectedSinks(
            listOf(btHeadset, usbHeadset),
            ExternalOutputMode.BLUETOOTH_ONLY
        )
        assertTrue(withBoth.pausedForWiredPrivacy)
        assertTrue(withBoth.activeTargets.isEmpty())

        val wiredAlone = BluetoothAudioMonitor.evaluateConnectedSinks(
            listOf(usbHeadset),
            ExternalOutputMode.BLUETOOTH_ONLY
        )
        assertFalse(wiredAlone.pausedForWiredPrivacy)
        assertTrue(wiredAlone.activeTargets.isEmpty())
    }

    @Test
    fun allExternalSupportsWiredAloneAndPrioritizesWiredOverBluetooth() {
        val wiredAlone = BluetoothAudioMonitor.evaluateConnectedSinks(
            listOf(usbHeadset),
            ExternalOutputMode.ALL_EXTERNAL
        )
        assertFalse(wiredAlone.pausedForWiredPrivacy)
        assertEquals(listOf(usbHeadset), wiredAlone.activeTargets)

        val both = BluetoothAudioMonitor.evaluateConnectedSinks(
            listOf(btHeadset, usbHeadset),
            ExternalOutputMode.ALL_EXTERNAL
        )
        assertFalse(both.pausedForWiredPrivacy)
        assertEquals(listOf(usbHeadset, btHeadset), both.activeTargets)
    }

    @Test
    fun sanitizeDeviceNameStripsVendorPrefixesAndRawKernelNames() {
        assertEquals(
            "JL-892",
            BluetoothAudioMonitor.sanitizeDeviceName("dontapplycevolumeJL-892", "Bluetooth Audio", "23049PCD8G")
        )
        assertEquals(
            "soundcore R50i NC",
            BluetoothAudioMonitor.sanitizeDeviceName("applycevolume: soundcore R50i NC", "Bluetooth Audio", "23049PCD8G")
        )
        assertEquals(
            "Wired Headset",
            BluetoothAudioMonitor.sanitizeDeviceName("h2w", "Wired Headset", "23049PCD8G")
        )
        assertEquals(
            "Bluetooth Audio",
            BluetoothAudioMonitor.sanitizeDeviceName("23049PCD8G", "Bluetooth Audio", "23049PCD8G")
        )
        assertEquals(
            "Bluetooth Audio",
            BluetoothAudioMonitor.sanitizeDeviceName("  ", "Bluetooth Audio", "23049PCD8G")
        )
    }

    @Test
    fun buildMicDevicesFiltersVirtualInputsAndLabelsBuiltInMics() {
        val descriptors = listOf(
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 18, address = "", rawName = "telephony"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 25, address = "0", rawName = "remote_submix"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 16, address = "", rawName = "fm"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 28, address = "", rawName = "echo_reference"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 15, address = "back", rawName = "23049PCD8G"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 15, address = "bottom", rawName = "23049PCD8G"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 15, address = "bottom", rawName = "23049PCD8G")
        )

        val mics = BluetoothAudioMonitor.buildMicDevices(descriptors, deviceModel = "23049PCD8G")
        assertEquals(2, mics.size)
        assertEquals("15|back", mics[0].key)
        assertEquals("Phone Mic (Back)", mics[0].name)
        assertTrue(mics[0].isBuiltIn)
        assertEquals("15|bottom", mics[1].key)
        assertEquals("Phone Mic (Bottom)", mics[1].name)
        assertTrue(mics[1].isBuiltIn)
    }

    @Test
    fun buildMicDevicesClassifiesExternalMicsAndOrdersBuiltInFirst() {
        val descriptors = listOf(
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 7, address = "41:42:A9:B3:B2:7F", rawName = "dontapplycevolumeJL-892"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 22, address = "card=1;device=0", rawName = "USB Mic Pro"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 3, address = "h2w", rawName = "h2w"),
            BluetoothAudioMonitor.Companion.RawInputDescriptor(deviceType = 15, address = "bottom", rawName = "Phone")
        )

        val mics = BluetoothAudioMonitor.buildMicDevices(descriptors, deviceModel = "23049PCD8G")
        assertEquals(4, mics.size)
        assertEquals("Phone Mic", mics[0].name)
        assertTrue(mics[0].isBuiltIn)
        assertEquals(listOf("JL-892", "USB Mic Pro", "Wired Headset Mic"), mics.drop(1).map { it.name })
        assertFalse(mics[1].isBuiltIn)
        assertEquals("7|41:42:A9:B3:B2:7F", mics[1].key)
    }
}
