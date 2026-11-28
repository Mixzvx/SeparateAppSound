package com.separatesound.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.separatesound.BuildConfig
import com.separatesound.root.EngineTransport
import org.json.JSONObject
import rikka.shizuku.Shizuku

/**
 * [EngineTransport] backed by Shizuku / Sui's UserService Binder (`uid=2000` ADB or `uid=0` root).
 */
class ShizukuEngineClient(private val context: Context) : EngineTransport {
    private val lock = Any()
    private val appContext = context.applicationContext

    private var remoteEngine: ISeparateSoundEngine? = null
    private var bindingInProgress = false
    private var activeOnEvent: ((JSONObject) -> Unit)? = null
    private var activeOnExit: ((String?) -> Unit)? = null
    @Volatile
    private var stopping = false

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, ShizukuEngineService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_audio")
            .tag("separate_sound_engine")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val remoteCallback = object : ISeparateSoundEngineCallback.Stub() {
        override fun onEvent(jsonLine: String?) {
            val trimmed = jsonLine?.trim().orEmpty()
            if (trimmed.isEmpty()) return
            val listener = synchronized(lock) { activeOnEvent } ?: return
            runCatching { JSONObject(trimmed) }.onSuccess { listener(it) }
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        val exitCb: ((String?) -> Unit)?
        synchronized(lock) {
            val wasActive = bindingInProgress || remoteEngine != null
            val wasStopping = stopping
            remoteEngine = null
            bindingInProgress = false
            activeOnEvent = null
            exitCb = if (wasActive && !wasStopping) activeOnExit else null
            activeOnExit = null
        }
        exitCb?.invoke("Shizuku service disconnected")
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val engine = ISeparateSoundEngine.Stub.asInterface(service)
            val exitCb: ((String?) -> Unit)?
            synchronized(lock) {
                bindingInProgress = false
                if (stopping || engine == null) {
                    remoteEngine = null
                    exitCb = if (!stopping) activeOnExit else null
                    activeOnEvent = null
                    activeOnExit = null
                } else {
                    remoteEngine = engine
                    exitCb = null
                }
            }
            if (exitCb != null) {
                exitCb("Failed to attach Shizuku audio service")
                return
            }
            runCatching {
                engine?.registerCallback(remoteCallback)
            }.onFailure { err ->
                handleUnexpectedDisconnect("Shizuku callback failed: ${err.message}")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            handleUnexpectedDisconnect("Shizuku audio service disconnected")
        }

        override fun onBindingDied(name: ComponentName?) {
            handleUnexpectedDisconnect("Shizuku audio service stopped")
        }

        override fun onNullBinding(name: ComponentName?) {
            handleUnexpectedDisconnect("Shizuku rejected UserService binding")
        }
    }

    override val isRunning: Boolean
        get() = synchronized(lock) {
            (bindingInProgress || remoteEngine != null) && runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        }

    override fun start(
        apkPath: String,
        onEvent: (JSONObject) -> Unit,
        onExit: (errorReason: String?) -> Unit
    ): Boolean {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            onExit("Shizuku is not running")
            return false
        }
        if (runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED) {
            onExit("Shizuku permission is required")
            return false
        }

        synchronized(lock) {
            if (bindingInProgress || remoteEngine != null) return true
            stopping = false
            bindingInProgress = true
            activeOnEvent = onEvent
            activeOnExit = onExit
        }

        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }

        return runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
            true
        }.getOrElse { err ->
            synchronized(lock) {
                bindingInProgress = false
                remoteEngine = null
                activeOnEvent = null
                activeOnExit = null
            }
            onExit("Failed to start Shizuku service: ${err.message}")
            false
        }
    }

    override fun sendCommand(jsonLine: String): Boolean {
        val engine = synchronized(lock) { remoteEngine } ?: return false
        return runCatching {
            engine.sendCommand(jsonLine)
            true
        }.getOrElse {
            handleUnexpectedDisconnect("Lost connection to Shizuku service")
            false
        }
    }

    override fun stop() {
        val engineToStop: ISeparateSoundEngine?
        val exitCb: ((String?) -> Unit)?
        synchronized(lock) {
            stopping = true
            engineToStop = remoteEngine
            bindingInProgress = false
            remoteEngine = null
            activeOnEvent = null
            exitCb = activeOnExit
            activeOnExit = null
        }

        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) }
        if (engineToStop != null) {
            runCatching { engineToStop.destroy() }
        }
        exitCb?.invoke(null)
    }

    private fun handleUnexpectedDisconnect(reason: String) {
        val exitCb: ((String?) -> Unit)?
        synchronized(lock) {
            val wasStopping = stopping
            bindingInProgress = false
            remoteEngine = null
            activeOnEvent = null
            exitCb = if (wasStopping) null else activeOnExit
            activeOnExit = null
        }
        if (exitCb != null) {
            runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
            exitCb(reason)
        }
    }
}
