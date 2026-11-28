package com.separatesound.daemon

import android.app.ActivityThread
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.system.Os
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import kotlin.system.exitProcess

/**
 * Privileged entry point launched via `su` + `app_process`.
 * Drops to system UID (1000) when possible so MODIFY_AUDIO_ROUTING and AttributionSource match.
 */
object AudioRoutingDaemon {
    private val stdoutLock = Any()
    private val stdout = PrintWriter(System.out, true)

    @JvmStatic
    fun main(args: Array<String>) {
        dropToSystemUidIfRoot()

        if (Looper.getMainLooper() == null) {
            @Suppress("DEPRECATION")
            Looper.prepareMainLooper()
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val systemContext = ActivityThread.systemMain().getSystemContext()
        val engine = DaemonCommandEngine(systemContext, mainHandler, ::emit)
        Runtime.getRuntime().addShutdownHook(Thread {
            runCatching { engine.shutdown() }
        })

        emit(DaemonProtocol.readyEvent(Process.myUid(), Process.myPid()))

        val readerThread = Thread({
            val reader = BufferedReader(InputStreamReader(System.`in`))
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) continue
                    if (engine.handleCommandSync(trimmed)) break
                }
            } catch (t: Throwable) {
                emit(DaemonProtocol.errorEvent("IPC read failure: ${t.message}"))
            } finally {
                engine.shutdown()
                emit(DaemonProtocol.stoppedEvent())
                // Main Looper explicitly forbids quit/quitSafely on Android (throws IllegalStateException).
                exitProcess(0)
            }
        }, "SeparateSound-IPC")
        readerThread.isDaemon = true
        readerThread.start()

        Looper.loop()
        exitProcess(0)
    }

    @Suppress("DEPRECATION")
    private fun dropToSystemUidIfRoot() {
        if (Process.myUid() == 0) {
            try {
                Os.setgid(Process.SYSTEM_UID)
                Os.setuid(Process.SYSTEM_UID)
            } catch (t: Throwable) {
                System.err.println(
                    "Warning: could not drop to UID 1000 (${t.message}), continuing as UID ${Process.myUid()}"
                )
            }
        }
    }

    private fun emit(line: String) {
        synchronized(stdoutLock) {
            stdout.println(line)
            stdout.flush()
        }
    }
}
