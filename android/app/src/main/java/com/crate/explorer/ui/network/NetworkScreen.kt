package com.crate.explorer.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.network.RemoteEntry
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.ExplorerUiState
import com.crate.explorer.ui.explorer.ExplorerViewModel
import com.crate.explorer.ui.theme.CrateColors
import com.crate.explorer.ui.theme.CrateThemeTokens
import com.crate.explorer.ui.theme.crateTextFieldColors

@Composable
fun NetworkScreen(
    uiState: ExplorerUiState,
    viewModel: ExplorerViewModel,
) {
    val colors = CrateThemeTokens.colors
    val net = uiState.network
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 = SMB, 1 = SFTP, 2 = Wi-Fi Server

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.shell)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1.dp-bordered segmented mode tabs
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
                listOf(
                    0 to "SMB Share",
                    1 to "SFTP",
                    2 to "Wi-Fi Server"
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
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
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

        if (net.busy) {
            LinearProgressIndicator(
                color = colors.accent,
                trackColor = colors.border,
                modifier = Modifier.fillMaxWidth()
            )
        }
        net.error?.let { err ->
            Surface(
                color = colors.dangerSoft,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    err,
                    color = colors.danger,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        var edit by rememberSaveable(mode) {
            mutableStateOf(if (mode == 0) net.smbEntries.isEmpty() else net.sftpEntries.isEmpty())
        }
        if (mode != 2) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val host = if (mode == 0) net.smbProfile.host else net.sftpProfile.host
                Text(
                    host.ifBlank { if (mode == 0) "Windows share" else "SFTP server" },
                    color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { edit = !edit }) {
                    Text(if (edit) "Show files" else "Connection")
                }
            }
        }
        when (mode) {
            0 -> {
                val p = net.smbProfile
                if (edit) Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.host,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(host = it)) },
                                label = { Text("Host / IP") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = p.share,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(share = it)) },
                                label = { Text("Share") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.username,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(username = it)) },
                                label = { Text("Username") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = p.password,
                                onValueChange = { viewModel.updateSmbProfile(p.copy(password = it)) },
                                label = { Text("Password") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                visualTransformation = PasswordVisualTransformation(),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.connectAndListSmb(""); edit = false },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("Connect", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.uploadSelectedToSmb() },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.elevated,
                                    contentColor = colors.text
                                ),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Upload selection")
                            }
                        }
                    }
                }
                else RemoteFileList(
                    currentPath = "/${net.smbPath}",
                    entries = net.smbEntries,
                    colors = colors,
                    onUp = {
                        val up = net.smbPath.trimEnd('/').substringBeforeLast('/', "")
                        viewModel.connectAndListSmb(up)
                    },
                    onOpen = { viewModel.downloadSmbEntry(it) }
                )
            }
            1 -> {
                val p = net.sftpProfile
                if (edit) Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.host,
                                onValueChange = { viewModel.updateSftpProfile(p.copy(host = it)) },
                                label = { Text("Host / IP") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = p.port.toString(),
                                onValueChange = { viewModel.updateSftpProfile(p.copy(port = it.toIntOrNull() ?: 22)) },
                                label = { Text("Port") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = p.username,
                                onValueChange = { viewModel.updateSftpProfile(p.copy(username = it)) },
                                label = { Text("Username") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = p.password,
                                onValueChange = { viewModel.updateSftpProfile(p.copy(password = it)) },
                                label = { Text("Password") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                visualTransformation = PasswordVisualTransformation(),
                                colors = crateTextFieldColors(colors),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.connectAndListSftp(p.remotePath); edit = false },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("Connect", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.uploadSelectedToSftp() },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.elevated,
                                    contentColor = colors.text
                                ),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Upload selection")
                            }
                        }
                    }
                }
                else RemoteFileList(
                    currentPath = net.sftpPath,
                    entries = net.sftpEntries,
                    colors = colors,
                    onUp = {
                        val up = net.sftpPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
                        viewModel.connectAndListSftp(up)
                    },
                    onOpen = { viewModel.downloadSftpEntry(it) }
                )
            }
            2 -> {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Wifi, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                            Text(
                                "Wi-Fi HTTP & FTP Server",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.text,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (net.wifiServerRunning) colors.accentSoft else colors.frame,
                                border = BorderStroke(1.dp, if (net.wifiServerRunning) colors.accentBorder else colors.border)
                            ) {
                                Text(
                                    text = if (net.wifiServerRunning) "RUNNING" else "STOPPED",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (net.wifiServerRunning) colors.accent else colors.faint,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            "Serve your active Explorer folder on the local network so any PC browser or FTP client can upload/download files.",
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                        Surface(
                            color = colors.input,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "ROOT: ${net.wifiRootPath}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = colors.muted
                                )
                                if (net.wifiServerRunning) {
                                    Text(
                                        "HTTP: http://${net.wifiIp}:8080\nFTP:  ftp://${net.wifiIp}:2121",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        color = colors.accent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { viewModel.toggleWifiFileServer() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (net.wifiServerRunning) colors.danger else colors.accent,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        ) {
                            Text(
                                if (net.wifiServerRunning) "Stop Wi-Fi Server" else "Start Wi-Fi Server",
                                fontWeight = FontWeight.SemiBold
                            )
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
    colors: CrateColors,
    onUp: () -> Unit,
    onOpen: (RemoteEntry) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.frame)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    currentPath,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onUp,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.elevated,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Text("Up", fontSize = 12.sp)
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "Not connected or folder is empty",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = colors.faint
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(entries, key = { it.path }) { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onOpen(item) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                if (item.isDir) Icons.Outlined.Folder else Icons.Outlined.Description,
                                null,
                                tint = if (item.isDir) colors.accent else colors.muted,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                item.name,
                                fontSize = 13.sp,
                                fontWeight = if (item.isDir) FontWeight.Medium else FontWeight.Normal,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (item.isDir) "DIR" else formatBytes(item.sizeBytes),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = colors.muted
                            )
                            if (!item.isDir) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Outlined.Download,
                                    contentDescription = "Download",
                                    tint = colors.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.divider)
                    }
                }
            }
        }
    }
}
