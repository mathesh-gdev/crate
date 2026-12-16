package com.crate.explorer.ui.transfer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.ExplorerUiState
import com.crate.explorer.ui.explorer.ExplorerViewModel
import uniffi.rf_android_bridge.VisibilityMode

@Composable
fun TransferScreen(
    uiState: ExplorerUiState,
    viewModel: ExplorerViewModel,
    onPickFilesForLan: () -> Unit,
) {
    val lan = uiState.lan
    var downloadUrl by remember { mutableStateOf("") }
    var directPeerAddr by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 1: 8-Stream Download Accelerator
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Download, null, tint = MaterialTheme.colorScheme.primary)
                        Text("8-Stream Download Accelerator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(
                        value = downloadUrl,
                        onValueChange = { downloadUrl = it },
                        label = { Text("Paste http:// or https:// download URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = downloadUrl.isNotBlank(),
                        onClick = {
                            viewModel.startSegmentedDownload(downloadUrl)
                            downloadUrl = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Download to ${viewModel.activeLocalDirOrDefault().substringAfterLast('/')}")
                    }
                }
            }
        }

        items(uiState.downloads, key = { it.id }) { task ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.fileName, fontWeight = FontWeight.Medium)
                            val meta = if (task.totalBytes > 0) {
                                "${task.phase} • ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)} • ${task.activeStreams}x • ${formatBytes(task.speedBps)}/s"
                            } else {
                                "${task.phase} • ${formatBytes(task.downloadedBytes)}"
                            }
                            Text(meta, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (task.phase != "completed" && task.phase != "cancelled") {
                            IconButton(onClick = { viewModel.togglePauseDownload(task.id) }) {
                                Icon(
                                    if (task.paused || task.phase == "failed") Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                    contentDescription = if (task.paused || task.phase == "failed") "Resume" else "Pause"
                                )
                            }
                            if (task.phase != "failed") {
                                IconButton(onClick = { viewModel.cancelDownload(task.id) }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Cancel")
                                }
                            }
                        }
                    }
                    if (task.totalBytes > 0 && task.phase != "completed" && task.phase != "cancelled") {
                        LinearProgressIndicator(
                            progress = { (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    task.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Section 2: Ferry LAN Share (Windows <-> Android via QUIC + _crate._udp.local.)
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Share, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Crate Ferry LAN Share", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "${lan.statusReason}" + if (lan.running) " • Port ${lan.port}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lan.statusReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (lan.running) viewModel.stopLanNode() else viewModel.startLanNode() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (lan.running) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (lan.running) "Stop Ferry" else "Start Ferry LAN")
                        }
                        if (lan.running) {
                            OutlinedButton(onClick = { viewModel.refreshLanPeers() }) {
                                Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan")
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            VisibilityMode.EVERYONE to "Everyone",
                            VisibilityMode.TRUSTED to "Trusted Only",
                            VisibilityMode.OFF to "Hidden"
                        ).forEach { (vis, label) ->
                            FilterChip(
                                selected = lan.visibility == vis,
                                onClick = { viewModel.setLanVisibility(vis) },
                                label = { Text(label) }
                            )
                        }
                    }

                    val queuedCount = if (lan.pendingSharePaths.isNotEmpty()) lan.pendingSharePaths.size
                    else viewModel.selectedLocalPathsInActivePane().size
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (queuedCount > 0) "Ready to send $queuedCount file(s)/folder(s)."
                            else "Select in Explorer or pick files directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onPickFilesForLan) {
                            Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick")
                        }
                        if (lan.pendingSharePaths.isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearPendingSharePaths() }) {
                                Text("Clear")
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = directPeerAddr,
                            onValueChange = { directPeerAddr = it },
                            label = { Text("Direct IP:port (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            enabled = directPeerAddr.isNotBlank(),
                            onClick = {
                                val items = lan.pendingSharePaths.ifEmpty { viewModel.selectedLocalPathsInActivePane() }
                                viewModel.sendToAddress(directPeerAddr, items)
                            }
                        ) {
                            Text("Send")
                        }
                    }
                }
            }
        }

        // Incoming Offers
        items(lan.incomingOffers, key = { it.id.toLong() }) { offer ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Incoming from ${offer.peerName}", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${offer.itemNames.joinToString(", ")} (${formatBytes(offer.totalBytes.toLong())})",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.acceptOffer(offer.id) }, modifier = Modifier.weight(1f)) {
                            Text("Accept")
                        }
                        OutlinedButton(onClick = { viewModel.rejectOffer(offer.id) }) {
                            Text("Reject")
                        }
                    }
                }
            }
        }

        // Discovered Peers
        items(lan.peers, key = { it.id }) { peer ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Computer, null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(peer.name, fontWeight = FontWeight.Medium)
                        Text(
                            "${peer.os} • ${if (peer.trusted) "Trusted" else "Not paired"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!peer.trusted) {
                        OutlinedButton(onClick = { viewModel.pairPeer(peer.id) }) { Text("Pair") }
                    }
                    Button(onClick = {
                        val items = lan.pendingSharePaths.ifEmpty { viewModel.selectedLocalPathsInActivePane() }
                        viewModel.sendToPeer(peer.id, items)
                    }) { Text("Send") }
                }
            }
        }

        // Active LAN Transfer Items
        items(lan.lanTransfers, key = { it.id }) { tr ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr.label, fontWeight = FontWeight.Medium)
                    Text(
                        "${formatBytes(tr.done)} / ${formatBytes(tr.total)} ${tr.message}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    if (tr.total > 0 && tr.doneOk == null) {
                        LinearProgressIndicator(
                            progress = { (tr.done.toFloat() / tr.total.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
