package com.crate.explorer.ui.explorer

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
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
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.apk.ApkPackageInfo
import com.crate.explorer.data.storage.FileEntry
import com.crate.explorer.data.storage.PaneLocation
import com.crate.explorer.data.storage.formatBytes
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
    var showNewFolderDialogForPane by remember { mutableStateOf<Int?>(null) }
    var showCompressDialogForPane by remember { mutableStateOf<Int?>(null) }
    var renameTarget by remember { mutableStateOf<Pair<Int, FileEntry>?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    BackHandler(enabled = viewModel.canNavigateUp(uiState.activePaneIndex)) {
        viewModel.navigateUp(uiState.activePaneIndex)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (!uiState.hasAllFilesPermission) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Grant All Files Access" else "Grant Storage Access",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Required to browse internal storage, APK bundles, and archives.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onRequestAllFilesAccess) {
                        Text("Allow")
                    }
                }
            }
        }

        // Storage & Android/data SAF quick strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(uiState.volumes, key = { it.id }) { vol ->
                FilterChip(
                    selected = false,
                    onClick = { viewModel.switchVolume(uiState.activePaneIndex, vol) },
                    label = {
                        Text(
                            if (vol.totalBytes > 0) "${vol.label} (${formatBytes(vol.freeBytes)} free)"
                            else vol.label,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (vol.isSafProtected) Icons.Outlined.FolderOpen else Icons.Outlined.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { onRequestSafFolder("data") },
                    label = { Text("+ Android/data (SAF)") }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { onRequestSafFolder("obb") },
                    label = { Text("+ Android/obb (SAF)") }
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && uiState.volumes.none { it.isSafProtected }) {
            Text(
                "Android 13+ note: system picker restricts the Android/data root folder — pick the specific app subfolder inside it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 640.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    PanePanel(
                        paneIndex = 0,
                        paneState = uiState.leftPane,
                        isActivePane = uiState.activePaneIndex == 0,
                        otherPaneLabel = "Right Pane",
                        showHidden = uiState.showHidden,
                        viewModel = viewModel,
                        onActivate = { viewModel.setActivePane(0) },
                        onNewFolder = { showNewFolderDialogForPane = 0 },
                        onCompress = { showCompressDialogForPane = 0 },
                        onRename = { entry -> renameTarget = 0 to entry },
                        onShareSelected = {
                            viewModel.setActivePane(0)
                            viewModel.stageActiveSelectionForLan()
                            onOpenTransfersTab()
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(4.dp)
                    )
                    PanePanel(
                        paneIndex = 1,
                        paneState = uiState.rightPane,
                        isActivePane = uiState.activePaneIndex == 1,
                        otherPaneLabel = "Left Pane",
                        showHidden = uiState.showHidden,
                        viewModel = viewModel,
                        onActivate = { viewModel.setActivePane(1) },
                        onNewFolder = { showNewFolderDialogForPane = 1 },
                        onCompress = { showCompressDialogForPane = 1 },
                        onRename = { entry -> renameTarget = 1 to entry },
                        onShareSelected = {
                            viewModel.setActivePane(1)
                            viewModel.stageActiveSelectionForLan()
                            onOpenTransfersTab()
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(4.dp)
                    )
                }
            } else {
                val pagerState = rememberPagerState(initialPage = uiState.activePaneIndex, pageCount = { 2 })
                LaunchedEffect(pagerState.currentPage) {
                    viewModel.setActivePane(pagerState.currentPage)
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val p0Title = "Pane 1: ${uiState.leftPane.activeTab.title}"
                        val p1Title = "Pane 2: ${uiState.rightPane.activeTab.title}"
                        Text(
                            text = p0Title,
                            color = if (pagerState.currentPage == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = p1Title,
                            color = if (pagerState.currentPage == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                            viewModel = viewModel,
                            onActivate = { viewModel.setActivePane(page) },
                            onNewFolder = { showNewFolderDialogForPane = page },
                            onCompress = { showCompressDialogForPane = page },
                            onRename = { entry -> renameTarget = page to entry },
                            onShareSelected = {
                                viewModel.setActivePane(page)
                                viewModel.stageActiveSelectionForLan()
                                onOpenTransfersTab()
                            },
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    showNewFolderDialogForPane?.let { paneIdx ->
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialogForPane = null },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = folderName.isNotBlank(),
                    onClick = {
                        viewModel.createFolder(paneIdx, folderName)
                        showNewFolderDialogForPane = null
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialogForPane = null }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { (paneIdx, entry) ->
        var newName by remember(entry.id) { mutableStateOf(entry.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        viewModel.renameEntry(paneIdx, entry, newName)
                        renameTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    showCompressDialogForPane?.let { paneIdx ->
        var archiveName by remember { mutableStateOf("archive_${System.currentTimeMillis() / 1000}") }
        var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCompressDialogForPane = null },
            title = { Text("Compress Selected") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = archiveName,
                        onValueChange = { archiveName = it },
                        label = { Text("Archive name") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            ArchiveFormat.ZIP to "ZIP",
                            ArchiveFormat.SEVEN_Z to "7Z",
                            ArchiveFormat.TAR_ZST to "TAR.ZST",
                        ).forEach { (fmt, label) ->
                            FilterChip(
                                selected = format == fmt,
                                onClick = { format = fmt },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (format != ArchiveFormat.TAR_ZST) {
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Password (optional)") },
                            singleLine = true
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
                    }
                ) { Text("Compress") }
            },
            dismissButton = {
                TextButton(onClick = { showCompressDialogForPane = null }) { Text("Cancel") }
            }
        )
    }

    uiState.passwordPromptForArchive?.let {
        AlertDialog(
            onDismissRequest = {
                passwordInput = ""
                viewModel.dismissArchivePassword()
            },
            title = { Text("Encrypted Archive") },
            text = {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Enter password") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = passwordInput.isNotEmpty(),
                    onClick = {
                        val pwd = passwordInput
                        passwordInput = ""
                        viewModel.submitArchivePassword(pwd)
                    }
                ) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = {
                    passwordInput = ""
                    viewModel.dismissArchivePassword()
                }) { Text("Cancel") }
            }
        )
    }

    uiState.inspectedApk?.let { apk ->
        ModalBottomSheet(onDismissRequest = { viewModel.dismissApkInspector() }) {
            ApkInspectorSheet(
                info = apk,
                onInstall = { viewModel.installApk(apk.filePath) },
                onHash = { viewModel.inspectHashes(apk.filePath) }
            )
        }
    }

    uiState.inspectedHashes?.let { (name, hash) ->
        HashDialog(fileName = name, hash = hash, onDismiss = { viewModel.dismissHashes() })
    }

    uiState.busyOverlayMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Working") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(msg)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {}
        )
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
    viewModel: ExplorerViewModel,
    onActivate: () -> Unit,
    onNewFolder: () -> Unit,
    onCompress: () -> Unit,
    onRename: (FileEntry) -> Unit,
    onShareSelected: () -> Unit,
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
        modifier = modifier.clickable(onClick = onActivate),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isActivePane) 1.5.dp else 1.dp,
            color = if (isActivePane) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Multi-tab strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(paneState.tabs) { idx, t ->
                    val selected = idx == paneState.activeTabIndex
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.clickable {
                            onActivate()
                            viewModel.selectTab(paneIndex, idx)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text(
                                t.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            if (paneState.tabs.size > 1) {
                                IconButton(
                                    onClick = { viewModel.closeTab(paneIndex, idx) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Close tab", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
                item {
                    IconButton(onClick = { viewModel.addTab(paneIndex) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.Add, contentDescription = "New tab", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Path bar + navigation controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                IconButton(onClick = { viewModel.navigateUp(paneIndex) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Up", modifier = Modifier.size(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    val pathText = when (val loc = tab.location) {
                        is PaneLocation.LocalDir -> loc.path
                        is PaneLocation.SafTreeDir -> "SAF: ${loc.displayPath}"
                        is PaneLocation.ArchiveVirtualDir -> "ARCHIVE: ${loc.hostArchivePath.substringAfterLast('/')}/${loc.innerDir}"
                    }
                    Text(
                        text = pathText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    tab.dirStats?.let { stats ->
                        Text(
                            text = stats,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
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
                    Icon(Icons.Outlined.Search, contentDescription = "Filter", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.refreshPane(paneIndex) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                }
                Box {
                    IconButton(onClick = { overflowExpanded = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Pane Actions", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("New Folder") },
                            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                            onClick = {
                                overflowExpanded = false
                                onNewFolder()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Select / Deselect All") },
                            leadingIcon = { Icon(Icons.Outlined.Check, null) },
                            onClick = {
                                overflowExpanded = false
                                viewModel.selectAll(paneIndex)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Calculate Folder Size") },
                            leadingIcon = { Icon(Icons.Outlined.Info, null) },
                            onClick = {
                                overflowExpanded = false
                                viewModel.computeDirStats(paneIndex)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Compress Selected (ZIP / 7Z)") },
                            leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                            onClick = {
                                overflowExpanded = false
                                onCompress()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (showHidden) "Hide Dotfiles" else "Show Hidden Files") },
                            leadingIcon = { Icon(if (showHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null) },
                            onClick = {
                                overflowExpanded = false
                                viewModel.toggleShowHidden()
                            }
                        )
                    }
                }
            }

            if (filterBarOpen) {
                OutlinedTextField(
                    value = tab.filterQuery,
                    onValueChange = { viewModel.setPaneFilter(paneIndex, it) },
                    placeholder = { Text("Filter files in folder…") },
                    singleLine = true,
                    trailingIcon = {
                        if (tab.filterQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setPaneFilter(paneIndex, "") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear filter")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Active selection / Pane-to-Pane Action Bar
            if (tab.selectedIds.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        "${tab.selectedIds.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.copyOrMoveToOtherPane(paneIndex, move = false) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy to $otherPaneLabel", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { viewModel.copyOrMoveToOtherPane(paneIndex, move = true) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = "Move to $otherPaneLabel", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onCompress, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.Archive, contentDescription = "Compress", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onShareSelected, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.Share, contentDescription = "Send via Ferry", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { viewModel.deleteSelected(paneIndex) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Listing area (Loading, Error, Empty, Populated)
            when {
                tab.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                tab.error != null -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tab.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = { viewModel.refreshPane(paneIndex) }) {
                                Text("Retry")
                            }
                        }
                    }
                }
                displayedEntries.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (tab.filterQuery.isNotBlank()) "No items match \"${tab.filterQuery}\"" else "Folder is empty",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.surface
                                    )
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
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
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
                                        entry.isDir -> MaterialTheme.colorScheme.primary
                                        entry.isArchive -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            entry.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (entry.isDir) FontWeight.Medium else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (entry.isEncryptedArchiveEntry) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Outlined.Lock, contentDescription = "Encrypted", modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Text(
                                        text = if (entry.isDir) "Folder" else formatBytes(entry.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box {
                                    IconButton(onClick = { rowMenu = true }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Outlined.MoreVert, contentDescription = "More", modifier = Modifier.size(17.dp))
                                    }
                                    DropdownMenu(expanded = rowMenu, onDismissRequest = { rowMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text(if (isSelected) "Deselect" else "Select") },
                                            onClick = {
                                                rowMenu = false
                                                viewModel.toggleSelectEntry(paneIndex, entry.id)
                                            }
                                        )
                                        if (entry.isArchive && tab.location is PaneLocation.LocalDir) {
                                            DropdownMenuItem(
                                                text = { Text("Extract Here") },
                                                leadingIcon = { Icon(Icons.Outlined.Unarchive, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.extractArchive(paneIndex, entry, toOppositePane = false)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Extract to $otherPaneLabel") },
                                                leadingIcon = { Icon(Icons.Outlined.Unarchive, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.extractArchive(paneIndex, entry, toOppositePane = true)
                                                }
                                            )
                                        }
                                        if (!entry.isDir && tab.location is PaneLocation.ArchiveVirtualDir) {
                                            DropdownMenuItem(
                                                text = { Text("Extract File Here") },
                                                leadingIcon = { Icon(Icons.Outlined.Unarchive, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.extractArchiveEntry(paneIndex, entry, toOppositePane = false)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Extract File to $otherPaneLabel") },
                                                leadingIcon = { Icon(Icons.Outlined.Unarchive, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.extractArchiveEntry(paneIndex, entry, toOppositePane = true)
                                                }
                                            )
                                        }
                                        if (!entry.isDir && !entry.isArchive && !entry.isApkPackage && tab.location is PaneLocation.LocalDir) {
                                            DropdownMenuItem(
                                                text = { Text("Open With…") },
                                                leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.openLocalFile(entry)
                                                }
                                            )
                                        }
                                        if (entry.isApkPackage && tab.location is PaneLocation.LocalDir) {
                                            DropdownMenuItem(
                                                text = { Text("Inspect / Install APK") },
                                                leadingIcon = { Icon(Icons.Outlined.Android, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.inspectApk(entry.path)
                                                }
                                            )
                                        }
                                        if (!entry.isDir && tab.location is PaneLocation.LocalDir) {
                                            DropdownMenuItem(
                                                text = { Text("Compute SHA-256 & BLAKE3") },
                                                leadingIcon = { Icon(Icons.Outlined.Fingerprint, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    viewModel.inspectHashes(entry.path)
                                                }
                                            )
                                        }
                                        if (tab.location !is PaneLocation.ArchiveVirtualDir) {
                                            DropdownMenuItem(
                                                text = { Text("Rename") },
                                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                                onClick = {
                                                    rowMenu = false
                                                    onRename(entry)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                thickness = 0.5.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkInspectorSheet(
    info: ApkPackageInfo,
    onInstall: () -> Unit,
    onHash: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            info.icon?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = info.appLabel,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                )
            } ?: Icon(Icons.Outlined.Android, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(info.appLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(info.packageName, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "v${info.versionName} (${info.versionCode}) • ${formatBytes(info.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (info.minSdk > 0 || info.targetSdk > 0) {
            Text(
                "SDK: min ${info.minSdk} / target ${info.targetSdk} • Permissions: ${info.permissions.size}",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (info.isSplitBundle) {
            Text(
                "Split modules (${info.splitEntries.size}): ${info.splitEntries.take(5).joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Button(
                onClick = onInstall,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (info.isSplitBundle) "Install Split Bundle" else "Install APK")
            }
            OutlinedButton(onClick = onHash) {
                Text("Hashes")
            }
        }
    }
}

@Composable
private fun HashDialog(fileName: String, hash: HashResult, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hashes — $fileName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SHA-256:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                Text(hash.sha256Hex, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("BLAKE3:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                Text(hash.blake3Hex, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
