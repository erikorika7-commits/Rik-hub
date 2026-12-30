package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppDatabase
import com.example.data.CloneInstanceEntity
import com.example.data.CloneMode
import com.example.data.CloudHostEntity
import com.example.data.ResourceProfile
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloneEditorSheet(
    editingClone: CloneInstanceEntity?,
    nextSlotIndex: Int,
    hosts: List<CloudHostEntity>,
    defaultFreezeTimeoutSec: Int,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        accountLabel: String,
        mode: CloneMode,
        targetUrl: String,
        nodeId: String,
        profile: ResourceProfile,
        autoRecoveryEnabled: Boolean,
        freezeTimeoutSec: Int,
        previewArtKey: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(editingClone) {
        mutableStateOf(editingClone?.name ?: "Clone $nextSlotIndex")
    }
    var accountLabel by remember(editingClone) {
        mutableStateOf(editingClone?.accountLabel ?: "Account #$nextSlotIndex")
    }
    var mode by remember(editingClone) {
        mutableStateOf(editingClone?.cloneMode ?: CloneMode.SANDBOX)
    }
    var targetUrl by remember(editingClone) {
        mutableStateOf(editingClone?.targetUrl ?: "")
    }
    var nodeId by remember(editingClone) {
        mutableStateOf(editingClone?.nodeId ?: AppDatabase.LOCAL_NODE_ID)
    }
    var profile by remember(editingClone) {
        mutableStateOf(editingClone?.resourceProfile ?: ResourceProfile.LIGHT)
    }
    var autoRecovery by remember(editingClone) {
        mutableStateOf(editingClone?.autoRecoveryEnabled ?: true)
    }
    var freezeTimeout by remember(editingClone) {
        mutableFloatStateOf((editingClone?.freezeTimeoutSec ?: defaultFreezeTimeoutSec).toFloat())
    }
    var artKey by remember(editingClone) {
        mutableStateOf(editingClone?.previewArtKey ?: if (nextSlotIndex % 2 == 0) "rpg" else "idle")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingClone == null) "Create Clone Container" else "Edit ${editingClone.name}",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Instance name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_clone_name")
            )

            OutlinedTextField(
                value = accountLabel,
                onValueChange = { accountLabel = it },
                label = { Text("Isolated account label") },
                placeholder = { Text("e.g., Main RPG, Alt #2") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_account_label")
            )

            // Mode selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Container runtime",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CloneMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label) }
                        )
                    }
                }
            }

            if (mode == CloneMode.WEB_URL) {
                OutlinedTextField(
                    value = targetUrl,
                    onValueChange = { targetUrl = it },
                    label = { Text("Web app or cloud game URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_target_url")
                )
            }

            // Preview theme art picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Preview backdrop",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("rpg" to R.drawable.img_clone_thumb_rpg, "idle" to R.drawable.img_clone_thumb_idle)
                        .forEach { (key, resId) ->
                            val selected = artKey == key
                            val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { artKey = key },
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                            ) {
                                AsyncImage(
                                    model = resId,
                                    contentDescription = "$key thumbnail theme",
                                    placeholder = previewPainter,
                                    error = previewPainter,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(MaterialTheme.shapes.medium),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                }
            }

            // Resource profile selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Resource quota",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResourceProfile.entries.forEach { p ->
                        FilterChip(
                            selected = profile == p,
                            onClick = { profile = p },
                            label = { Text("${p.ramMb / 1024}GB") }
                        )
                    }
                }
                Text(
                    text = profile.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Host node selector
            if (hosts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Execution host",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    hosts.forEach { host ->
                        val selected = nodeId == host.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { nodeId = host.id },
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(host.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        host.region,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = host.hostStatus.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Auto-recovery toggle & timeout
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-recovery watchdog", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Auto-restart on freeze, white screen, or crash",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoRecovery, onCheckedChange = { autoRecovery = it })
                    }
                    if (autoRecovery) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Freeze timeout",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${freezeTimeout.roundToInt()}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = freezeTimeout,
                            onValueChange = { freezeTimeout = it },
                            valueRange = 8f..60f
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            editingClone?.id,
                            name,
                            accountLabel,
                            mode,
                            targetUrl,
                            nodeId,
                            profile,
                            autoRecovery,
                            freezeTimeout.roundToInt(),
                            artKey
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_save_clone")
                ) {
                    Text(if (editingClone == null) "Launch Clone" else "Save")
                }
            }
        }
    }
}
