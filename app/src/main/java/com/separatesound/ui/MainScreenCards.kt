package com.separatesound.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.separatesound.R
import com.separatesound.data.AppEntry
import com.separatesound.data.ExternalOutputMode
import com.separatesound.data.PrivilegeStatus
import com.separatesound.data.RoutingDirection
import com.separatesound.data.ServiceStatus
import com.separatesound.data.formatSummaryLabel

@Composable
internal fun StatusCard(
    status: ServiceStatus,
    onToggleEnabled: (Boolean) -> Unit,
    onPrivilegePillClick: () -> Unit
) {
    val containerColor = when {
        status.routingActive -> MaterialTheme.colorScheme.primaryContainer
        status.enabled && (status.pausedForCall || status.pausedForWiredPrivacy) ->
            MaterialTheme.colorScheme.tertiaryContainer
        status.enabled -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val titleText = when {
        status.routingActive -> stringResource(R.string.status_active_title)
        status.enabled && status.pausedForWiredPrivacy -> stringResource(R.string.status_paused_wired_title)
        status.enabled && status.pausedForCall -> stringResource(R.string.status_paused_call_title)
        status.enabled && status.selectedApps.isEmpty() -> stringResource(R.string.status_waiting_app_title)
        status.enabled && status.externalDevices.isEmpty() -> stringResource(R.string.status_waiting_device_title)
        status.enabled -> stringResource(R.string.status_starting_title)
        else -> stringResource(R.string.status_idle_title)
    }

    val primaryExternalName = status.externalDevices.firstOrNull()?.name
        ?: stringResource(R.string.volume_external_fallback)
    val appsSummary = status.selectedApps.formatSummaryLabel(stringResource(R.string.volume_external_fallback))

    val subtitleText = when {
        status.routingActive -> stringResource(
            if (status.routingDirection == RoutingDirection.PHONE_DEFAULT) {
                R.string.status_active_phone_first_sub
            } else {
                R.string.status_active_sub
            },
            appsSummary,
            primaryExternalName
        )
        status.enabled && status.pausedForWiredPrivacy -> stringResource(R.string.status_paused_wired_sub)
        status.enabled && status.pausedForCall -> stringResource(R.string.status_paused_call_sub)
        status.enabled && status.externalDevices.isEmpty() -> {
            if (status.outputMode == ExternalOutputMode.BLUETOOTH_ONLY) {
                stringResource(R.string.status_waiting_bt_sub)
            } else {
                stringResource(R.string.status_waiting_ext_sub)
            }
        }
        status.selectedApps.isNotEmpty() -> stringResource(R.string.status_selected_sub, appsSummary)
        else -> stringResource(R.string.status_pick_sub)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = status.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val hasExternal = status.externalDevices.isNotEmpty()
                val disconnectedLabel = if (status.outputMode == ExternalOutputMode.BLUETOOTH_ONLY) {
                    stringResource(R.string.pill_no_bt)
                } else {
                    stringResource(R.string.pill_no_external)
                }
                StatusPill(
                    modifier = Modifier.weight(1f),
                    painter = painterResource(
                        if (hasExternal) R.drawable.ic_bluetooth else R.drawable.ic_bluetooth_disabled
                    ),
                    label = status.externalDevices.firstOrNull()?.name ?: disconnectedLabel,
                    highlighted = hasExternal
                )

                val privText = when (status.privilegeStatus) {
                    PrivilegeStatus.ROOT_READY -> stringResource(R.string.pill_root_available)
                    PrivilegeStatus.SHIZUKU_READY -> stringResource(R.string.pill_shizuku_ready)
                    PrivilegeStatus.SHIZUKU_PERMISSION_REQUIRED -> stringResource(R.string.pill_shizuku_allow)
                    PrivilegeStatus.SHIZUKU_NOT_RUNNING -> stringResource(R.string.pill_shizuku_start)
                    PrivilegeStatus.CHECKING -> stringResource(R.string.pill_root_checking)
                    PrivilegeStatus.SHIZUKU_NOT_INSTALLED,
                    PrivilegeStatus.UNAVAILABLE -> stringResource(R.string.pill_root_unavailable)
                }
                val privHighlighted = status.privilegeStatus == PrivilegeStatus.ROOT_READY ||
                    status.privilegeStatus == PrivilegeStatus.SHIZUKU_READY ||
                    status.privilegeStatus == PrivilegeStatus.SHIZUKU_PERMISSION_REQUIRED

                StatusPill(
                    modifier = Modifier.weight(1f),
                    painter = painterResource(R.drawable.ic_security),
                    label = privText,
                    highlighted = privHighlighted,
                    onClick = onPrivilegePillClick,
                    trailingIcon = Icons.Default.Refresh
                )
            }

            if (status.routingActive) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_speaker_bt),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (status.multiFocusActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (status.multiFocusActive) R.string.multi_focus_active else R.string.single_focus_active
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectedAppCard(
    selectedApps: List<AppEntry>,
    iconLoader: (String) -> Drawable?,
    onOpenPicker: () -> Unit,
    onRemoveApp: (AppEntry) -> Unit
) {
    val primary = selectedApps.firstOrNull()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPicker),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (primary != null) {
                    if (selectedApps.size > 1) {
                        MultiAppFolderIcon(
                            apps = selectedApps,
                            iconLoader = iconLoader,
                            sizeDp = 48
                        )
                    } else {
                        AppIcon(packageName = primary.packageName, iconLoader = iconLoader, sizeDp = 44)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.card_selected_apps_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (selectedApps.size == 1) {
                            Text(
                                text = primary.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = primary.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.picker_selected_count, selectedApps.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedApps.joinToString(", ") { it.label },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_speaker_bt),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.card_selected_apps_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.no_app_selected),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(onClick = onOpenPicker) {
                    Text(
                        text = stringResource(
                            if (selectedApps.isEmpty()) R.string.btn_choose_app else R.string.btn_manage_apps
                        )
                    )
                }
            }

            if (selectedApps.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    selectedApps.forEach { app ->
                        InputChip(
                            selected = true,
                            onClick = { onRemoveApp(app) },
                            label = {
                                Text(
                                    text = app.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                AppIcon(
                                    packageName = app.packageName,
                                    iconLoader = iconLoader,
                                    sizeDp = 18
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatusPill(
    modifier: Modifier = Modifier,
    painter: Painter,
    label: String,
    highlighted: Boolean,
    onClick: (() -> Unit)? = null,
    trailingIcon: ImageVector? = null
) {
    val bg = if (highlighted) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        color = bg,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error_outline),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
