package com.separatesound.ui

import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.separatesound.data.AppEntry
import com.separatesound.data.AppPrefs
import com.separatesound.data.AppRepository
import com.separatesound.service.BluetoothAudioMonitor
import com.separatesound.service.SeparateSoundService
import java.util.concurrent.Executors

/**
 * Translucent Quick Panel overlay launched from Quick Settings Tile or Notification.
 * Lets the user switch the target app and balance Speaker vs External volume without
 * leaving their current app.
 */
class QuickPanelActivity : ComponentActivity() {
    private lateinit var prefs: AppPrefs
    private lateinit var repository: AppRepository
    private lateinit var audioManager: AudioManager

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var deviceMonitor: BluetoothAudioMonitor? = null
    private var installedApps by mutableStateOf<List<AppEntry>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = AppPrefs(this)
        repository = AppRepository(this)
        audioManager = getSystemService(AudioManager::class.java)

        SeparateSoundService.refreshQuickState(this)
        loadAppsAsync()

        setContent {
            val status by SeparateSoundService.status.collectAsState()
            val appByPkg = remember(installedApps) {
                installedApps.associateBy { it.packageName }
            }

            SeparateSoundTheme(
                themeMode = status.themeMode,
                dynamicColor = status.dynamicColor
            ) {
                QuickPanelOverlay(
                    status = status,
                    installedApps = installedApps,
                    resolveLabel = { pkg ->
                        appByPkg[pkg]?.label ?: repository.resolveApp(pkg)?.label ?: pkg
                    },
                    iconLoader = { pkg -> repository.loadAppIcon(pkg) },
                    onDismiss = { finish() },
                    onOpenFullApp = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                        finish()
                    },
                    onToggleEnabled = { enabled ->
                        prefs.isEnabled = enabled
                        SeparateSoundService.sync(this)
                    },
                    onPickQuickApp = { pkg ->
                        SeparateSoundService.toggleAppAndSync(
                            context = this,
                            packageName = pkg,
                            autoEnable = true
                        )
                    },
                    onPickFromList = { app ->
                        SeparateSoundService.toggleAppAndSync(
                            context = this,
                            packageName = app.packageName,
                            autoEnable = true
                        )
                    },
                    onSelectRoutingDirection = { dir ->
                        prefs.routingDirection = dir
                        SeparateSoundService.sync(this)
                    },
                    onSelectOutputMode = { mode ->
                        prefs.externalOutputMode = mode
                        SeparateSoundService.sync(this)
                    },
                    onSelectMicKey = { key ->
                        prefs.selectedMicKey = key
                        SeparateSoundService.sync(this)
                    },
                    onSelectMicScope = { scope ->
                        prefs.micScope = scope
                        if (!prefs.selectedMicKey.isNullOrBlank()) {
                            SeparateSoundService.sync(this)
                        } else {
                            SeparateSoundService.refreshIdleState(this)
                        }
                    },
                    onChangeSpeakerVolume = { pct ->
                        SeparateSoundService.setDeviceVolume(this, isSpeaker = true, percent = pct)
                    },
                    onChangeExternalVolume = { pct ->
                        SeparateSoundService.setDeviceVolume(this, isSpeaker = false, percent = pct)
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        SeparateSoundService.refreshQuickState(this)
        deviceMonitor = BluetoothAudioMonitor(audioManager, mainHandler) {
            SeparateSoundService.refreshIdleState(this)
        }.also { it.start() }
    }

    override fun onStop() {
        deviceMonitor?.stop()
        deviceMonitor = null
        super.onStop()
    }

    override fun onDestroy() {
        bgExecutor.shutdown()
        super.onDestroy()
    }

    private fun loadAppsAsync() {
        bgExecutor.execute {
            val loaded = repository.loadLaunchableApps()
            mainHandler.post { installedApps = loaded }
        }
    }
}
