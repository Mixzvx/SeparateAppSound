package com.separatesound.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import com.separatesound.R
import com.separatesound.data.AppPrefs
import com.separatesound.data.NotificationDisplayMode
import com.separatesound.data.RoutingDirection
import com.separatesound.data.ServiceStatus
import com.separatesound.data.VolumeControlTarget
import com.separatesound.data.formatCompactSummaryLabel
import com.separatesound.data.formatSummaryLabel
import com.separatesound.ui.QuickPanelActivity

/** Builds and updates the foreground routing/mic notification (Standard, Live Update, HyperOS Island). */
internal class ServiceNotificationController(
    private val service: Service,
    private val prefs: AppPrefs,
    private val notificationManager: NotificationManager
) {
    @Volatile
    var lastNotificationText: String = service.getString(R.string.notif_preparing)

    fun ensureChannels() {
        val standardChannel = NotificationChannel(
            CHANNEL_ID,
            service.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = service.getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        val liveChannel = NotificationChannel(
            LIVE_CHANNEL_ID,
            service.getString(R.string.notif_live_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = service.getString(R.string.notif_live_channel_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(standardChannel)
        notificationManager.createNotificationChannel(liveChannel)
    }

    fun update(text: String, status: ServiceStatus) {
        lastNotificationText = text
        notificationManager.notify(NOTIFICATION_ID, build(text, status))
    }

    fun buildActiveText(current: ServiceStatus): String {
        val extName = current.externalDevices.firstOrNull()?.name
            ?: service.getString(R.string.volume_external_fallback)
        if (current.useOwnAppNotificationIcon || prefs.useOwnAppNotificationIcon) {
            return when (current.routingDirection) {
                RoutingDirection.EXTERNAL_DEFAULT ->
                    service.getString(R.string.notif_active_anonymous_format, extName)
                RoutingDirection.PHONE_DEFAULT ->
                    service.getString(R.string.notif_active_phone_first_anonymous_format, extName)
            }
        }
        val appsLabel = current.selectedApps.formatSummaryLabel(service.getString(R.string.app_name))
        return when (current.routingDirection) {
            RoutingDirection.EXTERNAL_DEFAULT ->
                service.getString(R.string.notif_active_format, appsLabel, extName)
            RoutingDirection.PHONE_DEFAULT ->
                service.getString(R.string.notif_active_phone_first_format, appsLabel, extName)
        }
    }

    fun buildActiveOrLastText(current: ServiceStatus): String {
        if (current.routingActive) {
            return buildActiveText(current)
        }
        return lastNotificationText.ifBlank { service.getString(R.string.notif_preparing) }
    }

    fun build(contentText: String, currentStatus: ServiceStatus): Notification {
        val caps = NotificationCapabilitiesHelper.detect(service)
        val effectiveMode = caps.resolveEffectiveMode(prefs.notificationMode)
        val channelId = if (effectiveMode == NotificationDisplayMode.STANDARD) {
            CHANNEL_ID
        } else {
            LIVE_CHANNEL_ID
        }

        val panelIntent = Intent(service, QuickPanelActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val panelPending = PendingIntent.getActivity(
            service,
            0,
            panelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(service, SeparateSoundService::class.java).apply {
            action = SeparateSoundService.ACTION_DISABLE_AND_STOP
        }
        val stopPending = PendingIntent.getService(
            service,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val volDownIntent = Intent(service, SeparateSoundService::class.java).apply {
            action = SeparateSoundService.ACTION_ADJUST_VOLUME
            putExtra(SeparateSoundService.EXTRA_VOLUME_DELTA, -VOLUME_STEP_PERCENT)
        }
        val volDownPending = PendingIntent.getService(
            service,
            2,
            volDownIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val volUpIntent = Intent(service, SeparateSoundService::class.java).apply {
            action = SeparateSoundService.ACTION_ADJUST_VOLUME
            putExtra(SeparateSoundService.EXTRA_VOLUME_DELTA, VOLUME_STEP_PERCENT)
        }
        val volUpPending = PendingIntent.getService(
            service,
            3,
            volUpIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val selectedApps = currentStatus.selectedApps
        val primaryApp = currentStatus.selectedApp
        val useOwnIcon = currentStatus.useOwnAppNotificationIcon || prefs.useOwnAppNotificationIcon
        val compactAppsLabel = if (useOwnIcon) null else selectedApps.formatCompactSummaryLabel()
            .takeIf { it.isNotEmpty() }
        val appDrawable = FolderIconRenderer.buildAppOrFolderDrawable(service, selectedApps, useOwnIcon)
        val extName = currentStatus.externalDevices.firstOrNull()?.name
        val routingActive = currentStatus.routingActive
        val targetPkg = primaryApp?.packageName ?: prefs.selectedPackage
        val volumeTarget = prefs.resolveVolumeTarget(targetPkg)
        val useSpeakerBar = volumeTarget == VolumeControlTarget.PHONE_SPEAKER &&
            (currentStatus.volumes.speakerSupported || currentStatus.daemonRunning)
        val showVolumeControls = routingActive &&
            (currentStatus.volumes.supported || currentStatus.volumes.externalSupported)
        val barPercent = if (useSpeakerBar) {
            currentStatus.volumes.speakerPercent.coerceIn(0, 100)
        } else {
            currentStatus.volumes.externalPercent.coerceIn(0, 100)
        }

        val panelTitle = service.getString(R.string.notif_action_panel)
        val stopTitle = service.getString(R.string.notif_action_stop)
        val volDownTitle = service.getString(R.string.notif_action_vol_down)
        val volUpTitle = service.getString(R.string.notif_action_vol_up)

        val title = when {
            routingActive && useOwnIcon && !extName.isNullOrBlank() ->
                service.getString(R.string.notif_routing_to, extName)
            routingActive && compactAppsLabel != null && !extName.isNullOrBlank() ->
                "$compactAppsLabel → $extName"
            !routingActive && currentStatus.micActive && !currentStatus.activeMicLabel.isNullOrBlank() ->
                service.getString(R.string.notif_mic_only_format, currentStatus.activeMicLabel)
            else ->
                compactAppsLabel ?: service.getString(R.string.app_name)
        }

        val shortTargetLabel = if (useSpeakerBar) {
            service.getString(R.string.notif_target_short_speaker)
        } else if (!useOwnIcon && selectedApps.size == 1 && primaryApp != null) {
            primaryApp.label
        } else {
            service.getString(R.string.notif_target_short_app)
        }

        val displayContent = when {
            showVolumeControls && currentStatus.volumes.speakerSupported -> {
                "${service.getString(R.string.notif_target_short_app)} ${currentStatus.volumes.externalPercent}%  •  " +
                    "${service.getString(R.string.notif_target_short_speaker)} ${currentStatus.volumes.speakerPercent}%"
            }
            showVolumeControls -> {
                "$shortTargetLabel $barPercent%  •  $contentText"
            }
            else -> contentText
        }

        val pillText = HyperIslandPayloadBuilder.buildShortPillText(
            appLabel = compactAppsLabel,
            externalName = extName,
            routingActive = routingActive,
            fallbackLabel = service.getString(R.string.notif_pill_idle),
            volumeLabel = if (showVolumeControls) shortTargetLabel else null,
            volumePercent = if (showVolumeControls) barPercent else null
        )

        val builder = NotificationCompat.Builder(service, channelId)
            .setSmallIcon(R.drawable.ic_speaker_bt)
            .setContentTitle(title)
            .setContentText(displayContent)
            .setContentIntent(panelPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        appDrawable?.let { d ->
            runCatching { builder.setLargeIcon(d.toBitmap(96, 96)) }
        }

        if (showVolumeControls) {
            builder
                .addAction(0, volDownTitle, volDownPending)
                .addAction(0, volUpTitle, volUpPending)
                .addAction(0, stopTitle, stopPending)
        } else {
            builder
                .addAction(0, panelTitle, panelPending)
                .addAction(0, stopTitle, stopPending)
        }

        return when (effectiveMode) {
            NotificationDisplayMode.LIVE_UPDATE -> {
                if (showVolumeControls) {
                    val progressStyle = NotificationCompat.ProgressStyle()
                        .addProgressSegment(
                            NotificationCompat.ProgressStyle.Segment(100)
                                .setColor(ACCENT_TEAL_COLOR)
                        )
                        .setStyledByProgress(true)
                        .setProgress(barPercent)
                    builder
                        .setStyle(progressStyle)
                        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                } else {
                    builder
                        .setStyle(NotificationCompat.BigTextStyle().bigText(displayContent))
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                }
                builder
                    .setRequestPromotedOngoing(true)
                    .setShortCriticalText(pillText)
                    .build()
            }

            NotificationDisplayMode.HYPER_ISLAND -> {
                builder
                    .setStyle(NotificationCompat.BigTextStyle().bigText(displayContent))
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                val rightTitle = when {
                    !extName.isNullOrBlank() -> extName
                    !routingActive && currentStatus.micActive && !currentStatus.activeMicLabel.isNullOrBlank() ->
                        currentStatus.activeMicLabel
                    else -> service.getString(R.string.notif_island_waiting)
                }
                val rightSub = when {
                    showVolumeControls -> "$shortTargetLabel $barPercent%"
                    routingActive && currentStatus.routingDirection == RoutingDirection.PHONE_DEFAULT ->
                        service.getString(R.string.notif_island_right_sub_phone_first)
                    routingActive -> service.getString(R.string.notif_island_right_sub)
                    else -> displayContent
                }
                val islandActions = if (showVolumeControls) {
                    listOf(
                        HyperIslandPayloadBuilder.ActionSpec("vol_down", volDownTitle, volDownPending, 3),
                        HyperIslandPayloadBuilder.ActionSpec("vol_up", volUpTitle, volUpPending, 3),
                        HyperIslandPayloadBuilder.ActionSpec("stop", stopTitle, stopPending, 3)
                    )
                } else {
                    listOf(
                        HyperIslandPayloadBuilder.ActionSpec("panel", panelTitle, panelPending, 1),
                        HyperIslandPayloadBuilder.ActionSpec("stop", stopTitle, stopPending, 3)
                    )
                }
                HyperIslandPayloadBuilder.decorateAsHyperIsland(
                    context = service,
                    builder = builder,
                    protocol = caps.hyperIslandProtocol,
                    title = title,
                    content = displayContent,
                    pillText = pillText,
                    rightTitle = rightTitle,
                    rightSubtitle = rightSub,
                    appDrawable = appDrawable,
                    actions = islandActions,
                    progressPercent = if (showVolumeControls) barPercent else null
                )
            }

            NotificationDisplayMode.AUTO,
            NotificationDisplayMode.STANDARD -> {
                if (showVolumeControls) {
                    builder
                        .setProgress(100, barPercent, false)
                        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                } else {
                    builder
                        .setStyle(NotificationCompat.BigTextStyle().bigText(displayContent))
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                }
                builder.build()
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "separate_sound_channel"
        private const val LIVE_CHANNEL_ID = "separate_sound_live_channel"
        const val NOTIFICATION_ID = 1001
        const val VOLUME_STEP_PERCENT = 10
        private const val ACCENT_TEAL_COLOR = 0xFF00ACC1.toInt()
    }
}
