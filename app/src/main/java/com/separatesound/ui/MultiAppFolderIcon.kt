package com.separatesound.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.separatesound.data.AppEntry

/**
 * Xiaomi enlarged-folder style thumbnail for multiple selected apps:
 * - 2 apps: centered 1x2
 * - 3-4 apps: 2x2 grid
 * - 5+ apps: 3 primary slots + 2x2 mini-grid in the 4th quadrant
 */
@Composable
internal fun MultiAppFolderIcon(
    apps: List<AppEntry>,
    iconLoader: (String) -> Drawable?,
    sizeDp: Int = 48
) {
    val containerRadius = (sizeDp * 0.25f).dp
    val padDp = 4
    val gapDp = 3
    val innerDp = (sizeDp - padDp * 2).coerceAtLeast(16)
    val cellDp = ((innerDp - gapDp) / 2f).toInt().coerceAtLeast(8)

    Surface(
        modifier = Modifier.size(sizeDp.dp),
        shape = RoundedCornerShape(containerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(
            0.75.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padDp.dp),
            contentAlignment = Alignment.Center
        ) {
            when (apps.size) {
                0 -> Unit
                1 -> AppIcon(
                    packageName = apps[0].packageName,
                    iconLoader = iconLoader,
                    sizeDp = innerDp
                )
                2 -> Row(
                    horizontalArrangement = Arrangement.spacedBy(gapDp.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FolderMiniAppIcon(apps[0].packageName, iconLoader, cellDp, cornerDp = 5)
                    FolderMiniAppIcon(apps[1].packageName, iconLoader, cellDp, cornerDp = 5)
                }
                3, 4 -> Column(verticalArrangement = Arrangement.spacedBy(gapDp.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gapDp.dp)) {
                        FolderMiniAppIcon(apps[0].packageName, iconLoader, cellDp, cornerDp = 5)
                        FolderMiniAppIcon(apps[1].packageName, iconLoader, cellDp, cornerDp = 5)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(gapDp.dp)) {
                        FolderMiniAppIcon(apps[2].packageName, iconLoader, cellDp, cornerDp = 5)
                        if (apps.size >= 4) {
                            FolderMiniAppIcon(apps[3].packageName, iconLoader, cellDp, cornerDp = 5)
                        } else {
                            Spacer(modifier = Modifier.size(cellDp.dp))
                        }
                    }
                }
                else -> {
                    val subGapDp = 1.5f
                    val subCellDp = ((cellDp - subGapDp) / 2f).toInt().coerceAtLeast(4)
                    val miniApps = apps.drop(3).take(4)
                    Column(verticalArrangement = Arrangement.spacedBy(gapDp.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gapDp.dp)) {
                            FolderMiniAppIcon(apps[0].packageName, iconLoader, cellDp, cornerDp = 5)
                            FolderMiniAppIcon(apps[1].packageName, iconLoader, cellDp, cornerDp = 5)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(gapDp.dp)) {
                            FolderMiniAppIcon(apps[2].packageName, iconLoader, cellDp, cornerDp = 5)
                            Box(
                                modifier = Modifier.size(cellDp.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(subGapDp.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(subGapDp.dp)) {
                                        FolderMiniAppIcon(miniApps[0].packageName, iconLoader, subCellDp, cornerDp = 2)
                                        if (miniApps.size >= 2) {
                                            FolderMiniAppIcon(miniApps[1].packageName, iconLoader, subCellDp, cornerDp = 2)
                                        } else {
                                            Spacer(modifier = Modifier.size(subCellDp.dp))
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(subGapDp.dp)) {
                                        if (miniApps.size >= 3) {
                                            FolderMiniAppIcon(miniApps[2].packageName, iconLoader, subCellDp, cornerDp = 2)
                                        } else {
                                            Spacer(modifier = Modifier.size(subCellDp.dp))
                                        }
                                        if (miniApps.size >= 4) {
                                            FolderMiniAppIcon(miniApps[3].packageName, iconLoader, subCellDp, cornerDp = 2)
                                        } else {
                                            Spacer(modifier = Modifier.size(subCellDp.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderMiniAppIcon(
    packageName: String,
    iconLoader: (String) -> Drawable?,
    sizeDp: Int,
    cornerDp: Int
) {
    AppIcon(
        packageName = packageName,
        iconLoader = iconLoader,
        sizeDp = sizeDp,
        cornerRadiusDp = cornerDp
    )
}
