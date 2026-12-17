package com.crate.explorer.ui.explorer

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.apk.ApkPackageInfo
import com.crate.explorer.data.storage.FileEntry
import com.crate.explorer.data.storage.PaneLocation
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.theme.CrateColors
import com.crate.explorer.ui.theme.CrateThemeTokens
import com.crate.explorer.ui.theme.crateTextFieldColors
import kotlinx.coroutines.launch
import uniffi.rf_android_bridge.ArchiveFormat
import uniffi.rf_android_bridge.HashResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualPaneScreen(
    uiState: ExplorerUiState,
    viewModel: ExplorerViewModel,
    onRequestAllFilesAccess: () -> Unit,
    onRequestSafFolder: (String) -> Unit,
    onOpenTransfersTab: () -> Unit,
) {
    val colors = CrateThemeTokens.colors
    var showNewFolderDialogForPane by remember { mutableStateOf<Int?>(null) }
    var showCompressDialogForPane by remember { mutableStateOf<Int?>(null) }
    var renameTarget by remember { mutableStateOf<Pair<Int, FileEntry>?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    BackHandler(enabled = viewModel.canNavigateUp(uiState.activePaneIndex)) {
        viewModel.navigateUp(uiState.activePaneIndex)
    }

    val activeTab = if (uiState.activePaneIndex == 0) uiState.leftPane.activeTab else uiState.rightPane.activeTab
    val hasSelection = activeTab.selectedIds.isNotEmpty()
    val oppositePaneNumber = if (uiState.activePaneIndex == 0) 2 else 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.shell)
    ) {
        if (!uiState.hasAllFilesPermission) {
            Surface(
                color = colors.accentSoft,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, colors.accentBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Grant All Files Access" else "Grant Storage Access",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.text,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Required to browse internal storage, APK bundles, and archives.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onRequestAllFilesAccess,
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Text("Allow", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Storage & Android/data SAF quick strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(uiState.volumes, key = { it.id }) { vol ->
                Surface(
                    onClick = { viewModel.switchVolume(uiState.activePaneIndex, vol) },
                    shape = RoundedCornerShape(4.dp),
                    color = colors.elevated,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            if (vol.isSafProtected) Icons.Outlined.FolderOpen else Icons.Outlined.Storage,
                            contentDescription = null,
                            tint = if (vol.isSafProtected) colors.accent else colors.muted,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = vol.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.text,
                            maxLines = 1
                        )
                        if (vol.totalBytes > 0) {
                            Text(
                                text = formatBytes(vol.freeBytes),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = colors.faint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            item {
                WorkbenchChipButton(
                    label = "+ Android/data (SAF)",
                    colors = colors,
                    onClick = { onRequestSafFolder("data") }
                )
            }
            item {
                WorkbenchChipButton(
                    label = "+ Android/obb (SAF)",
                    colors = colors,
                    onClick = { onRequestSafFolder("obb") }
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && uiState.volumes.none { it.isSafProtected }) {
            Text(
                "Android 13+ note: system picker restricts the Android/data root folder — pick the specific app subfolder inside it.",
                fontSize = 11.sp,
                color = colors.faint,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 640.dp
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PanePanel(
                        paneIndex = 0,
                        paneState = uiState.leftPane,
                        isActivePane = uiState.activePaneIndex == 0,
                        otherPaneLabel = "Pane 2",
                        showHidden = uiState.showHidden,
                        colors = colors,
                        viewModel = viewModel,
                        onActivate = { viewModel.setActivePane(0) },
                        onNewFolder = { showNewFolderDialogForPane = 0 },
                        onCompress = { showCompressDialogForPane = 0 },
                        onRename = { entry -> renameTarget = 0 to entry },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    PanePanel(
                        paneIndex = 1,
                        paneState = uiState.rightPane,
                        isActivePane = uiState.activePaneIndex == 1,
                        otherPaneLabel = "Pane 1",
                        showHidden = uiState.showHidden,
                        colors = colors,
                        viewModel = viewModel,
                        onActivate = { viewModel.setActivePane(1) },
                        onNewFolder = { showNewFolderDialogForPane = 1 },
                        onCompress = { showCompressDialogForPane = 1 },
                        onRename = { entry -> renameTarget = 1 to entry },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            } else {
                val pagerState = rememberPagerState(initialPage = uiState.activePaneIndex, pageCount = { 2 })
                val scope = rememberCoroutineScope()
                LaunchedEffect(pagerState.currentPage) {
                    viewModel.setActivePane(pagerState.currentPage)
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PaneSwitcherTab(
                            paneNumber = 1,
                            title = uiState.leftPane.activeTab.title,
                            itemCount = uiState.leftPane.activeTab.entries.size,
                            selected = pagerState.currentPage == 0,
                            colors = colors,
                            onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                            modifier = Modifier.weight(1f)
                        )
                        PaneSwitcherTab(
                            paneNumber = 2,
                            title = uiState.rightPane.activeTab.title,
                            itemCount = uiState.rightPane.activeTab.entries.size,
                            selected = pagerState.currentPage == 1,
                            colors = colors,
                            onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { page ->
                        val paneState = if (page == 0) uiState.leftPane else uiState.rightPane
                        PanePanel(
                            paneIndex = page,
                            paneState = paneState,
                            isActivePane = uiState.activePaneIndex == page,
                            otherPaneLabel = if (page == 0) "Pane 2" else "Pane 1",
                            showHidden = uiState.showHidden,
                            colors = colors,
                            viewModel = viewModel,
                            onActivate = { viewModel.setActivePane(page) },
                            onNewFolder = { showNewFolderDialogForPane = page },
                            onCompress = { showCompressDialogForPane = page },
                            onRename = { entry -> renameTarget = page to entry },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Docked bottom workbench action strip
        Surface(
            color = colors.frame,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Button(
                        enabled = hasSelection,
                        onClick = { viewModel.copyOrMoveToOtherPane(uiState.activePaneIndex, move = false) },
                        shape = RoundedCornerShape(4.dp),
                        border = if (hasSelection) null else BorderStroke(1.dp, colors.divider),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = Color.White,
                            disabledContainerColor = colors.frame,
                            disabledContentColor = colors.faint
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 42.dp)
                    ) {
                        Text(
                            "Copy -> Pane $oppositePaneNumber",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    WorkbenchActionButton(
                        label = "Move",
                        enabled = hasSelection,
                        colors = colors,
                        onClick = { viewModel.copyOrMoveToOtherPane(uiState.activePaneIndex, move = true) },
                        modifier = Modifier.weight(1f)
                    )
                    WorkbenchActionButton(
                        label = "Archive",
                        enabled = hasSelection,
                        colors = colors,
                        onClick = { showCompressDialogForPane = uiState.activePaneIndex },
                        modifier = Modifier.weight(1f)
                    )
                    WorkbenchActionButton(
                        label = "Ferry",
                        enabled = hasSelection,
                        colors = colors,
                        onClick = {
                            viewModel.stageActiveSelectionForLan()
                            onOpenTransfersTab()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Dialogs
    showNewFolderDialogForPane?.let { paneIdx ->
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialogForPane = null },
            shape = RoundedCornerShape(6.dp),
            containerColor = colors.elevated,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text("New Folder", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                    colors = crateTextFieldColors(colors)
                )
            },
            confirmButton = {
                Button(
                    enabled = folderName.isNotBlank(),
                    onClick = {
                        viewModel.createFolder(paneIdx, folderName)
                        showNewFolderDialogForPane = null
                    },
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialogForPane = null }) {
                    Text("Cancel", color = colors.muted)
                }
            }
        )
    }

    renameTarget?.let { (paneIdx, entry) ->
        var newName by remember(entry.id) { mutableStateOf(entry.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            shape = RoundedCornerShape(6.dp),
            containerColor = colors.elevated,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text("Rename", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New name") },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                    colors = crateTextFieldColors(colors)
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        viewModel.renameEntry(paneIdx, entry, newName)
                        renameTarget = null
                    },
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = colors.muted)
                }
            }
        )
    }

    showCompressDialogForPane?.let { paneIdx ->
        var archiveName by remember { mutableStateOf("archive_${System.currentTimeMillis() / 1000}") }
        var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCompressDialogForPane = null },
            shape = RoundedCornerShape(6.dp),
            containerColor = colors.elevated,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text("Compress Selected", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = archiveName,
                        onValueChange = { archiveName = it },
                        label = { Text("Archive name") },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                        colors = crateTextFieldColors(colors)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ArchiveFormat.ZIP to "ZIP",
                            ArchiveFormat.SEVEN_Z to "7Z",
                            ArchiveFormat.TAR_ZST to "TAR.ZST",
                        ).forEach { (fmt, label) ->
                            val selected = format == fmt
                            Surface(
                                onClick = { format = fmt },
                                shape = RoundedCornerShape(4.dp),
                                color = if (selected) colors.accentSoft else colors.input,
                                border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
                                modifier = Modifier.weight(1f).heightIn(min = 38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = label,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) colors.text else colors.muted
                                    )
                                }
                            }
                        }
                    }
                    if (format != ArchiveFormat.TAR_ZST) {
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Password (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(4.dp),
                            colors = crateTextFieldColors(colors)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = archiveName.isNotBlank(),
                    onClick = {
                        viewModel.compressSelection(paneIdx, archiveName, format, pass)
                        showCompressDialogForPane = null
                    },
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
                ) { Text("Compress") }
            },
            dismissButton = {
                TextButton(onClick = { showCompressDialogForPane = null }) {
                    Text("Cancel", color = colors.muted)
                }
            }
        )
    }

    uiState.passwordPromptForArchive?.let {
        AlertDialog(
            onDismissRequest = {
                passwordInput = ""
                viewModel.dismissArchivePassword()
            },
            shape = RoundedCornerShape(6.dp),
            containerColor = colors.elevated,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text("Encrypted Archive", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Enter password") },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                    colors = crateTextFieldColors(colors)
                )
            },
            confirmButton = {
                Button(
                    enabled = passwordInput.isNotEmpty(),
                    onClick = {
                        val pwd = passwordInput
                        passwordInput = ""
                        viewModel.submitArchivePassword(pwd)
                    },
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
                ) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = {
                    passwordInput = ""
                    viewModel.dismissArchivePassword()
                }) { Text("Cancel", color = colors.muted) }
            }
        )
    }

    uiState.inspectedApk?.let { apk ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissApkInspector() },
            containerColor = colors.elevated,
            contentColor = colors.text,
            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        ) {
            ApkInspectorSheet(
                info = apk,
                colors = colors,
                onInstall = { viewModel.installApk(apk.filePath) },
                onHash = { viewModel.inspectHashes(apk.filePath) }
            )
        }
    }

    uiState.inspectedHashes?.let { (name, hash) ->
        HashDialog(fileName = name, hash = hash, colors = colors, onDismiss = { viewModel.dismissHashes() })
    }

    uiState.busyOverlayMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = {},
            shape = RoundedCornerShape(6.dp),
            containerColor = colors.elevated,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            title = { Text("Working", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(msg, color = colors.muted)
                    LinearProgressIndicator(
                        color = colors.accent,
                        trackColor = colors.border,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun WorkbenchChipButton(
    label: String,
    colors: CrateColors,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.heightIn(min = 36.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.text,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WorkbenchActionButton(
    label: String,
    enabled: Boolean,
    colors: CrateColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        enabled = enabled,
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, if (enabled) colors.border else colors.divider),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.elevated,
            contentColor = colors.text,
            disabledContainerColor = colors.frame,
            disabledContentColor = colors.faint
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        modifier = modifier.heightIn(min = 42.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PaneSwitcherTab(
    paneNumber: Int,
    title: String,
    itemCount: Int,
    selected: Boolean,
    colors: CrateColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = if (selected) colors.elevated else colors.frame,
        border = BorderStroke(1.dp, if (selected) colors.accentBorder else colors.border),
        modifier = modifier.heightIn(min = 40.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "[$paneNumber]",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) colors.accent else colors.faint
                )
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) colors.text else colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$itemCount",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = colors.faint
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(colors.accent)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PanePanel(
    paneIndex: Int,
    paneState: PaneState,
    isActivePane: Boolean,
    otherPaneLabel: String,
    showHidden: Boolean,
    colors: CrateColors,
    viewModel: ExplorerViewModel,
    onActivate: () -> Unit,
    onNewFolder: () -> Unit,
    onCompress: () -> Unit,
    onRename: (FileEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tab = paneState.activeTab
    var overflowExpanded by remember { mutableStateOf(false) }
    var filterBarOpen by remember(tab.id) { mutableStateOf(false) }

    val displayedEntries = remember(tab.entries, tab.filterQuery) {
        if (tab.filterQuery.isBlank()) tab.entries
        else {
            val q = tab.filterQuery.trim()
            tab.entries.filter { it.name.contains(q, ignoreCase = true) }
        }
    }

    Surface(
        modifier = modifier.combinedClickable(onClick = onActivate),
        shape = RoundedCornerShape(6.dp),
        color = colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActivePane) colors.accentBorder else colors.border
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Multi-tab strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.frame)
            ) {
                itemsIndexed(paneState.tabs) { idx, t ->
                    val selected = idx == paneState.activeTabIndex
                    Surface(
                        onClick = {
                            onActivate()
                            viewModel.selectTab(paneIndex, idx)
                        },
                        shape = RoundedCornerShape(4.dp),
                        color = if (selected) colors.elevated else colors.frame,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.accent else colors.border
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text(
                                t.title,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selected) colors.text else colors.muted
                            )
                            if (paneState.tabs.size > 1) {
                                IconButton(
                                    onClick = { viewModel.closeTab(paneIndex, idx) },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Close tab",
                                        tint = colors.muted,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    IconButton(
                        onClick = { viewModel.addTab(paneIndex) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = "New tab",
                            tint = colors.muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            // Active pane path header + 2.dp Vermilion accent rule when active
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActivePane) colors.elevated else colors.frame)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.navigateUp(paneIndex) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.ArrowUpward,
                            contentDescription = "Up",
                            tint = colors.text,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val pathText = when (val loc = tab.location) {
                            is PaneLocation.LocalDir -> loc.path
                            is PaneLocation.SafTreeDir -> "SAF: ${loc.displayPath}"
                            is PaneLocation.ArchiveVirtualDir -> "ARC: ${loc.hostArchivePath.substringAfterLast('/')}/${loc.innerDir}"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "[${paneIndex + 1}] $pathText",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = colors.text,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = colors.frame,
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(
                                    text = "${displayedEntries.size}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    color = if (isActivePane) colors.accent else colors.muted,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        tab.dirStats?.let { stats ->
                            Text(
                                text = stats,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                color = colors.accent
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            filterBarOpen = !filterBarOpen
                            if (!filterBarOpen) viewModel.setPaneFilter(paneIndex, "")
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Filter",
                            tint = if (filterBarOpen) colors.accent else colors.muted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.refreshPane(paneIndex) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "Refresh",
                            tint = colors.muted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { overflowExpanded = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = "Pane Actions",
                                tint = colors.muted,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                            containerColor = colors.elevated
                        ) {
                            DropdownMenuItem(
                                text = { Text("New Folder", color = colors.text) },
                                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null, tint = colors.muted) },
                                onClick = {
                                    overflowExpanded = false
                                    onNewFolder()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Select / Deselect All", color = colors.text) },
                                leadingIcon = { Icon(Icons.Outlined.Check, null, tint = colors.muted) },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.selectAll(paneIndex)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Calculate Folder Size", color = colors.text) },
                                leadingIcon = { Icon(Icons.Outlined.Info, null, tint = colors.muted) },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.computeDirStats(paneIndex)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Compress Selected (ZIP / 7Z)", color = colors.text) },
                                leadingIcon = { Icon(Icons.Outlined.Archive, null, tint = colors.muted) },
                                onClick = {
                                    overflowExpanded = false
                                    onCompress()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (showHidden) "Hide Dotfiles" else "Show Hidden Files", color = colors.text) },
                                leadingIcon = {
                                    Icon(
                                        if (showHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        null,
                                        tint = colors.muted
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.toggleShowHidden()
                                }
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isActivePane) 2.dp else 1.dp)
                        .background(if (isActivePane) colors.accent else colors.border)
                )
            }

            if (filterBarOpen) {
                OutlinedTextField(
                    value = tab.filterQuery,
                    onValueChange = { viewModel.setPaneFilter(paneIndex, it) },
                    placeholder = { Text("Filter files in folder…") },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                    colors = crateTextFieldColors(colors),
                    trailingIcon = {
                        if (tab.filterQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setPaneFilter(paneIndex, "") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear filter", tint = colors.muted)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                HorizontalDivider(thickness = 1.dp, color = colors.divider)
            }

            // Compact selection header bar for Delete / Deselect All
            if (tab.selectedIds.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${tab.selectedIds.size} SELECTED",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = colors.accent,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { viewModel.selectAll(paneIndex) },
                        shape = RoundedCornerShape(4.dp),
                        color = colors.elevated,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text(
                            text = "Toggle All",
                            fontSize = 11.sp,
                            color = colors.text,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.deleteSelected(paneIndex) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete",
                            tint = colors.danger,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.divider)
            }

            // Listing area (Loading, Error, Empty, Populated)
            when {
                tab.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "SCANNING DIRECTORY…",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = colors.muted
                            )
                        }
                    }
                }
                tab.error != null -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(tab.error, color = colors.danger, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(
                                onClick = { viewModel.refreshPane(paneIndex) },
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text("Retry", color = colors.text)
                            }
                        }
                    }
                }
                displayedEntries.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (tab.filterQuery.isNotBlank()) "No items match \"${tab.filterQuery}\"" else "Folder is empty",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = colors.faint
                        )
                    }
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(displayedEntries, key = { it.id }) { entry ->
                            val isSelected = entry.id in tab.selectedIds
                            var rowMenu by remember { mutableStateOf(false) }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .heightIn(min = 48.dp)
                                    .background(if (isSelected) colors.accentSoft else colors.surface)
                                    .combinedClickable(
                                        onClick = {
                                            onActivate()
                                            if (tab.selectedIds.isNotEmpty()) {
                                                viewModel.toggleSelectEntry(paneIndex, entry.id)
                                            } else {
                                                viewModel.openEntry(paneIndex, entry)
                                            }
                                        },
                                        onLongClick = {
                                            onActivate()
                                            viewModel.toggleSelectEntry(paneIndex, entry.id)
                                        }
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .fillMaxHeight()
                                        .background(if (isSelected) colors.accent else Color.Transparent)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            entry.isDir -> Icons.Outlined.Folder
                                            entry.isArchive -> Icons.Outlined.FolderZip
                                            entry.isApkPackage -> Icons.Outlined.Android
                                            else -> Icons.Outlined.Description
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            isSelected -> colors.accent
                                            entry.isDir -> colors.accent
                                            entry.isArchive -> colors.text
                                            entry.isApkPackage -> colors.accent
                                            else -> colors.muted
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            entry.name,
                                            fontSize = 13.sp,
                                            fontWeight = if (entry.isDir || isSelected) FontWeight.Medium else FontWeight.Normal,
                                            color = colors.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (entry.isEncryptedArchiveEntry) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                Icons.Outlined.Lock,
                                                contentDescription = "Encrypted",
                                                tint = colors.accent,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = entryMetaLabel(entry, tab.location),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        color = if (isSelected) colors.text else colors.muted,
                                        maxLines = 1
                                    )
                                    Box {
                                        IconButton(
                                            onClick = { rowMenu = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.MoreVert,
                                                contentDescription = "More",
                                                tint = colors.faint,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = rowMenu,
                                            onDismissRequest = { rowMenu = false },
                                            containerColor = colors.elevated
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(if (isSelected) "Deselect" else "Select", color = colors.text) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.toggleSelectEntry(paneIndex, entry.id)
                                                }
                                            )
                                            if (entry.isArchive && tab.location is PaneLocation.LocalDir) {
                                                DropdownMenuItem(
                                                    text = { Text("Extract Here", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Unarchive, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.extractArchive(paneIndex, entry, toOppositePane = false)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Extract to $otherPaneLabel", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Unarchive, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.extractArchive(paneIndex, entry, toOppositePane = true)
                                                    }
                                                )
                                            }
                                            if (!entry.isDir && tab.location is PaneLocation.ArchiveVirtualDir) {
                                                DropdownMenuItem(
                                                    text = { Text("Extract File Here", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Unarchive, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.extractArchiveEntry(paneIndex, entry, toOppositePane = false)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Extract File to $otherPaneLabel", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Unarchive, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.extractArchiveEntry(paneIndex, entry, toOppositePane = true)
                                                    }
                                                )
                                            }
                                            if (!entry.isDir && !entry.isArchive && !entry.isApkPackage && tab.location is PaneLocation.LocalDir) {
                                                DropdownMenuItem(
                                                    text = { Text("Open With…", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.openLocalFile(entry)
                                                    }
                                                )
                                            }
                                            if (entry.isApkPackage && tab.location is PaneLocation.LocalDir) {
                                                DropdownMenuItem(
                                                    text = { Text("Inspect / Install APK", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Android, null, tint = colors.accent) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.inspectApk(entry.path)
                                                    }
                                                )
                                            }
                                            if (!entry.isDir && tab.location is PaneLocation.LocalDir) {
                                                DropdownMenuItem(
                                                    text = { Text("Compute SHA-256 & BLAKE3", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Fingerprint, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        viewModel.inspectHashes(entry.path)
                                                    }
                                                )
                                            }
                                            if (tab.location !is PaneLocation.ArchiveVirtualDir) {
                                                DropdownMenuItem(
                                                    text = { Text("Rename", color = colors.text) },
                                                    leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = colors.muted) },
                                                    onClick = {
                                                        rowMenu = false
                                                        onRename(entry)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = colors.divider,
                                thickness = 1.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun entryMetaLabel(entry: FileEntry, location: PaneLocation): String {
    val isSaf = location is PaneLocation.SafTreeDir || entry.safUri != null
    return when {
        entry.isDir -> if (isSaf) "SAF · DIR" else "DIR"
        entry.isArchive -> {
            val ext = entry.name.substringAfterLast('.', "ARC").uppercase()
            "$ext · ${formatBytes(entry.sizeBytes)}"
        }
        entry.isApkPackage -> "APK · ${formatBytes(entry.sizeBytes)}"
        isSaf -> "SAF · ${formatBytes(entry.sizeBytes)}"
        else -> formatBytes(entry.sizeBytes)
    }
}

@Composable
private fun ApkInspectorSheet(
    info: ApkPackageInfo,
    colors: CrateColors,
    onInstall: () -> Unit,
    onHash: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            info.icon?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = info.appLabel,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp))
                )
            } ?: Icon(Icons.Outlined.Android, null, tint = colors.accent, modifier = Modifier.size(44.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(info.appLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.text)
                Text(info.packageName, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = colors.muted)
                Text(
                    "v${info.versionName} (${info.versionCode}) • ${formatBytes(info.sizeBytes)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = colors.muted
                )
            }
        }

        if (info.minSdk > 0 || info.targetSdk > 0) {
            Text(
                "SDK: min ${info.minSdk} / target ${info.targetSdk} • Permissions: ${info.permissions.size}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = colors.muted
            )
        }
        if (info.isSplitBundle) {
            Text(
                "Split modules (${info.splitEntries.size}): ${info.splitEntries.take(5).joinToString(", ")}",
                fontSize = 12.sp,
                color = colors.muted
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Button(
                onClick = onInstall,
                shape = RoundedCornerShape(4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
            ) {
                Text(if (info.isSplitBundle) "Install Split Bundle" else "Install APK", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onHash,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, colors.border),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.surface, contentColor = colors.text),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("Hashes")
            }
        }
    }
}

@Composable
private fun HashDialog(fileName: String, hash: HashResult, colors: CrateColors, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(6.dp),
        containerColor = colors.elevated,
        titleContentColor = colors.text,
        textContentColor = colors.muted,
        title = { Text("Hashes — $fileName", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SHA-256", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.accent)
                Text(hash.sha256Hex, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = colors.text)
                Text("BLAKE3", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.accent)
                Text(hash.blake3Hex, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = colors.text)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = colors.accent) }
        }
    )
}
