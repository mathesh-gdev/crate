package com.crate.explorer.ui.transfer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.ExplorerUiState
import com.crate.explorer.ui.explorer.ExplorerViewModel
import com.crate.explorer.ui.theme.CrateThemeTokens
import com.crate.explorer.ui.theme.crateTextFieldColors
import uniffi.rf_android_bridge.VisibilityMode
import java.util.Locale

@Composable
fun TransferScreen(
    uiState: ExplorerUiState,
    viewModel: ExplorerViewModel,
    onPickFilesForLan: () -> Unit,
) {
    val colors = CrateThemeTokens.colors
    val lan = uiState.lan
    var mode by rememberSaveable {
        mutableIntStateOf(if (lan.pendingSharePaths.isNotEmpty() || lan.incomingOffers.isNotEmpty()) 1 else 0)
    }
    var downloadUrl by remember { mutableStateOf("") }
    var directPeerAddr by remember { mutableStateOf("") }

    LaunchedEffect(lan.pendingSharePaths.size) {
        if (lan.pendingSharePaths.isNotEmpty()) {
            mode = 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.shell)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1.dp-bordered segmented mode tabs (Downloads / Ferry LAN)
        Surface(
            color = colors.frame,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val dlLabel = if (uiState.downloads.isNotEmpty()) "Downloads (${uiState.downloads.size})" else "Downloads"
                val lanActiveCount = lan.incomingOffers.size + lan.lanTransfers.count { it.doneOk == null }
                val lanLabel = if (lanActiveCount > 0) "Ferry LAN ($lanActiveCount)" else "Ferry LAN"
                listOf(
                    0 to dlLabel,
                    1 to lanLabel
                ).forEach { (idx, label) ->
                    val selected = mode == idx
                    Surface(
                        onClick = { mode = idx },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.accentSoft else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, colors.accentBorder) else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colors.accent else colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (mode == 0) {
                // Section 1: 8-Stream Download Accelerator
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Download, null, tint = colors.accent, modifier = Modifier.size(19.dp))
                                Text(
                                    "New download",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.text,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.frame,
                                    border = BorderStroke(1.dp, colors.border)
                                ) {
                                    Text(
                                        "Up to 8 streams",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = downloadUrl,
                                onValueChange = { downloadUrl = it },
                                label = { Text("Download link") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = downloadUrl.isNotBlank(),
                                onClick = {
                                    viewModel.startSegmentedDownload(downloadUrl)
                                    downloadUrl = ""
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent,
                                    disabledContainerColor = colors.elevated,
                                    disabledContentColor = colors.faint
                                ),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Text(
                                    "Download to ${viewModel.activeLocalDirOrDefault().substringAfterLast('/')}",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (uiState.downloads.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth().padding(26.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.FolderOpen, null, tint = colors.secondary, modifier = Modifier.size(36.dp))
                                Text("No downloads yet", fontWeight = FontWeight.SemiBold, color = colors.text)
                                Text("Paste a link above to save a file here.", fontSize = 13.sp, color = colors.muted)
                            }
                        }
                    }
                }

                if (uiState.downloads.isNotEmpty()) {
                    item {
                        val tasks = uiState.downloads
                        val speed = tasks.filter { !it.paused && it.phase !in setOf("completed", "failed", "cancelled") }
                            .sumOf { it.speedBps }
                        val done = tasks.count { it.phase == "completed" }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$done of ${tasks.size} complete", color = colors.text, fontWeight = FontWeight.SemiBold)
                            Text("${formatBytes(speed)}/s", color = colors.accent, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                items(uiState.downloads, key = { it.id }) { task ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            task.fileName,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = colors.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.frame,
                                            border = BorderStroke(1.dp, colors.border)
                                        ) {
                                            Text(
                                                task.phase.replaceFirstChar { it.uppercase() },
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = if (task.phase == "failed") colors.danger else colors.accent,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    val etaSuffix = if (task.etaSeconds > 0L && task.phase != "completed" && task.phase != "cancelled") {
                                        " • ETA ${formatEta(task.etaSeconds)}"
                                    } else ""
                                    val meta = if (task.totalBytes > 0) {
                                        "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)} • ${task.activeStreams}x • ${formatBytes(task.speedBps)}/s$etaSuffix"
                                    } else {
                                        formatBytes(task.downloadedBytes)
                                    }
                                    Text(
                                        meta,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        color = colors.muted
                                    )
                                }
                                if (task.phase != "completed" && task.phase != "cancelled") {
                                    IconButton(
                                        onClick = { viewModel.togglePauseDownload(task.id) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            if (task.paused || task.phase == "failed") Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                            contentDescription = if (task.paused || task.phase == "failed") "Resume" else "Pause",
                                            tint = colors.text,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    if (task.phase != "failed") {
                                        IconButton(
                                            onClick = { viewModel.cancelDownload(task.id) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Cancel",
                                                tint = colors.muted,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (task.totalBytes > 0 && task.phase != "completed" && task.phase != "cancelled") {
                                LinearProgressIndicator(
                                    progress = { (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                    color = colors.accent,
                                    trackColor = colors.border,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            task.error?.let {
                                Text(it, color = colors.danger, fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else {
                // Section 2: Ferry LAN Share (Windows <-> Android via QUIC + _crate._udp.local.)
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Share, null, tint = colors.accent, modifier = Modifier.size(19.dp))
                                Text(
                                    "Crate Ferry LAN Share",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.text,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (lan.running) colors.accentSoft else colors.frame,
                                    border = BorderStroke(1.dp, if (lan.running) colors.accentBorder else colors.border)
                                ) {
                                    Text(
                                        text = if (lan.running) "PORT ${lan.port}" else "OFFLINE",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        color = if (lan.running) colors.accent else colors.faint,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                lan.statusReason,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = if (lan.statusReady) colors.accent else colors.muted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { if (lan.running) viewModel.stopLanNode() else viewModel.startLanNode() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (lan.running) colors.danger else colors.accent,
                                        contentColor = colors.onAccent
                                    ),
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                ) {
                                    Text(
                                        if (lan.running) "Stop Ferry" else "Start Ferry LAN",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (lan.running) {
                                    OutlinedButton(
                                        onClick = { viewModel.refreshLanPeers() },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.border),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = colors.elevated,
                                            contentColor = colors.text
                                        ),
                                        modifier = Modifier.heightIn(min = 44.dp)
                                    ) {
                                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Scan")
                                    }
                                }
                            }

                            // 1.dp-bordered visibility segmented selector
                            Surface(
                                color = colors.frame,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        VisibilityMode.EVERYONE to "Everyone",
                                        VisibilityMode.TRUSTED to "Trusted Only",
                                        VisibilityMode.OFF to "Hidden"
                                    ).forEach { (vis, label) ->
                                        val selected = lan.visibility == vis
                                        Surface(
                                            onClick = { viewModel.setLanVisibility(vis) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) colors.accentSoft else Color.Transparent,
                                            border = if (selected) BorderStroke(1.dp, colors.accentBorder) else null,
                                            modifier = Modifier.weight(1f).heightIn(min = 38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                                Text(
                                                    text = label,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (selected) colors.accent else colors.muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val queuedCount = if (lan.pendingSharePaths.isNotEmpty()) lan.pendingSharePaths.size
                            else viewModel.selectedLocalPathsInActivePane().size
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (queuedCount > 0) "Ready to send $queuedCount file(s)/folder(s)."
                                    else "Select in Explorer or pick files directly.",
                                    fontSize = 12.sp,
                                    color = if (queuedCount > 0) colors.text else colors.muted,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onPickFilesForLan,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.elevated,
                                        contentColor = colors.text
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pick", fontSize = 12.sp)
                                }
                                if (lan.pendingSharePaths.isNotEmpty()) {
                                    TextButton(onClick = { viewModel.clearPendingSharePaths() }) {
                                        Text("Clear", color = colors.muted, fontSize = 12.sp)
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = directPeerAddr,
                                    onValueChange = { directPeerAddr = it },
                                    label = { Text("Direct IP:port (optional)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    textStyle = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    colors = crateTextFieldColors(colors),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    enabled = directPeerAddr.isNotBlank(),
                                    onClick = {
                                        val items = lan.pendingSharePaths.ifEmpty { viewModel.selectedLocalPathsInActivePane() }
                                        viewModel.sendToAddress(directPeerAddr, items)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (directPeerAddr.isNotBlank()) colors.accentBorder else colors.border
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.elevated,
                                        contentColor = colors.text,
                                        disabledContainerColor = colors.frame,
                                        disabledContentColor = colors.faint
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Send", fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                // Incoming Offers
                items(lan.incomingOffers, key = { it.id.toLong() }) { offer ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accentBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Incoming from ${offer.peerName}", fontWeight = FontWeight.SemiBold, color = colors.text)
                            Text(
                                "${offer.itemNames.joinToString(", ")} (${formatBytes(offer.totalBytes.toLong())})",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = colors.muted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.acceptOffer(offer.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Accept", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.rejectOffer(offer.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.elevated, contentColor = colors.text),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Reject")
                                }
                            }
                        }
                    }
                }

                // Discovered Peers
                items(lan.peers, key = { it.id }) { peer ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.Computer, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.name, fontWeight = FontWeight.Medium, color = colors.text, fontSize = 13.sp)
                                Text(
                                    "${peer.os.uppercase(Locale.ROOT)} • ${if (peer.trusted) "TRUSTED" else "NOT PAIRED"}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = if (peer.trusted) colors.accent else colors.muted
                                )
                            }
                            if (!peer.trusted) {
                                OutlinedButton(
                                    onClick = { viewModel.pairPeer(peer.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.elevated, contentColor = colors.text),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text("Pair", fontSize = 12.sp)
                                }
                            }
                            Button(
                                onClick = {
                                    val items = lan.pendingSharePaths.ifEmpty { viewModel.selectedLocalPathsInActivePane() }
                                    viewModel.sendToPeer(peer.id, items)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Text("Send", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Active LAN Transfer Items
                items(lan.lanTransfers, key = { it.id }) { tr ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(tr.label, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = colors.text)
                            Text(
                                "${formatBytes(tr.done)} / ${formatBytes(tr.total)} ${tr.message}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = colors.muted
                            )
                            if (tr.total > 0 && tr.doneOk == null) {
                                LinearProgressIndicator(
                                    progress = { (tr.done.toFloat() / tr.total.toFloat()).coerceIn(0f, 1f) },
                                    color = colors.accent,
                                    trackColor = colors.border,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val h = s / 3600L
    val m = (s % 3600L) / 60L
    val rem = s % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, rem)
    } else {
        String.format(Locale.US, "%02d:%02d", m, rem)
    }
}
