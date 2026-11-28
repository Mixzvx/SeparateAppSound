package com.separatesound.daemon

import org.json.JSONArray
import org.json.JSONObject

object DaemonProtocol {
    const val CMD_START = "START"
    const val CMD_UPDATE_UIDS = "UPDATE_UIDS"
    const val CMD_GET_VOLUMES = "GET_VOLUMES"
    const val CMD_SET_VOLUME = "SET_VOLUME"
    const val CMD_GET_QUICK_APPS = "GET_QUICK_APPS"
    const val CMD_STOP_ROUTING = "STOP_ROUTING"
    const val CMD_SET_MIC = "SET_MIC"
    const val CMD_STOP = "STOP"
    const val CMD_PING = "PING"

    const val EVENT_READY = "READY"
    const val EVENT_APPLIED = "APPLIED"
    const val EVENT_VOLUMES = "VOLUMES"
    const val EVENT_QUICK_APPS = "QUICK_APPS"
    const val EVENT_MIC_APPLIED = "MIC_APPLIED"
    const val EVENT_STOPPED = "STOPPED"
    const val EVENT_PONG = "PONG"
    const val EVENT_ERROR = "ERROR"

    const val DIRECTION_EXTERNAL_DEFAULT = "EXTERNAL_DEFAULT"
    const val DIRECTION_PHONE_DEFAULT = "PHONE_DEFAULT"
    const val MIC_SCOPE_ALL = "ALL"
    const val MIC_SCOPE_MEDIA_ONLY = "MEDIA_ONLY"

    data class QuickSessionDto(
        val packageName: String,
        val playing: Boolean
    )

    fun startCommand(
        uids: IntArray,
        direction: String = DIRECTION_EXTERNAL_DEFAULT,
        extDeviceType: Int = 0,
        extAddress: String = "",
        routeAlertsToPhone: Boolean = true
    ): String = routingCommand(CMD_START, uids, direction, extDeviceType, extAddress, routeAlertsToPhone)

    fun updateUidsCommand(
        uids: IntArray,
        direction: String = DIRECTION_EXTERNAL_DEFAULT,
        extDeviceType: Int = 0,
        extAddress: String = "",
        routeAlertsToPhone: Boolean = true
    ): String = routingCommand(CMD_UPDATE_UIDS, uids, direction, extDeviceType, extAddress, routeAlertsToPhone)

    private fun routingCommand(
        cmd: String,
        uids: IntArray,
        direction: String,
        extDeviceType: Int,
        extAddress: String,
        routeAlertsToPhone: Boolean
    ): String = JSONObject().apply {
        put("cmd", cmd)
        put("uids", JSONArray().apply { uids.forEach { put(it) } })
        put("direction", direction)
        put("extType", extDeviceType)
        put("extAddr", extAddress)
        put("routeAlertsToPhone", routeAlertsToPhone)
    }.toString()

    fun stopRoutingCommand(): String = JSONObject().put("cmd", CMD_STOP_ROUTING).toString()

    fun setMicCommand(
        micKey: String?,
        deviceType: Int,
        address: String,
        scope: String = MIC_SCOPE_ALL
    ): String = JSONObject().apply {
        put("cmd", CMD_SET_MIC)
        put("micKey", micKey.orEmpty())
        put("deviceType", deviceType)
        put("address", address)
        put("micScope", scope)
    }.toString()

    fun getVolumesCommand(extDeviceType: Int, extAddress: String): String = JSONObject().apply {
        put("cmd", CMD_GET_VOLUMES)
        put("extType", extDeviceType)
        put("extAddr", extAddress)
    }.toString()

    fun getQuickAppsCommand(): String = JSONObject().put("cmd", CMD_GET_QUICK_APPS).toString()

    fun setVolumeCommand(
        deviceType: Int,
        address: String,
        percent: Int,
        extDeviceType: Int,
        extAddress: String,
        seq: Long = 0L
    ): String = JSONObject().apply {
        put("cmd", CMD_SET_VOLUME)
        put("deviceType", deviceType)
        put("address", address)
        put("percent", percent.coerceIn(0, 100))
        put("extType", extDeviceType)
        put("extAddr", extAddress)
        if (seq > 0L) put("seq", seq)
    }.toString()

    fun stopCommand(): String = JSONObject().put("cmd", CMD_STOP).toString()

    fun pingCommand(): String = JSONObject().put("cmd", CMD_PING).toString()

    fun parseUids(json: JSONObject): IntArray {
        val arr = json.optJSONArray("uids") ?: return IntArray(0)
        return IntArray(arr.length()) { idx -> arr.getInt(idx) }
    }

    fun parseDirection(json: JSONObject): String =
        json.optString("direction", DIRECTION_EXTERNAL_DEFAULT).ifBlank { DIRECTION_EXTERNAL_DEFAULT }

    fun parseExtDeviceType(json: JSONObject): Int = json.optInt("extType", 0)

    fun parseExtAddress(json: JSONObject): String = json.optString("extAddr", "")

    fun parseRouteAlertsToPhone(json: JSONObject): Boolean = json.optBoolean("routeAlertsToPhone", true)

    fun parseMicKey(json: JSONObject): String? = json.optString("micKey").trim().ifBlank { null }

    fun parseMicDeviceType(json: JSONObject): Int = json.optInt("deviceType", 0)

    fun parseMicAddress(json: JSONObject): String = json.optString("address", "")

    fun parseMicScope(json: JSONObject): String =
        json.optString("micScope", MIC_SCOPE_ALL).ifBlank { MIC_SCOPE_ALL }

    fun micAppliedEvent(
        active: Boolean,
        micKey: String?,
        label: String,
        scope: String = MIC_SCOPE_ALL
    ): String = JSONObject().apply {
        put("type", EVENT_MIC_APPLIED)
        put("active", active)
        put("micKey", micKey.orEmpty())
        put("label", label)
        put("micScope", scope)
    }.toString()

    fun readyEvent(uid: Int, pid: Int): String = JSONObject().apply {
        put("type", EVENT_READY)
        put("uid", uid)
        put("pid", pid)
    }.toString()

    fun appliedEvent(
        uids: IntArray,
        active: Boolean,
        multiFocus: Boolean,
        speakerName: String,
        pausedForCall: Boolean = false,
        direction: String = DIRECTION_EXTERNAL_DEFAULT
    ): String =
        JSONObject().apply {
            put("type", EVENT_APPLIED)
            put("uids", JSONArray().apply { uids.forEach { put(it) } })
            put("active", active)
            put("multiFocus", multiFocus)
            put("speaker", speakerName)
            put("pausedForCall", pausedForCall)
            put("direction", direction)
        }.toString()

    fun volumesEvent(
        speakerPercent: Int,
        externalPercent: Int,
        supported: Boolean,
        speakerSupported: Boolean = supported,
        externalSupported: Boolean = supported,
        seq: Long = 0L
    ): String =
        JSONObject().apply {
            put("type", EVENT_VOLUMES)
            put("speakerPercent", speakerPercent)
            put("externalPercent", externalPercent)
            put("supported", supported)
            put("speakerSupported", speakerSupported)
            put("externalSupported", externalSupported)
            if (seq > 0L) put("seq", seq)
        }.toString()

    fun quickAppsEvent(
        foregroundPackage: String?,
        sessions: List<QuickSessionDto>
    ): String = JSONObject().apply {
        put("type", EVENT_QUICK_APPS)
        put("foreground", foregroundPackage.orEmpty())
        put("sessions", JSONArray().apply {
            for (s in sessions) {
                put(
                    JSONObject()
                        .put("pkg", s.packageName)
                        .put("playing", s.playing)
                )
            }
        })
    }.toString()

    fun stoppedEvent(): String = JSONObject().put("type", EVENT_STOPPED).toString()

    fun pongEvent(active: Boolean, uids: IntArray): String = JSONObject().apply {
        put("type", EVENT_PONG)
        put("active", active)
        put("uids", JSONArray().apply { uids.forEach { put(it) } })
    }.toString()

    fun errorEvent(message: String): String = JSONObject().apply {
        put("type", EVENT_ERROR)
        put("message", message)
    }.toString()
}
