package com.separatesound.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.separatesound.R
import com.separatesound.data.AppEntry
import com.separatesound.data.ExternalOutputMode
import com.separatesound.data.MicScope
import com.separatesound.data.QuickAppCandidate
import com.separatesound.data.RoutingDirection
import com.separatesound.data.ServiceStatus
import com.separatesound.data.formatCompactSummaryLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickPanelOverlay(
    status: ServiceStatus,
    installedApps: List<AppEntry>,
    resolveLabel: (String) -> String,
    iconLoader: (String) -> Drawable?,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onPickQuickApp: (String) -> Unit,
    onPickFromList: (AppEntry) -> Unit,
    onSelectRoutingDirection: (RoutingDirection) -> Unit,
    onSelectOutputMode: (ExternalOutputMode) -> Unit,
    onSelectMicKey: (String?) -> Unit,
    onSelectMicScope: (MicScope) -> Unit,
    onChangeSpeakerVolume: (Int) -> Unit,
    onChangeExternalVolume: (Int) -> Unit
) {
    var showAllApps by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss
            )
            .navigationBarsPadding()
            .imePadding()
            .padding(14.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                QuickPanelHeader(
                    status = status,
                    onToggleEnabled = onToggleEnabled,
                    onOpenFullApp = onOpenFullApp,
                    onDismiss = onDismiss
                )

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(10.dp))

                if (showAllApps) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.quick_panel_apps_heading),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showAllApps = false }) {
                            Text(stringResource(R.string.quick_panel_hide_apps))
                        }
                    }
                    val selectedPkgs = remember(status.selectedApps) {
                        status.selectedApps.map { it.packageName }.toSet()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                    ) {
                        AppPickerSheetContent(
                            apps = installedApps,
                            selectedPackages = selectedPkgs,
                            iconLoader = iconLoader,
                            horizontalPadding = 0.dp,
                            searchBarColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            onToggle = onPickFromList
                        )
                    }
                } else {
                    val selectedPkgs = remember(status.selectedApps) {
                        status.selectedApps.map { it.packageName }.toSet()
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.quick_panel_apps_heading),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { showAllApps = true }) {
                                Text(stringResource(R.string.quick_panel_more_apps))
                            }
                        }

                        if (status.quickCandidates.isEmpty()) {
                            Text(
                                text = stringResource(R.string.quick_panel_no_candidates),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (candidate in status.quickCandidates) {
                                    QuickAppChip(
                                        candidate = candidate,
                                        label = resolveLabel(candidate.packageName),
                                        selected = candidate.packageName in selectedPkgs,
                                        iconLoader = iconLoader,
                                        onClick = { onPickQuickApp(candidate.packageName) }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        RoutingDirectionSelector(
                            selectedDirection = status.routingDirection,
                            onSelectDirection = onSelectRoutingDirection,
                            showDescription = false
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        OutputModeSelector(
                            selectedMode = status.outputMode,
                            onSelectOutputMode = onSelectOutputMode,
                            showDescription = false
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        ActiveMicSelector(
                            selectedMicKey = status.selectedMicKey,
                            micScope = status.micScope,
                            availableMics = status.availableMics,
                            onSelectMicKey = onSelectMicKey,
                            onSelectMicScope = onSelectMicScope,
                            compact = true
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.quick_panel_volumes_heading),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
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
}

@Composable
private fun QuickPanelHeader(
    status: ServiceStatus,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenFullApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val extName = status.externalDevices.firstOrNull()?.name
        ?: stringResource(R.string.volume_external_fallback)
    val appsLabel = status.selectedApps.formatCompactSummaryLabel(stringResource(R.string.app_name))
    val subtitle = when {
        status.routingActive -> stringResource(
            R.string.tile_sub_active,
            appsLabel,
            extName
        )
        status.enabled && status.pausedForCall -> stringResource(R.string.status_paused_call_title)
        status.enabled && status.pausedForWiredPrivacy -> stringResource(R.string.status_paused_wired_title)
        status.enabled && status.externalDevices.isEmpty() -> stringResource(R.string.tile_sub_waiting)
        else -> stringResource(R.string.tile_sub_off)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.quick_panel_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (status.routingActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onOpenFullApp) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = stringResource(R.string.quick_panel_open_settings)
            )
        }
        Switch(
            checked = status.enabled,
            onCheckedChange = onToggleEnabled
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.clear_search)
            )
        }
    }
}

@Composable
private fun QuickAppChip(
    candidate: QuickAppCandidate,
    label: String,
    selected: Boolean,
    iconLoader: (String) -> Drawable?,
    onClick: () -> Unit
) {
    val badge = when {
        candidate.isPlayingAudio -> stringResource(R.string.quick_panel_badge_playing)
        candidate.isAudioSession -> stringResource(R.string.quick_panel_badge_audio)
        candidate.isForeground -> stringResource(R.string.quick_panel_badge_screen)
        else -> stringResource(R.string.quick_panel_badge_recent)
    }
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(packageName = candidate.packageName, iconLoader = iconLoader, sizeDp = 28)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (candidate.isPlayingAudio) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
