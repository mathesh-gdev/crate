package com.crate.explorer.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.network.RemoteEntry
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.ExplorerUiState
import com.crate.explorer.ui.explorer.ExplorerViewModel

@Composable
fun NetworkScreen(
    uiState: ExplorerUiState,
    viewModel: ExplorerViewModel,
) {
    val net = uiState.network
    var mode by remember { mutableStateOf(0) } // 0 = SMB, 1 = SFTP, 2 = Wi-Fi Server

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("SMB Share") })
            FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("SFTP") })
            FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("Wi-Fi Server") })
        }

        if (net.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        net.error?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        when (mode) {
            0 -> {
                val p = net.smbProfile
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.host,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(host = it)) },
                                label = { Text("Host / IP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = p.share,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(share = it)) },
                                label = { Text("Share") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.username,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(username = it)) },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = p.password,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(password = it)) },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.connectAndListSmb("") }, modifier = Modifier.weight(1f)) {
                                Text("Connect / Browse")
                            }
                            OutlinedButton(onClick = { viewModel.uploadSelectedToSmb() }) {
                                Text("Upload Selected")
                            }
                        }
                    }
                }
                RemoteFileList(
                    currentPath = "/${net.smbPath}",
                    entries = net.smbEntries,
                    onUp = {
                        val up = net.smbPath.trimEnd('/').substringBeforeLast('/', "")
                        viewModel.connectAndListSmb(up)
                    },
                    onOpen = { viewModel.downloadSmbEntry(it) }
                )
            }
            1 -> {
                val p = net.sftpProfile
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.host,
                                onValueChange = { viewModel.updateSftpProfile(p.copy(host = it)) },
                                label = { Text("Host / IP") },
                                singleLine = true,
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = p.port.toString(),
                                onValueChange = { viewModel.updateSftpProfile(p.copy(port = it.toIntOrNull() ?: 22)) },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.username,
                                onValueChange = { viewModel.updateSftpProfile(p.copy(username = it)) },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = p.password,
                                onValueChange = { viewModel.updateSftpProfile(p.copy(password = it)) },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.connectAndListSftp(p.remotePath) }, modifier = Modifier.weight(1f)) {
                                Text("Connect / Browse")
                            }
                            OutlinedButton(onClick = { viewModel.uploadSelectedToSftp() }) {
                                Text("Upload Selected")
                            }
                        }
                    }
                }
                RemoteFileList(
                    currentPath = net.sftpPath,
                    entries = net.sftpEntries,
                    onUp = {
                        val up = net.sftpPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
                        viewModel.connectAndListSftp(up)
                    },
                    onOpen = { viewModel.downloadSftpEntry(it) }
                )
            }
            2 -> {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Wifi, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Wi-Fi HTTP & FTP Server", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Serve your active Explorer folder on the local network so any PC browser or FTP client can upload/download files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Serving folder: ${net.wifiRootPath}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                        if (net.wifiServerRunning) {
                            Text(
                                "HTTP: http://${net.wifiIp}:8080\nFTP: ftp://${net.wifiIp}:2121",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = { viewModel.toggleWifiFileServer() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (net.wifiServerRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (net.wifiServerRunning) "Stop Wi-Fi Server" else "Start Wi-Fi Server")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteFileList(
    currentPath: String,
    entries: List<RemoteEntry>,
    onUp: () -> Unit,
    onOpen: (RemoteEntry) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    currentPath,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onUp) { Text("Up") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Not connected or folder is empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(entries, key = { it.path }) { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(item) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                if (item.isDir) Icons.Outlined.Folder else Icons.Outlined.Description,
                                null,
                                tint = if (item.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (item.isDir) "Directory" else formatBytes(item.sizeBytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!item.isDir) {
                                Icon(Icons.Outlined.Download, contentDescription = "Download", modifier = Modifier.size(18.dp))
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}
