package com.separatesound.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.separatesound.R
import com.separatesound.data.AppPrefs
import com.separatesound.data.AppRepository
import com.separatesound.data.formatCompactSummaryLabel
import com.separatesound.ui.QuickPanelActivity

class SeparateSoundTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileFromState()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, QuickPanelActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                REQUEST_CODE_PANEL,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTileFromState() {
        val tile = qsTile ?: return
        val status = SeparateSoundService.status.value
        val prefs = AppPrefs(this)
        val enabled = prefs.isEnabled || status.enabled
        val useOwnIcon = prefs.useOwnAppNotificationIcon || status.useOwnAppNotificationIcon
        val resolvedApps = if (useOwnIcon) {
            emptyList()
        } else {
            status.selectedApps.ifEmpty {
                AppRepository(this).resolveApps(prefs.selectedPackages)
            }
        }
        val appLabel = resolvedApps.formatCompactSummaryLabel()
        val audioManager = getSystemService(AudioManager::class.java)
        val snapshot = BluetoothAudioMonitor.scanOutputs(audioManager, prefs.externalOutputMode)
        val extLabel = snapshot.activeTargets.firstOrNull()?.name
            ?: getString(R.string.volume_external_fallback)

        tile.label = getString(R.string.tile_label)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !enabled -> getString(R.string.tile_sub_off)
                status.pausedForCall -> getString(R.string.tile_sub_paused_call)
                snapshot.pausedForWiredPrivacy -> getString(R.string.tile_sub_paused_wired)
                snapshot.activeTargets.isEmpty() -> getString(R.string.tile_sub_waiting)
                useOwnIcon -> getString(R.string.tile_sub_active_anonymous, extLabel)
                appLabel.isNotBlank() -> getString(R.string.tile_sub_active, appLabel, extLabel)
                else -> getString(R.string.tile_sub_waiting)
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_PANEL = 2001

        fun requestSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, SeparateSoundTileService::class.java)
                )
            }
        }
    }
}
