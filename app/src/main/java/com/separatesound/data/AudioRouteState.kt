package com.separatesound.data

enum class ExternalOutputMode {
    /** Splits on Bluetooth audio only; automatically pauses if wired/USB earphones are plugged in. */
    BLUETOOTH_ONLY,

    /** Splits across any connected external output: Bluetooth, wired AUX, or USB audio. */
    ALL_EXTERNAL
}

enum class ExternalSinkKind {
    BLUETOOTH,
    WIRED
}

data class AppEntry(
    val packageName: String,
    val label: String,
    val uid: Int
)

data class ExternalDeviceSummary(
    val name: String,
    val typeLabel: String,
    val kind: ExternalSinkKind,
    val deviceType: Int,
    val address: String = ""
)

data class OutputSnapshot(
    val activeTargets: List<ExternalDeviceSummary> = emptyList(),
    val pausedForWiredPrivacy: Boolean = false
)

data class QuickAppCandidate(
    val packageName: String,
    val isPlayingAudio: Boolean = false,
    val isAudioSession: Boolean = false,
    val isForeground: Boolean = false,
    val isRecent: Boolean = false
)

data class DeviceVolumeInfo(
    val speakerPercent: Int = 100,
    val externalPercent: Int = 100,
    val supported: Boolean = false,
    val speakerSupported: Boolean = false,
    val externalSupported: Boolean = false
)

enum class PrivilegeMode {
    AUTO,
    ROOT,
    SHIZUKU
}

enum class PrivilegeStatus {
    CHECKING,
    ROOT_READY,
    SHIZUKU_READY,
    SHIZUKU_PERMISSION_REQUIRED,
    SHIZUKU_NOT_RUNNING,
    SHIZUKU_NOT_INSTALLED,
    UNAVAILABLE
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class NotificationDisplayMode {
    AUTO,
    HYPER_ISLAND,
    LIVE_UPDATE,
    STANDARD
}

enum class RoutingDirection {
    /** Classic mode: external sink stays system default; non-selected apps isolate to speaker. */
    EXTERNAL_DEFAULT,

    /** Phone-normal mode: phone speaker stays system default (including volume keys); only selected app goes to external audio. */
    PHONE_DEFAULT
}

enum class MicScope {
    /** Applies preferred mic to recordings, camera, voice notes, and calls/VoIP. */
    ALL,

    /** Applies preferred mic to recordings, camera, and voice notes; leaves calls untouched. */
    MEDIA_ONLY
}

data class MicDeviceInfo(
    val key: String,
    val name: String,
    val typeLabel: String,
    val deviceType: Int,
    val address: String = "",
    val isBuiltIn: Boolean = true
)

enum class VolumeControlTarget {
    EXTERNAL_APP,
    PHONE_SPEAKER
}

data class NotificationCapabilities(
    val supportsLiveUpdate: Boolean = false,
    val liveUpdateGranted: Boolean = false,
    val supportsHyperIsland: Boolean = false,
    val hyperIslandProtocol: Int = 0,
    val hyperIslandGranted: Boolean = false,
    val systemBridgesLiveUpdates: Boolean = false
) {
    val hasEnhancedModes: Boolean
        get() = supportsLiveUpdate || supportsHyperIsland

    fun supportedModes(): List<NotificationDisplayMode> = buildList {
        if (hasEnhancedModes) add(NotificationDisplayMode.AUTO)
        if (supportsHyperIsland) add(NotificationDisplayMode.HYPER_ISLAND)
        if (supportsLiveUpdate) add(NotificationDisplayMode.LIVE_UPDATE)
        add(NotificationDisplayMode.STANDARD)
    }

    fun resolveEffectiveMode(mode: NotificationDisplayMode): NotificationDisplayMode = when (mode) {
        NotificationDisplayMode.AUTO -> when {
            supportsLiveUpdate && (!supportsHyperIsland || systemBridgesLiveUpdates) ->
                NotificationDisplayMode.LIVE_UPDATE
            supportsHyperIsland && hyperIslandGranted -> NotificationDisplayMode.HYPER_ISLAND
            supportsLiveUpdate -> NotificationDisplayMode.LIVE_UPDATE
            supportsHyperIsland -> NotificationDisplayMode.HYPER_ISLAND
            else -> NotificationDisplayMode.STANDARD
        }
        NotificationDisplayMode.HYPER_ISLAND ->
            if (supportsHyperIsland) NotificationDisplayMode.HYPER_ISLAND else NotificationDisplayMode.STANDARD
        NotificationDisplayMode.LIVE_UPDATE ->
            if (supportsLiveUpdate) NotificationDisplayMode.LIVE_UPDATE else NotificationDisplayMode.STANDARD
        NotificationDisplayMode.STANDARD -> NotificationDisplayMode.STANDARD
    }
}

data class ServiceStatus(
    val enabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val notificationMode: NotificationDisplayMode = NotificationDisplayMode.AUTO,
    val notificationVolumeTarget: VolumeControlTarget = VolumeControlTarget.EXTERNAL_APP,
    val useOwnAppNotificationIcon: Boolean = false,
    val notificationCapabilities: NotificationCapabilities = NotificationCapabilities(),
    val privilegeMode: PrivilegeMode = PrivilegeMode.AUTO,
    val privilegeStatus: PrivilegeStatus = PrivilegeStatus.CHECKING,
    val outputMode: ExternalOutputMode = ExternalOutputMode.BLUETOOTH_ONLY,
    val routingDirection: RoutingDirection = RoutingDirection.EXTERNAL_DEFAULT,
    val routeAlertsToPhone: Boolean = true,
    val selectedMicKey: String? = null,
    val micScope: MicScope = MicScope.ALL,
    val availableMics: List<MicDeviceInfo> = emptyList(),
    val micActive: Boolean = false,
    val activeMicLabel: String? = null,
    val externalDevices: List<ExternalDeviceSummary> = emptyList(),
    val pausedForWiredPrivacy: Boolean = false,
    val pausedForCall: Boolean = false,
    val separateVolumeEnabled: Boolean = false,
    val volumes: DeviceVolumeInfo = DeviceVolumeInfo(),
    val quickCandidates: List<QuickAppCandidate> = emptyList(),
    val daemonRunning: Boolean = false,
    val routingActive: Boolean = false,
    val multiFocusActive: Boolean = false,
    val daemonUid: Int? = null,
    val selectedApps: List<AppEntry> = emptyList(),
    val speakerLabel: String? = null,
    val lastError: String? = null,
    val rootAvailable: Boolean? = null
) {
    val selectedApp: AppEntry?
        get() = selectedApps.firstOrNull()
}

fun List<AppEntry>.formatSummaryLabel(fallback: String = ""): String = when (size) {
    0 -> fallback
    1 -> first().label
    2 -> "${this[0].label}, ${this[1].label}"
    else -> "${first().label} +${size - 1}"
}

fun List<AppEntry>.formatCompactSummaryLabel(fallback: String = ""): String = when (size) {
    0 -> fallback
    1 -> first().label
    else -> "${first().label} +${size - 1}"
}
