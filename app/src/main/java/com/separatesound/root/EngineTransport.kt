package com.separatesound.root

import org.json.JSONObject

interface EngineTransport {
    val isRunning: Boolean

    fun start(
        apkPath: String,
        onEvent: (JSONObject) -> Unit,
        onExit: (errorReason: String?) -> Unit
    ): Boolean

    fun sendCommand(jsonLine: String): Boolean

    fun stop()
}
