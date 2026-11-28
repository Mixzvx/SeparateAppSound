package com.separatesound.root

import com.separatesound.daemon.AudioRoutingDaemon
import com.separatesound.daemon.DaemonProtocol
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit

/**
 * Launches AudioRoutingDaemon via `su` + `app_process` and exchanges JSON commands over stdin/stdout.
 */
class DaemonClient : EngineTransport {
    private val lock = Any()
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    @Volatile
    private var stopping = false

    override val isRunning: Boolean
        get() = synchronized(lock) { process?.isAlive == true }

    override fun start(
        apkPath: String,
        onEvent: (JSONObject) -> Unit,
        onExit: (errorReason: String?) -> Unit
    ): Boolean {
        synchronized(lock) {
            if (process?.isAlive == true) return true
            stopping = false
            val escapedApk = apkPath.replace("'", "'\\''")
            val shellCmd =
                "exec env CLASSPATH='$escapedApk' /system/bin/app_process /system/bin " +
                    "--nice-name=separate_sound_daemon ${AudioRoutingDaemon::class.java.name}"

            val proc = try {
                ProcessBuilder("su", "-c", shellCmd).start()
            } catch (t: Throwable) {
                onExit("Failed to run su: ${t.message}")
                return false
            }

            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))

            val stderrLines = ArrayList<String>(8)
            val stderrThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(proc.errorStream)).use { errReader ->
                        while (true) {
                            val line = errReader.readLine() ?: break
                            synchronized(stderrLines) {
                                if (stderrLines.size >= 8) stderrLines.removeAt(0)
                                stderrLines.add(line)
                            }
                        }
                    }
                }
            }, "Daemon-Stderr")
            stderrThread.isDaemon = true
            stderrThread.start()

            val stdoutThread = Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { outReader ->
                        while (true) {
                            val line = outReader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty()) continue
                            runCatching { JSONObject(trimmed) }
                                .onSuccess { onEvent(it) }
                        }
                    }
                } finally {
                    val code = runCatching { proc.waitFor() }.getOrNull()
                    val wasStopping = stopping
                    synchronized(lock) {
                        if (process === proc) {
                            process = null
                            writer = null
                        }
                    }
                    runCatching { stderrThread.join(300) }
                    val errSummary = if (wasStopping) {
                        null
                    } else {
                        val errTail = synchronized(stderrLines) { stderrLines.joinToString(" | ") }
                        if (errTail.isNotBlank()) "Daemon stopped (code=$code): $errTail"
                        else "Daemon stopped unexpectedly (code=$code)"
                    }
                    onExit(errSummary)
                }
            }, "Daemon-Stdout")
            stdoutThread.isDaemon = true
            stdoutThread.start()
            return true
        }
    }

    override fun sendCommand(jsonLine: String): Boolean {
        synchronized(lock) {
            val w = writer ?: return false
            if (process?.isAlive != true) return false
            return try {
                w.write(jsonLine)
                w.newLine()
                w.flush()
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    override fun stop() {
        val procToStop: Process?
        val writerToClose: BufferedWriter?
        synchronized(lock) {
            stopping = true
            procToStop = process
            writerToClose = writer
            process = null
            writer = null
        }

        if (writerToClose != null) {
            runCatching {
                writerToClose.write(DaemonProtocol.stopCommand())
                writerToClose.newLine()
                writerToClose.flush()
                writerToClose.close()
            }
        }

        if (procToStop != null) {
            runCatching {
                if (!procToStop.waitFor(800, TimeUnit.MILLISECONDS)) {
                    procToStop.destroyForcibly()
                }
            }
        }
    }
}
