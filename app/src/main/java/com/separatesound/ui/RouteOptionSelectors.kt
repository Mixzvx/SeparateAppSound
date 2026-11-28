package com.separatesound.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.separatesound.R
import com.separatesound.data.ExternalOutputMode
import com.separatesound.data.MicDeviceInfo
import com.separatesound.data.MicScope
import com.separatesound.data.RoutingDirection
import com.separatesound.data.ServiceStatus
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> EnumSegmentedRow(
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { idx, (value, labelRes) ->
            val compact = options.size >= 4
            SegmentedButton(
                selected = selected == value,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                icon = {
                    if (!compact) {
                        SegmentedButtonDefaults.Icon(selected == value)
                    }
                }
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun OutputModeSelector(
    selectedMode: ExternalOutputMode,
    onSelectOutputMode: (ExternalOutputMode) -> Unit,
    showDescription: Boolean = true
) {
    val options = remember {
        listOf(
            ExternalOutputMode.BLUETOOTH_ONLY to R.string.mode_bt_only,
            ExternalOutputMode.ALL_EXTERNAL to R.string.mode_all_external
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        EnumSegmentedRow(
            options = options,
            selected = selectedMode,
            onSelect = onSelectOutputMode
        )
        if (showDescription) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (selectedMode == ExternalOutputMode.BLUETOOTH_ONLY) {
                        R.string.mode_bt_only_desc
                    } else {
                        R.string.mode_all_external_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RoutingDirectionSelector(
    selectedDirection: RoutingDirection,
    onSelectDirection: (RoutingDirection) -> Unit,
    showDescription: Boolean = true
) {
    val options = remember {
        listOf(
            RoutingDirection.EXTERNAL_DEFAULT to R.string.direction_ext_default,
            RoutingDirection.PHONE_DEFAULT to R.string.direction_phone_default
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        EnumSegmentedRow(
            options = options,
            selected = selectedDirection,
            onSelect = onSelectDirection
        )
        if (showDescription) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (selectedDirection == RoutingDirection.EXTERNAL_DEFAULT) {
                        R.string.direction_ext_default_desc
                    } else {
                        R.string.direction_phone_default_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveMicSelector(
    selectedMicKey: String?,
    micScope: MicScope,
    availableMics: List<MicDeviceInfo>,
    onSelectMicKey: (String?) -> Unit,
    onSelectMicScope: (MicScope) -> Unit,
    compact: Boolean = false
) {
    val activeMic = availableMics.firstOrNull { it.key == selectedMicKey }
    val scopeOptions = remember {
        listOf(
            MicScope.ALL to R.string.mic_scope_all,
            MicScope.MEDIA_ONLY to R.string.mic_scope_media_only
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.option_active_mic_title),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = if (compact) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(if (compact) 6.dp else 8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = selectedMicKey.isNullOrBlank(),
                onClick = { onSelectMicKey(null) },
                label = {
                    Text(
                        text = stringResource(R.string.mic_auto),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
            availableMics.forEach { mic ->
                FilterChip(
                    selected = selectedMicKey == mic.key,
                    onClick = { onSelectMicKey(mic.key) },
                    label = {
                        Text(
                            text = mic.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        if (!selectedMicKey.isNullOrBlank() && activeMic == null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.mic_disconnected_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        } else if (!compact) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (selectedMicKey.isNullOrBlank() || activeMic == null) {
                    stringResource(R.string.mic_auto_desc)
                } else {
                    stringResource(R.string.mic_active_desc, activeMic.name)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!selectedMicKey.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))
            if (!compact) {
                Text(
                    text = stringResource(R.string.mic_scope_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            EnumSegmentedRow(
                options = scopeOptions,
                selected = micScope,
                onSelect = onSelectMicScope
            )
            if (!compact) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        if (micScope == MicScope.ALL) {
                            R.string.mic_scope_all_desc
                        } else {
                            R.string.mic_scope_media_only_desc
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun LiveVolumeSlidersSection(
    status: ServiceStatus,
    onChangeSpeakerVolume: (Int) -> Unit,
    onChangeExternalVolume: (Int) -> Unit
) {
    val externalName = status.externalDevices.firstOrNull()?.name
        ?: stringResource(R.string.volume_external_fallback)
    val canControlSpeaker = status.routingActive && status.volumes.speakerSupported
    val canControlExternal = status.externalDevices.isNotEmpty() || status.volumes.externalSupported

    when {
        !canControlSpeaker && !canControlExternal -> {
            Text(
                text = stringResource(R.string.volume_waiting_active),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        else -> {
            if (canControlExternal) {
                LiveThrottledVolumeSlider(
                    label = externalName,
                    externalPercent = status.volumes.externalPercent,
                    onCommitPercent = onChangeExternalVolume
                )
            }
            if (canControlSpeaker) {
                if (canControlExternal) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                LiveThrottledVolumeSlider(
                    label = stringResource(R.string.volume_speaker_label),
                    externalPercent = status.volumes.speakerPercent,
                    onCommitPercent = onChangeSpeakerVolume
                )
            } else if (status.routingActive && !status.volumes.speakerSupported) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.volume_unsupported),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LiveThrottledVolumeSlider(
    label: String,
    externalPercent: Int,
    onCommitPercent: (Int) -> Unit
) {
    var draft by remember { mutableFloatStateOf(externalPercent.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var lastDispatchMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(externalPercent) {
        if (!isDragging) {
            draft = externalPercent.toFloat()
        }
    }

    DeviceVolumeSlider(
        label = label,
        value = draft,
        onValueChange = { next ->
            isDragging = true
            draft = next
            val now = SystemClock.elapsedRealtime()
            if (now - lastDispatchMs >= 75L) {
                lastDispatchMs = now
                onCommitPercent(next.roundToInt())
            }
        },
        onValueChangeFinished = {
            isDragging = false
            onCommitPercent(draft.roundToInt())
        }
    )
}

@Composable
fun DeviceVolumeSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${value.roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(0f, 100f),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..100f
        )
    }
}
