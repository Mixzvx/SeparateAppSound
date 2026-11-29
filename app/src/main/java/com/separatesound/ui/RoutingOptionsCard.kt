package com.separatesound.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.separatesound.R
import com.separatesound.data.ExternalOutputMode
import com.separatesound.data.MicScope
import com.separatesound.data.NotificationDisplayMode
import com.separatesound.data.PrivilegeMode
import com.separatesound.data.RoutingDirection
import com.separatesound.data.ServiceStatus
import com.separatesound.data.VolumeControlTarget

@Composable
internal fun AudioRoutingCard(
    status: ServiceStatus,
    onSelectRoutingDirection: (RoutingDirection) -> Unit,
    onToggleRouteAlertsToPhone: (Boolean) -> Unit,
    onSelectMicKey: (String?) -> Unit,
    onSelectMicScope: (MicScope) -> Unit,
    onSelectOutputMode: (ExternalOutputMode) -> Unit,
    onSelectNotificationMode: (NotificationDisplayMode) -> Unit,
    onSelectNotificationVolumeTarget: (VolumeControlTarget) -> Unit,
    onToggleUseOwnAppNotificationIcon: (Boolean) -> Unit,
    onOpenNotificationPermission: () -> Unit,
    onSelectPrivilegeMode: (PrivilegeMode) -> Unit,
    onToggleSeparateVolume: (Boolean) -> Unit,
    onChangeSpeakerVolume: (Int) -> Unit,
    onChangeExternalVolume: (Int) -> Unit
) {
    val privilegeModes = remember {
        listOf(
            PrivilegeMode.AUTO to R.string.priv_auto,
            PrivilegeMode.ROOT to R.string.priv_root,
            PrivilegeMode.SHIZUKU to R.string.priv_shizuku
        )
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.card_options_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.option_routing_direction_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(8.dp))

            RoutingDirectionSelector(
                selectedDirection = status.routingDirection,
                onSelectDirection = onSelectRoutingDirection,
                showDescription = true
            )

            AnimatedVisibility(visible = status.routingDirection == RoutingDirection.PHONE_DEFAULT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.option_route_alerts_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.option_route_alerts_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = status.routeAlertsToPhone,
                        onCheckedChange = onToggleRouteAlertsToPhone
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.option_output_mode_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutputModeSelector(
                selectedMode = status.outputMode,
                onSelectOutputMode = onSelectOutputMode,
                showDescription = true
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            ActiveMicSelector(
                selectedMicKey = status.selectedMicKey,
                micScope = status.micScope,
                availableMics = status.availableMics,
                onSelectMicKey = onSelectMicKey,
                onSelectMicScope = onSelectMicScope,
                compact = false
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.option_privilege_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(8.dp))

            EnumSegmentedRow(
                options = privilegeModes,
                selected = status.privilegeMode,
                onSelect = onSelectPrivilegeMode
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    when (status.privilegeMode) {
                        PrivilegeMode.AUTO -> R.string.priv_auto_desc
                        PrivilegeMode.ROOT -> R.string.priv_root_desc
                        PrivilegeMode.SHIZUKU -> R.string.priv_shizuku_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (status.notificationCapabilities.hasEnhancedModes) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))

                NotificationStyleSection(
                    status = status,
                    onSelectNotificationMode = onSelectNotificationMode,
                    onOpenNotificationPermission = onOpenNotificationPermission
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            NotificationVolumeTargetSection(
                selectedTarget = status.notificationVolumeTarget,
                onSelectTarget = onSelectNotificationVolumeTarget
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.option_notif_use_self_icon_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.option_notif_use_self_icon_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = status.useOwnAppNotificationIcon,
                    onCheckedChange = onToggleUseOwnAppNotificationIcon
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.option_volume_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.option_volume_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = status.separateVolumeEnabled,
                    onCheckedChange = onToggleSeparateVolume
                )
            }

            AnimatedVisibility(visible = status.separateVolumeEnabled) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    LiveVolumeSlidersSection(
                        status = status,
                        onChangeSpeakerVolume = onChangeSpeakerVolume,
                        onChangeExternalVolume = onChangeExternalVolume
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationVolumeTargetSection(
    selectedTarget: VolumeControlTarget,
    onSelectTarget: (VolumeControlTarget) -> Unit
) {
    val targetOptions = remember {
        listOf(
            VolumeControlTarget.EXTERNAL_APP to R.string.notif_target_external,
            VolumeControlTarget.PHONE_SPEAKER to R.string.notif_target_speaker
        )
    }
    Text(
        text = stringResource(R.string.option_notif_target_title),
        style = MaterialTheme.typography.labelLarge
    )
    Spacer(modifier = Modifier.height(8.dp))

    EnumSegmentedRow(
        options = targetOptions,
        selected = selectedTarget,
        onSelect = onSelectTarget
    )

    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(
            when (selectedTarget) {
                VolumeControlTarget.EXTERNAL_APP -> R.string.notif_target_external_desc
                VolumeControlTarget.PHONE_SPEAKER -> R.string.notif_target_speaker_desc
            }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun NotificationStyleSection(
    status: ServiceStatus,
    onSelectNotificationMode: (NotificationDisplayMode) -> Unit,
    onOpenNotificationPermission: () -> Unit
) {
    val caps = status.notificationCapabilities
    val supportedModes = remember(caps) { caps.supportedModes() }
    val modeOptions = remember(supportedModes) {
        supportedModes.map { mode ->
            val labelRes = when (mode) {
                NotificationDisplayMode.AUTO -> R.string.notif_style_auto
                NotificationDisplayMode.HYPER_ISLAND -> R.string.notif_style_island
                NotificationDisplayMode.LIVE_UPDATE -> R.string.notif_style_live
                NotificationDisplayMode.STANDARD -> R.string.notif_style_standard
            }
            mode to labelRes
        }
    }
    val selectedOption = if (status.notificationMode in supportedModes) {
        status.notificationMode
    } else {
        NotificationDisplayMode.AUTO
    }

    Text(
        text = stringResource(R.string.option_notif_style_title),
        style = MaterialTheme.typography.labelLarge
    )
    Spacer(modifier = Modifier.height(8.dp))

    EnumSegmentedRow(
        options = modeOptions,
        selected = selectedOption,
        onSelect = onSelectNotificationMode
    )

    Spacer(modifier = Modifier.height(6.dp))
    val descRes = when (selectedOption) {
        NotificationDisplayMode.AUTO -> when {
            caps.systemBridgesLiveUpdates -> R.string.notif_style_auto_bridge_desc
            caps.supportsHyperIsland -> R.string.notif_style_auto_island_desc
            else -> R.string.notif_style_auto_live_desc
        }
        NotificationDisplayMode.HYPER_ISLAND -> R.string.notif_style_island_desc
        NotificationDisplayMode.LIVE_UPDATE -> R.string.notif_style_live_desc
        NotificationDisplayMode.STANDARD -> R.string.notif_style_standard_desc
    }
    Text(
        text = stringResource(descRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val effectiveMode = caps.resolveEffectiveMode(selectedOption)
    val permissionTextRes = when {
        effectiveMode == NotificationDisplayMode.LIVE_UPDATE && !caps.liveUpdateGranted ->
            R.string.notif_perm_enable_live
        effectiveMode == NotificationDisplayMode.HYPER_ISLAND && !caps.hyperIslandGranted ->
            R.string.notif_perm_enable_island
        else -> null
    }
    if (permissionTextRes != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenNotificationPermission),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = stringResource(permissionTextRes),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
