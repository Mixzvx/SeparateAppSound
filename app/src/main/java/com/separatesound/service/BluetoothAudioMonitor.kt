package com.separatesound.service

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import com.separatesound.data.ExternalDeviceSummary
import com.separatesound.data.ExternalOutputMode
import com.separatesound.data.ExternalSinkKind
import com.separatesound.data.MicDeviceInfo
import com.separatesound.data.OutputSnapshot

class BluetoothAudioMonitor(
    private val audioManager: AudioManager,
    private val handler: Handler,
    private val onDevicesChanged: () -> Unit
) {
    private var registered = false

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            onDevicesChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            onDevicesChanged()
        }
    }

    fun start() {
        if (registered) return
        registered = true
        audioManager.registerAudioDeviceCallback(callback, handler)
        onDevicesChanged()
    }

    fun stop() {
        if (!registered) return
        registered = false
        audioManager.unregisterAudioDeviceCallback(callback)
    }

    companion object {
        internal data class RawInputDescriptor(
            val deviceType: Int,
            val address: String,
            val rawName: String?
        )

        private val HAL_PREFIX_REGEX = Regex(
            "^(?:dontapplycevolume|applycevolume|cevolume)[\\s:_-]*",
            RegexOption.IGNORE_CASE
        )

        private val RAW_KERNEL_NAMES = setOf(
            "h2w",
            "bt_a2dp",
            "bt_a2dp_out",
            "bt_a2dp_speaker",
            "bt_a2dp_headphones",
            "bt_sco",
            "bt_sco_hs",
            "ble_headset",
            "ble_speaker",
            "wired_headset",
            "wired_headphones",
            "usb_headset",
            "usb_device",
            "line_out",
            "built_in_mic",
            "built_in_back_mic",
            "back_mic",
            "android",
            "null",
            "unknown"
        )

        fun sanitizeDeviceName(
            rawName: String?,
            fallbackLabel: String,
            deviceModel: String? = runCatching { Build.MODEL }.getOrNull()
        ): String {
            var cleaned = rawName.orEmpty().trim()
            while (true) {
                val next = HAL_PREFIX_REGEX.replaceFirst(cleaned, "").trim()
                if (next == cleaned) break
                cleaned = next
            }
            cleaned = cleaned.replace(Regex("\\s+"), " ").trim()
            if (cleaned.isEmpty()) return fallbackLabel

            val lowered = cleaned.lowercase()
            if (lowered in RAW_KERNEL_NAMES) return fallbackLabel

            val model = deviceModel?.trim().orEmpty()
            if (model.isNotEmpty() && lowered == model.lowercase()) return fallbackLabel

            return cleaned
        }

        fun scanOutputs(audioManager: AudioManager, mode: ExternalOutputMode): OutputSnapshot {
            return evaluateConnectedSinks(scanAllExternalSinks(audioManager), mode)
        }

        fun scanInputMics(audioManager: AudioManager): List<MicDeviceInfo> {
            val descriptors = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
                .filter { it.isSource }
                .map { dev ->
                    RawInputDescriptor(
                        deviceType = dev.type,
                        address = runCatching { dev.address }.getOrNull().orEmpty(),
                        rawName = dev.productName?.toString()
                    )
                }
            return buildMicDevices(descriptors)
        }

        internal fun buildMicDevices(
            descriptors: List<RawInputDescriptor>,
            deviceModel: String? = runCatching { Build.MODEL }.getOrNull()
        ): List<MicDeviceInfo> {
            val builtInCount = descriptors.count { it.deviceType == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            val result = ArrayList<MicDeviceInfo>(descriptors.size)
            val seen = HashSet<String>()
            for (desc in descriptors) {
                val classified = classifyInputMic(desc.deviceType, desc.address, builtInCount) ?: continue
                val key = "${desc.deviceType}|${desc.address}"
                if (!seen.add(key)) continue
                val (isBuiltIn, fallbackName, typeLabel) = classified
                val name = if (isBuiltIn) {
                    fallbackName
                } else {
                    sanitizeDeviceName(desc.rawName, fallbackName, deviceModel)
                }
                result.add(
                    MicDeviceInfo(
                        key = key,
                        name = name,
                        typeLabel = typeLabel,
                        deviceType = desc.deviceType,
                        address = desc.address,
                        isBuiltIn = isBuiltIn
                    )
                )
            }
            // Show built-in phone mics first, then external mics
            return result.sortedWith(compareByDescending<MicDeviceInfo> { it.isBuiltIn }.thenBy { it.name.lowercase() })
        }

        private fun classifyInputMic(
            type: Int,
            address: String,
            builtInCount: Int
        ): Triple<Boolean, String, String>? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> {
                val locLabel = when (address.trim().lowercase()) {
                    "bottom", "main" -> if (builtInCount > 1) "Phone Mic (Bottom)" else "Phone Mic"
                    "back", "rear" -> "Phone Mic (Back)"
                    "top", "front" -> "Phone Mic (Top)"
                    "" -> "Phone Mic"
                    else -> "Phone Mic (${address.trim()})"
                }
                Triple(true, locLabel, "Built-in")
            }
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> Triple(false, "Wired Headset Mic", "Wired")
            AudioDeviceInfo.TYPE_USB_HEADSET -> Triple(false, "USB Headset Mic", "USB")
            AudioDeviceInfo.TYPE_USB_DEVICE -> Triple(false, "USB Audio Mic", "USB")
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> Triple(false, "Bluetooth Mic", "Bluetooth")
            AudioDeviceInfo.TYPE_BLE_HEADSET -> Triple(false, "Bluetooth LE Mic", "Bluetooth LE")
            AudioDeviceInfo.TYPE_HEARING_AID -> Triple(false, "Hearing Aid Mic", "Hearing Aid")
            AudioDeviceInfo.TYPE_LINE_ANALOG -> Triple(false, "AUX Mic", "AUX")
            else -> null
        }

        fun scanAllExternalSinks(audioManager: AudioManager): List<ExternalDeviceSummary> {
            val result = ArrayList<ExternalDeviceSummary>()
            val seen = HashSet<String>()
            for (device in audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (!device.isSink) continue
                val classified = classifyDeviceType(device.type) ?: continue
                val name = sanitizeDeviceName(
                    rawName = device.productName?.toString(),
                    fallbackLabel = classified.second
                )
                val addr = runCatching { device.address }.getOrNull().orEmpty()
                val key = "${classified.first}|${device.type}|$name|$addr"
                if (seen.add(key)) {
                    result.add(
                        ExternalDeviceSummary(
                            name = name,
                            typeLabel = classified.second,
                            kind = classified.first,
                            deviceType = device.type,
                            address = addr
                        )
                    )
                }
            }
            return result
        }

        fun evaluateConnectedSinks(
            sinks: List<ExternalDeviceSummary>,
            mode: ExternalOutputMode
        ): OutputSnapshot {
            val bluetooth = sinks.filter { it.kind == ExternalSinkKind.BLUETOOTH }
            val wired = sinks.filter { it.kind == ExternalSinkKind.WIRED }

            return when (mode) {
                ExternalOutputMode.BLUETOOTH_ONLY -> {
                    if (wired.isNotEmpty()) {
                        OutputSnapshot(
                            activeTargets = emptyList(),
                            pausedForWiredPrivacy = bluetooth.isNotEmpty()
                        )
                    } else {
                        OutputSnapshot(
                            activeTargets = bluetooth,
                            pausedForWiredPrivacy = false
                        )
                    }
                }

                ExternalOutputMode.ALL_EXTERNAL -> {
                    // Android routes default media to wired/USB ahead of Bluetooth when both connect.
                    OutputSnapshot(
                        activeTargets = wired + bluetooth,
                        pausedForWiredPrivacy = false
                    )
                }
            }
        }

        private fun classifyDeviceType(type: Int): Pair<ExternalSinkKind, String>? = when (type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> ExternalSinkKind.BLUETOOTH to "Bluetooth Audio"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> ExternalSinkKind.BLUETOOTH to "Bluetooth LE"
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> ExternalSinkKind.BLUETOOTH to "Bluetooth Speaker"
            AudioDeviceInfo.TYPE_HEARING_AID -> ExternalSinkKind.BLUETOOTH to "Hearing Aid"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> ExternalSinkKind.WIRED to "Wired Headset"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> ExternalSinkKind.WIRED to "Wired Headphones"
            AudioDeviceInfo.TYPE_USB_HEADSET -> ExternalSinkKind.WIRED to "USB Headset"
            AudioDeviceInfo.TYPE_USB_DEVICE -> ExternalSinkKind.WIRED to "USB Audio"
            AudioDeviceInfo.TYPE_LINE_ANALOG -> ExternalSinkKind.WIRED to "AUX Audio"
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> ExternalSinkKind.WIRED to "Digital Audio"
            else -> null
        }
    }
}
