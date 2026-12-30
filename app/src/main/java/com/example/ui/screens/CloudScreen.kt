package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CloneInstanceEntity
import com.example.data.CloudHostEntity
import com.example.data.DeviceTelemetry
import com.example.data.HostStatus
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryMiniBar
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun CloudScreen(
    hosts: List<CloudHostEntity>,
    clones: List<CloneInstanceEntity>,
    telemetry: DeviceTelemetry,
    pingingHostIds: Set<String>,
    onAddHost: (name: String, endpointUrl: String, region: String, maxSlots: Int) -> Unit,
    onPingHost: (String) -> Unit,
    onDeleteHost: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val remoteHosts = remember(hosts) { hosts.filterNot { it.isLocal } }
    val localHost = remember(hosts) { hosts.firstOrNull { it.isLocal } }
    val assignedCountByHost = remember(clones) {
        clones.groupingBy { it.nodeId }.eachCount()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("cloud_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Cloud Hosts",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Hero banner with generated cloud cluster artwork
        item {
            val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_cloud_hero) else null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.large)
            ) {
                AsyncImage(
                    model = R.drawable.img_cloud_hero,
                    contentDescription = "Cloud container cluster",
                    placeholder = previewPainter,
                    error = previewPainter,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.18f),
                                    Color.Black.copy(alpha = 0.82f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (remoteHosts.isEmpty()) "Local Sandbox Mode" else "${remoteHosts.size} Remote Host(s)",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.cloud_local_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                }
            }
        }

        // Real hardware telemetry for This Device
        item {
            val localAssigned = localHost?.let { assignedCountByHost[it.id] ?: 0 } ?: clones.size
            val localCapacity = localHost?.maxSlots ?: 6
            val usedGb = String.format(Locale.US, "%.1f", telemetry.usedRamMb / 1024f)
            val totalGb = String.format(Locale.US, "%.1f", telemetry.totalRamMb / 1024f)

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "This Device (On-Device Sandbox)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${telemetry.cpuCores} CPU cores • $localAssigned/$localCapacity clone slots",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // RAM meter
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                                Text("System RAM", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = "$usedGb / $totalGb GB (${(telemetry.ramUsageFraction * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        TelemetryMiniBar(
                            fraction = telemetry.ramUsageFraction,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    // Slot capacity meter
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Container slots", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = "$localAssigned / $localCapacity assigned",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        TelemetryMiniBar(
                            fraction = localAssigned.toFloat() / localCapacity.coerceAtLeast(1).toFloat(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Real battery & thermal readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${telemetry.batteryPercent}%${if (telemetry.isCharging) " • Charging" else ""}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Temp: ${String.format(Locale.US, "%.1f°C", telemetry.batteryTempC)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (telemetry.batteryTempC >= 40f) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Remote cloud hosts section
        item {
            SectionHeader(
                title = "Remote Cloud Endpoints",
                subtitle = "Probe real HTTPS host latency & assign clones",
                trailing = {
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_cloud_host_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Host")
                    }
                }
            )
        }

        if (remoteHosts.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cloud,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No remote cloud hosts configured",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Connect your own self-hosted Android container gateway (e.g., Redroid/Waydroid API) via HTTPS to check live latency and route clone profiles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(remoteHosts, key = { it.id }) { host ->
                RemoteCloudHostCard(
                    host = host,
                    assignedCount = assignedCountByHost[host.id] ?: 0,
                    isPinging = host.id in pingingHostIds,
                    onPing = { onPingHost(host.id) },
                    onDelete = { onDeleteHost(host.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddCloudHostDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, url, region, maxSlots ->
                onAddHost(name, url, region, maxSlots)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun RemoteCloudHostCard(
    host: CloudHostEntity,
    assignedCount: Int,
    isPinging: Boolean,
    onPing: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (host.hostStatus) {
        HostStatus.ONLINE -> MaterialTheme.colorScheme.primary
        HostStatus.UNREACHABLE -> MaterialTheme.colorScheme.error
        HostStatus.LOCAL -> MaterialTheme.colorScheme.secondary
        HostStatus.UNCONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cloud_host_card_${host.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(host.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = host.endpointUrl,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (host.lastLatencyMs != null) {
                            "${host.hostStatus.label} • ${host.lastLatencyMs}ms"
                        } else {
                            host.hostStatus.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            TelemetryMiniBar(
                fraction = assignedCount.toFloat() / host.maxSlots.coerceAtLeast(1).toFloat(),
                color = MaterialTheme.colorScheme.secondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${host.region} • $assignedCount/${host.maxSlots} slots",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = buildString {
                            append(host.notes)
                            host.lastCheckedMillis?.let {
                                append(" • ")
                                append(formatRelativeTime(it))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onPing,
                        enabled = !isPinging,
                        modifier = Modifier.testTag("ping_host_${host.id}")
                    ) {
                        if (isPinging) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Ping")
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_host_${host.id}")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete host",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCloudHostDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, endpointUrl: String, region: String, maxSlots: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var endpointUrl by remember { mutableStateOf("https://") }
    var region by remember { mutableStateOf("Self-hosted") }
    var maxSlotsText by remember { mutableStateOf("8") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Cloud Host") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Add a reachable HTTPS endpoint for a remote Android container host. CloneGrid verifies connectivity with a live HTTP HEAD ping.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Host name") },
                    placeholder = { Text("Home Redroid Node") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("Endpoint URL") },
                    placeholder = { Text("https://node.example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = region,
                        onValueChange = { region = it },
                        label = { Text("Region") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxSlotsText,
                        onValueChange = { maxSlotsText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Slots") },
                        singleLine = true,
                        modifier = Modifier.width(82.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val slots = maxSlotsText.toIntOrNull()?.coerceIn(1, 64) ?: 8
                    onAdd(name, endpointUrl, region, slots)
                },
                enabled = endpointUrl.trim().length > 8
            ) {
                Text("Add & Ping")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
