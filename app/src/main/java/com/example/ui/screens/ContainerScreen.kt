package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.CloneInstanceEntity
import com.example.data.CloneMode
import com.example.data.CloneStatus
import com.example.data.FaultType
import com.example.engine.ContainerRecoveryCommand
import com.example.ui.components.StatusPill
import com.example.ui.components.formatUptime
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ContainerScreen(
    clone: CloneInstanceEntity,
    thumbnailRefreshSec: Int,
    recoveryCommands: SharedFlow<ContainerRecoveryCommand>,
    onBack: () -> Unit,
    onRegisterActive: (String) -> Unit,
    onUnregisterActive: (String, String) -> Unit,
    onHeartbeat: (String, Long, Long, Int) -> Unit,
    onFrameCaptured: (String, Bitmap) -> Unit,
    onRenderCrash: (String) -> Unit,
    onRestartClone: (String) -> Unit,
    onSetStatus: (String, CloneStatus) -> Unit,
    onInjectFault: (String, FaultType) -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var faultMenuOpen by remember { mutableStateOf(false) }

    val startUrl = remember(clone.id, clone.mode, clone.targetUrl, clone.previewArtKey, clone.name, clone.accountLabel) {
        if (clone.cloneMode == CloneMode.WEB_URL && clone.targetUrl.startsWith("http")) {
            clone.targetUrl
        } else {
            "file:///android_asset/clone_sandbox.html" +
                "?id=${Uri.encode(clone.id)}" +
                "&name=${Uri.encode(clone.name)}" +
                "&account=${Uri.encode(clone.accountLabel)}" +
                "&art=${Uri.encode(clone.previewArtKey)}"
        }
    }

    BackHandler(onBack = onBack)

    DisposableEffect(clone.id) {
        onRegisterActive(clone.id)
        onDispose {
            onUnregisterActive(clone.id, startUrl)
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    // Listen for real auto-recovery commands emitted by WatchdogEngine
    LaunchedEffect(clone.id) {
        recoveryCommands.collect { cmd ->
            if (cmd.cloneId == clone.id) {
                webViewRef?.post {
                    if (clone.cloneMode == CloneMode.SANDBOX) {
                        webViewRef?.evaluateJavascript("window.recoverContainer && window.recoverContainer();", null)
                    } else {
                        webViewRef?.reload()
                    }
                }
            }
        }
    }

    // Periodically capture live frame bitmap for Multi-Instance Grid thumbnail + real white-screen detection
    LaunchedEffect(clone.id, thumbnailRefreshSec) {
        while (true) {
            delay((thumbnailRefreshSec.coerceIn(2, 20)) * 1000L)
            val wv = webViewRef
            if (wv != null && wv.width > 0 && wv.height > 0) {
                runCatching {
                    val bmp = Bitmap.createBitmap(
                        wv.width.coerceAtMost(720),
                        wv.height.coerceAtMost(540),
                        Bitmap.Config.ARGB_8888
                    )
                    val canvas = Canvas(bmp)
                    val scaleX = bmp.width.toFloat() / wv.width.toFloat()
                    val scaleY = bmp.height.toFloat() / wv.height.toFloat()
                    canvas.scale(scaleX, scaleY)
                    wv.draw(canvas)
                    onFrameCaptured(clone.id, bmp)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top HUD toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("container_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to grid"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = clone.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(status = clone.cloneStatus, compact = true)
                    }
                    Text(
                        text = clone.accountLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(
                        onClick = { faultMenuOpen = true },
                        modifier = Modifier.testTag("container_fault_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = "Test watchdog faults",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    DropdownMenu(
                        expanded = faultMenuOpen,
                        onDismissRequest = { faultMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Inject freeze (stalls heartbeat)") },
                            leadingIcon = { Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                            onClick = {
                                faultMenuOpen = false
                                webViewRef?.evaluateJavascript("window.triggerFreeze && window.triggerFreeze();", null)
                                onInjectFault(clone.id, FaultType.FREEZE)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Inject white screen (blank frame)") },
                            leadingIcon = { Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                            onClick = {
                                faultMenuOpen = false
                                webViewRef?.evaluateJavascript("window.triggerWhiteScreen && window.triggerWhiteScreen();", null)
                                onInjectFault(clone.id, FaultType.WHITE_SCREEN)
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Inject process crash") },
                            leadingIcon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                faultMenuOpen = false
                                onInjectFault(clone.id, FaultType.CRASH)
                            }
                        )
                    }
                }

                IconButton(
                    onClick = {
                        onRestartClone(clone.id)
                        if (clone.cloneMode == CloneMode.SANDBOX) {
                            webViewRef?.evaluateJavascript("window.recoverContainer && window.recoverContainer();", null)
                        } else {
                            webViewRef?.reload()
                        }
                    },
                    modifier = Modifier.testTag("container_restart_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Restart container"
                    )
                }
            }
        }

        // Live isolated WebView viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.allowFileAccess = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.userAgentString = settings.userAgentString + " CloneGrid/${clone.slotIndex}"

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onHeartbeat(cycles: Long, shards: Long, fps: Int) {
                                    onHeartbeat(clone.id, cycles, shards, fps)
                                }
                            },
                            "AndroidBridge"
                        )

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase() ?: return true
                                return scheme != "https" && scheme != "http" && scheme != "file"
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                onRenderCrash(clone.id)
                                return true
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        }
                        loadUrl(startUrl)
                        webViewRef = this
                    }
                }
            )
        }

        // Bottom telemetry bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip("UPTIME", formatUptime(clone.uptimeSeconds))
                    TelemetryChip("FPS", if (clone.cloneStatus == CloneStatus.RUNNING) "${clone.currentFps}" else "0")
                    TelemetryChip("HEALS", "${clone.totalRecoveries}")
                    TelemetryChip("QUOTA", "${clone.resourceProfile.ramMb / 1024}G")
                }

                IconButton(
                    onClick = {
                        val next = if (clone.cloneStatus == CloneStatus.RUNNING) {
                            CloneStatus.PAUSED
                        } else {
                            CloneStatus.RUNNING
                        }
                        onSetStatus(clone.id, next)
                        if (next == CloneStatus.PAUSED) {
                            webViewRef?.onPause()
                        } else {
                            webViewRef?.onResume()
                        }
                    },
                    modifier = Modifier.testTag("container_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (clone.cloneStatus == CloneStatus.RUNNING) {
                            Icons.Rounded.Pause
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = if (clone.cloneStatus == CloneStatus.RUNNING) "Pause" else "Resume",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.primary
        )
    }
}
