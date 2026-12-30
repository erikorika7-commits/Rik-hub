package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CloneInstanceEntity
import com.example.data.CloneStatus
import com.example.data.CloudHostEntity
import com.example.data.DeviceTelemetry
import com.example.data.FaultType
import com.example.data.WatchdogPulse
import com.example.ui.CloneFilter
import com.example.ui.components.CloneThumbnailViewport
import com.example.ui.components.OpsMetricTile
import com.example.ui.components.StatusPill
import com.example.ui.components.formatUptime
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun GridScreen(
    clones: List<CloneInstanceEntity>,
    hosts: List<CloudHostEntity>,
    telemetry: DeviceTelemetry,
    watchdogPulse: WatchdogPulse,
    selectedFilter: CloneFilter,
    isGridLayout: Boolean,
    globalWatchdogEnabled: Boolean,
    onSelectFilter: (CloneFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onLaunchClone: (CloneInstanceEntity) -> Unit,
    onEditClone: (CloneInstanceEntity) -> Unit,
    onCreateClone: () -> Unit,
    onSetStatus: (String, CloneStatus) -> Unit,
    onRestartClone: (String) -> Unit,
    onDeleteClone: (String) -> Unit,
    onInjectFault: (String, FaultType) -> Unit,
    onStartAll: () -> Unit,
    onPauseAll: () -> Unit,
    onHealthSweep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hostMap = remember(hosts) { hosts.associateBy { it.id } }

    val filteredClones = remember(clones, selectedFilter, hostMap) {
        when (selectedFilter) {
            CloneFilter.ALL -> clones
            CloneFilter.RUNNING -> clones.filter { it.cloneStatus == CloneStatus.RUNNING }
            CloneFilter.ISSUES -> clones.filter { it.cloneStatus.isIssue }
            CloneFilter.CLOUD -> clones.filter { hostMap[it.nodeId]?.isLocal == false }
            CloneFilter.STOPPED -> clones.filter {
                it.cloneStatus == CloneStatus.PAUSED || it.cloneStatus == CloneStatus.STOPPED
            }
        }
    }

    val runningCount = clones.count { it.cloneStatus == CloneStatus.RUNNING }
    val issueCount = clones.count { it.cloneStatus.isIssue }
    val totalRecoveries = clones.sumOf { it.totalRecoveries }
    val usedGb = String.format(Locale.US, "%.1f", telemetry.usedRamMb / 1024f)
    val totalGb = String.format(Locale.US, "%.1f", telemetry.totalRamMb / 1024f)

    LazyVerticalGrid(
        columns = if (isGridLayout) GridCells.Adaptive(minSize = 166.dp) else GridCells.Fixed(1),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("clone_grid_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (globalWatchdogEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                            )
                            Text(
                                text = watchdogPulse.lastMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onHealthSweep,
                            modifier = Modifier.testTag("header_health_sweep_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HealthAndSafety,
                                contentDescription = stringResource(R.string.action_health_sweep),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onToggleLayout,
                            modifier = Modifier.testTag("toggle_layout_button")
                        ) {
                            Icon(
                                imageVector = if (isGridLayout) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                contentDescription = if (isGridLayout) "Switch to list view" else "Switch to grid view",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Telemetry summary strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OpsMetricTile(
                        label = "Active",
                        value = "$runningCount/${clones.size}",
                        icon = Icons.Rounded.PlayArrow,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    OpsMetricTile(
                        label = if (issueCount > 0) "Issues" else "Auto-Heal",
                        value = if (issueCount > 0) "$issueCount alert" else "$totalRecoveries fixed",
                        icon = if (issueCount > 0) Icons.Rounded.ErrorOutline else Icons.Rounded.Shield,
                        accent = if (issueCount > 0) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OpsMetricTile(
                        label = "Device RAM",
                        value = if (telemetry.totalRamMb > 0) "$usedGb/${totalGb}G" else "--",
                        icon = Icons.Rounded.Memory,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Filter chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(CloneFilter.entries) { filter ->
                        val count = when (filter) {
                            CloneFilter.ALL -> clones.size
                            CloneFilter.RUNNING -> runningCount
                            CloneFilter.ISSUES -> issueCount
                            CloneFilter.CLOUD -> clones.count { hostMap[it.nodeId]?.isLocal == false }
                            CloneFilter.STOPPED -> clones.count {
                                it.cloneStatus == CloneStatus.PAUSED || it.cloneStatus == CloneStatus.STOPPED
                            }
                        }
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(filter) },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                        )
                    }
                }

                // Batch actions row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onStartAll,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("batch_start_all_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_start_all),
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    OutlinedButton(
                        onClick = onPauseAll,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("batch_pause_all_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(
                            Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_pause_all),
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        if (filteredClones.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyClonesCard(
                    hasAnyClones = clones.isNotEmpty(),
                    onCreateClone = onCreateClone,
                    onResetFilter = { onSelectFilter(CloneFilter.ALL) }
                )
            }
        } else {
            items(filteredClones, key = { it.id }) { clone ->
                val isCloudNode = hostMap[clone.nodeId]?.isLocal == false
                val nodeLabel = if (isCloudNode) {
                    hostMap[clone.nodeId]?.region ?: "Cloud"
                } else {
                    "Local"
                }
                if (isGridLayout) {
                    CloneGridCard(
                        clone = clone,
                        isCloudNode = isCloudNode,
                        nodeLabel = nodeLabel,
                        onLaunch = { onLaunchClone(clone) },
                        onToggleRunPause = {
                            val next = if (clone.cloneStatus == CloneStatus.RUNNING) {
                                CloneStatus.PAUSED
                            } else {
                                CloneStatus.RUNNING
                            }
                            onSetStatus(clone.id, next)
                        },
                        onRestart = { onRestartClone(clone.id) },
                        onEdit = { onEditClone(clone) },
                        onDelete = { onDeleteClone(clone.id) },
                        onInjectFault = { fault -> onInjectFault(clone.id, fault) }
                    )
                } else {
                    CloneListRowCard(
                        clone = clone,
                        isCloudNode = isCloudNode,
                        nodeLabel = nodeLabel,
                        onLaunch = { onLaunchClone(clone) },
                        onToggleRunPause = {
                            val next = if (clone.cloneStatus == CloneStatus.RUNNING) {
                                CloneStatus.PAUSED
                            } else {
                                CloneStatus.RUNNING
                            }
                            onSetStatus(clone.id, next)
                        },
                        onRestart = { onRestartClone(clone.id) },
                        onEdit = { onEditClone(clone) },
                        onDelete = { onDeleteClone(clone.id) },
                        onInjectFault = { fault -> onInjectFault(clone.id, fault) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CloneGridCard(
    clone: CloneInstanceEntity,
    isCloudNode: Boolean,
    nodeLabel: String,
    onLaunch: () -> Unit,
    onToggleRunPause: () -> Unit,
    onRestart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onInjectFault: (FaultType) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val status = clone.cloneStatus
    val borderColor = when {
        status == CloneStatus.CRASHED -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        status.isIssue -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
        status == CloneStatus.RUNNING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clone_card_${clone.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column {
            // Live thumbnail viewport (tapping launches container)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clickable(onClick = onLaunch)
            ) {
                CloneThumbnailViewport(
                    clone = clone,
                    modifier = Modifier.fillMaxSize()
                )

                // Top overlay bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(status = status, compact = true)
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isCloudNode) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                            } else {
                                Color.White.copy(alpha = 0.2f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (isCloudNode) Icons.Rounded.Cloud else Icons.Rounded.PhoneAndroid,
                                contentDescription = nodeLabel,
                                tint = if (isCloudNode) MaterialTheme.colorScheme.secondary else Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = nodeLabel.take(6).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Bottom overlay: Clone name + FPS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = clone.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = clone.accountLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (status == CloneStatus.RUNNING) "${clone.currentFps} FPS" else "-- FPS",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (status == CloneStatus.RUNNING) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Telemetry footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatUptime(clone.uptimeSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (clone.totalRecoveries > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Autorenew,
                                contentDescription = "Recoveries",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "${clone.totalRecoveries}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = "${clone.resourceProfile.ramMb / 1024}GB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Action strip (48.dp touch targets preserved)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onLaunch,
                    modifier = Modifier.testTag("launch_clone_${clone.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Launch ${clone.name}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleRunPause,
                    modifier = Modifier.testTag("toggle_clone_${clone.id}")
                ) {
                    Icon(
                        imageVector = if (status == CloneStatus.RUNNING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (status == CloneStatus.RUNNING) "Pause ${clone.name}" else "Start ${clone.name}",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("menu_clone_${clone.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options for ${clone.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    CloneOverflowMenu(
                        expanded = menuExpanded,
                        onDismiss = { menuExpanded = false },
                        onRestart = onRestart,
                        onEdit = onEdit,
                        onDelete = onDelete,
                        onInjectFault = onInjectFault
                    )
                }
            }
        }
    }
}

@Composable
private fun CloneListRowCard(
    clone: CloneInstanceEntity,
    isCloudNode: Boolean,
    nodeLabel: String,
    onLaunch: () -> Unit,
    onToggleRunPause: () -> Unit,
    onRestart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onInjectFault: (FaultType) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val status = clone.cloneStatus
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLaunch)
            .testTag("clone_row_${clone.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .aspectRatio(4f / 3f)
            ) {
                CloneThumbnailViewport(clone = clone, modifier = Modifier.fillMaxSize())
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = clone.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(status = status, compact = true)
                }
                Text(
                    text = clone.accountLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatUptime(clone.uptimeSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isCloudNode) "Cloud • $nodeLabel" else "Local • ${clone.resourceProfile.ramMb / 1024}GB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleRunPause) {
                    Icon(
                        imageVector = if (status == CloneStatus.RUNNING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (status == CloneStatus.RUNNING) "Pause" else "Start"
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options"
                        )
                    }
                    CloneOverflowMenu(
                        expanded = menuExpanded,
                        onDismiss = { menuExpanded = false },
                        onRestart = onRestart,
                        onEdit = onEdit,
                        onDelete = onDelete,
                        onInjectFault = onInjectFault
                    )
                }
            }
        }
    }
}

@Composable
private fun CloneOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRestart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onInjectFault: (FaultType) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Restart container") },
            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
            onClick = { onDismiss(); onRestart() }
        )
        DropdownMenuItem(
            text = { Text("Edit configuration") },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            onClick = { onDismiss(); onEdit() }
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Test freeze fault") },
            leadingIcon = { Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
            onClick = { onDismiss(); onInjectFault(FaultType.FREEZE) }
        )
        DropdownMenuItem(
            text = { Text("Test white screen") },
            leadingIcon = { Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
            onClick = { onDismiss(); onInjectFault(FaultType.WHITE_SCREEN) }
        )
        DropdownMenuItem(
            text = { Text("Test process crash") },
            leadingIcon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onInjectFault(FaultType.CRASH) }
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Delete clone", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete() }
        )
    }
}

@Composable
private fun EmptyClonesCard(
    hasAnyClones: Boolean,
    onCreateClone: () -> Unit,
    onResetFilter: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_clones) else null
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_empty_clones,
                contentDescription = "Empty clone containers illustration",
                placeholder = previewPainter,
                error = previewPainter,
                modifier = Modifier
                    .size(164.dp)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop
            )
            Text(
                text = if (hasAnyClones) "No clones match this filter" else stringResource(R.string.empty_clones_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasAnyClones) {
                    "Switch back to All to view every isolated container on this device."
                } else {
                    stringResource(R.string.empty_clones_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = if (hasAnyClones) onResetFilter else onCreateClone,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (hasAnyClones) Icons.Rounded.Refresh else Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (hasAnyClones) "Show all clones" else stringResource(R.string.action_new_clone))
            }
        }
    }
}
