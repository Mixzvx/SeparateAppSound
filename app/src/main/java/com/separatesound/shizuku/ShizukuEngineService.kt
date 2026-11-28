package com.separatesound.shizuku

import android.app.ActivityThread
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.annotation.Keep
import com.separatesound.daemon.DaemonCommandEngine
import com.separatesound.daemon.DaemonProtocol
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Privileged UserService executed by Shizuku (`uid=2000` ADB shell or `uid=0` if Shizuku runs as root).
 * Reuses [DaemonCommandEngine] over AIDL so Root and Shizuku share the exact same audio behavior.
 */
class ShizukuEngineService : ISeparateSoundEngine.Stub {
    private val context: Context
    private val mainHandler: Handler
    private val engine: DaemonCommandEngine
    private val worker = Executors.newSingleThreadExecutor()
    private val destroyed = AtomicBoolean(false)

    @Volatile
    private var callback: ISeparateSoundEngineCallback? = null

    constructor() : this(null)

    @Keep
    constructor(providedContext: Context?) {
        if (Looper.getMainLooper() == null) {
            @Suppress("DEPRECATION")
            Looper.prepareMainLooper()
        }
        mainHandler = Handler(Looper.getMainLooper())
        context = resolveContext(providedContext)
        engine = DaemonCommandEngine(context, mainHandler, ::emit)
        Runtime.getRuntime().addShutdownHook(Thread {
            if (destroyed.compareAndSet(false, true)) {
                runCatching { engine.shutdown() }
            }
        })
    }

    override fun registerCallback(cb: ISeparateSoundEngineCallback?) {
        callback = cb
        if (cb != null && !destroyed.get()) {
            emit(DaemonProtocol.readyEvent(Process.myUid(), Process.myPid()))
        }
    }

    override fun sendCommand(jsonLine: String?) {
        val line = jsonLine?.trim().orEmpty()
        if (line.isEmpty() || destroyed.get()) return
        worker.execute {
            if (destroyed.get()) return@execute
            val stopRequested = engine.handleCommandSync(line)
            if (stopRequested) {
                destroy()
            }
        }
    }

    override fun destroy() {
        if (!destroyed.compareAndSet(false, true)) return
        runCatching { engine.shutdown() }
        emit(DaemonProtocol.stoppedEvent())
        worker.shutdown()
        exitProcess(0)
    }

    private fun emit(line: String) {
        val cb = callback ?: return
        runCatching { cb.onEvent(line) }
    }

    private fun resolveContext(provided: Context?): Context {
        val base = provided ?: ActivityThread.systemMain().getSystemContext()
        if (Process.myUid() == Process.SHELL_UID && base.packageName != "com.android.shell") {
            return runCatching {
                base.createPackageContext("com.android.shell", Context.CONTEXT_IGNORE_SECURITY)
            }.getOrDefault(base)
        }
        return base
    }
}
