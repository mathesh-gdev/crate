package com.crate.explorer.ui.explorer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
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
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.rf_android_bridge.ArchiveFormat
import uniffi.rf_android_bridge.HashResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualPaneScreen(
    uiState: ExplorerUiState,
    viewModel: ExplorerViewModel,
    openDrawer: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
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

        @Composable
        fun Panel(index: Int, modifier: Modifier) {
            PanePanel(
                paneIndex = index,
                paneState = if (index == 0) uiState.leftPane else uiState.rightPane,
                isActivePane = uiState.activePaneIndex == index,
                otherPaneLabel = if (index == 0) "Pane 2" else "Pane 1",
                favorites = uiState.favorites,
                showHidden = uiState.showHidden,
                volumes = uiState.volumes,
                colors = colors,
                viewModel = viewModel,
                onActivate = { viewModel.setActivePane(index) },
                openDrawer = { viewModel.setActivePane(index); openDrawer() },
                onNewFolder = { showNewFolderDialogForPane = index },
                onCompress = { showCompressDialogForPane = index },
                onRename = { renameTarget = index to it },
                modifier = modifier
            )
        }
        if (!uiState.hasAllFilesPermission && activeTab.location is PaneLocation.LocalDir) {
            Row(Modifier.fillMaxWidth().background(colors.toolbar).statusBarsPadding().height(56.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = openDrawer) { Icon(Icons.Outlined.Menu, "Navigation", tint = Color.White) }
                Text("Files", color = Color.White, fontSize = 20.sp)
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.FolderOpen, null, Modifier.size(52.dp), tint = colors.accent)
                Text("Allow access to browse your files", color = colors.text)
                Button(onClick = onRequestAllFilesAccess) { Text("Allow file access") }
            }
        } else {
            BackHandler(enabled = hasSelection) { viewModel.clearSelection(uiState.activePaneIndex) }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth >= 620.dp) {
                    Row(Modifier.fillMaxSize().background(colors.divider), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        Panel(0, Modifier.weight(1f).fillMaxHeight())
                        Panel(1, Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    val pager = rememberPagerState(initialPage = uiState.activePaneIndex, pageCount = { 2 })
                    val scope = rememberCoroutineScope()
                    LaunchedEffect(pager.settledPage) { viewModel.setActivePane(pager.settledPage) }
                    Column(Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pager,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) { index -> Panel(index, Modifier.fillMaxSize()) }
                        Row(Modifier.fillMaxWidth().height(26.dp).background(colors.surface),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            repeat(2) { index ->
                                Box(Modifier.size(32.dp).clickable { scope.launch { pager.animateScrollToPage(index) } },
                                    contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(7.dp).background(
                                        if (pager.currentPage == index) colors.accent else colors.border, CircleShape
                                    ))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (hasSelection) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(colors.frame).padding(10.dp)
            ) {
                if (activeTab.location is PaneLocation.ArchiveVirtualDir) {
                    Button(
                        onClick = { viewModel.extractSelection(uiState.activePaneIndex, false) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Extract here") }
                    SelectionAction("To pane $oppositePaneNumber", true, colors,
                        { viewModel.extractSelection(uiState.activePaneIndex, true) }, Modifier.weight(1f))
                } else {
                    Button(
                        onClick = { viewModel.copyOrMoveToOtherPane(uiState.activePaneIndex, move = false) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 46.dp)
                    ) { Text("Copy to $oppositePaneNumber", fontSize = 12.sp) }
                    SelectionAction("Move", true, colors,
                        { viewModel.copyOrMoveToOtherPane(uiState.activePaneIndex, move = true) }, Modifier.weight(1f))
                    SelectionAction("Archive", true, colors,
                        { showCompressDialogForPane = uiState.activePaneIndex }, Modifier.weight(1f))
                    SelectionAction("Ferry", true, colors, {
                        viewModel.stageActiveSelectionForLan()
                        onOpenTransfersTab()
                    }, Modifier.weight(1f))
                }
            }
        }
    }

    // Dialogs
    showNewFolderDialogForPane?.let { paneIdx ->
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialogForPane = null },
            shape = RoundedCornerShape(18.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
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
            shape = RoundedCornerShape(18.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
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
            shape = RoundedCornerShape(18.dp),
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
                        shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) colors.accentSoft else colors.input,
                                border = BorderStroke(1.dp, if (selected) colors.accentBorder else colors.border),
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
                            shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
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
            shape = RoundedCornerShape(18.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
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
            shape = RoundedCornerShape(18.dp),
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
private fun SelectionAction(
    label: String,
    enabled: Boolean,
    colors: CrateColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        enabled = enabled,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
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


private enum class Order { Name, Modified, Size }

@Composable
private fun PathBar(tab: PaneTab, volumes: List<com.crate.explorer.data.storage.StorageVolumeInfo>,
                    colors: CrateColors, jump: (PaneLocation, String) -> Unit) {
    val steps = remember(tab.location, volumes) {
        buildList<Pair<String, PaneLocation>> {
            when (val loc = tab.location) {
                is PaneLocation.LocalDir -> {
                    val volume = volumes.filter { it.rootPath != null &&
                        (loc.path == it.rootPath || loc.path.startsWith("${it.rootPath}/")) }
                        .maxByOrNull { it.rootPath.orEmpty().length }
                    var path = volume?.rootPath ?: "/"
                    add((if (volume?.id == "internal") "Internal memory" else volume?.label ?: "Storage") to PaneLocation.LocalDir(path))
                    for (part in loc.path.removePrefix(path).split('/').filter { it.isNotEmpty() }) {
                        path = File(path, part).absolutePath
                        add(part to PaneLocation.LocalDir(path))
                    }
                }
                is PaneLocation.SafTreeDir -> {
                    loc.ancestors.forEachIndexed { index, (uri, label) ->
                        add(label.substringAfterLast('/') to loc.copy(currentUri = uri, displayPath = label, ancestors = loc.ancestors.take(index)))
                    }
                    add(loc.displayPath.substringAfterLast('/') to loc)
                }
                is PaneLocation.ArchiveVirtualDir -> {
                    add(File(loc.returnLocalPath).name to PaneLocation.LocalDir(loc.returnLocalPath))
                    add(File(loc.hostArchivePath).name to loc.copy(innerDir = ""))
                    var path = ""
                    for (part in loc.innerDir.split('/').filter { it.isNotEmpty() }) {
                        path = if (path.isEmpty()) part else "$path/$part"
                        add(part to loc.copy(innerDir = path))
                    }
                }
            }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(steps, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().height(38.dp).background(colors.breadcrumb).horizontalScroll(scroll).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        steps.forEachIndexed { index, (label, location) ->
            if (index > 0) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = Color.White.copy(alpha = .65f))
            Text(label, color = Color.White, fontSize = 14.sp, maxLines = 1,
                fontWeight = if (index == steps.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.clickable { jump(location, label) }.padding(horizontal = 8.dp, vertical = 8.dp))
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
    favorites: Set<String>,
    openDrawer: () -> Unit,
    volumes: List<com.crate.explorer.data.storage.StorageVolumeInfo>,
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
    var confirmDelete by remember(tab.selectedIds, tab.id) { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var filterBarOpen by remember(tab.id, tab.location) { mutableStateOf(tab.filterQuery.isNotEmpty()) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${tab.selectedIds.size} selected?") },
            text = { Text("These items will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.deleteSelected(paneIndex) }) {
                    Text("Delete", color = colors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }


    var order by remember { mutableStateOf(Order.Name) }
    var sortOpen by remember { mutableStateOf(false) }
    var createOpen by remember { mutableStateOf(false) }
    val selected = tab.selectedIds.isNotEmpty()
    val requestFocus = remember { FocusRequester() }
    val closeSearch = { filterBarOpen = false; viewModel.setPaneFilter(paneIndex, "") }
    BackHandler(isActivePane && filterBarOpen) { closeSearch() }
    val displayedEntries = if (order == Order.Name && tab.filterQuery.isBlank()) tab.entries else {
        val result by produceState(emptyList<FileEntry>(), tab.entries, tab.filterQuery, order) {
            value = withContext(Dispatchers.Default) {
                val q = tab.filterQuery.trim()
                val filtered = if (q.isEmpty()) tab.entries else tab.entries.filter { it.name.contains(q, ignoreCase = true) }
                when (order) {
                    Order.Name -> filtered
                    Order.Modified -> filtered.sortedByDescending { it.modifiedMs }
                    Order.Size -> filtered.sortedByDescending { it.sizeBytes }
                }
            }
        }
        result
    }
    Column(modifier.background(colors.surface)) {
        val title = when (val loc = tab.location) {
            is PaneLocation.LocalDir -> if (volumes.any { it.id == "internal" && it.rootPath == loc.path }) "Internal memory" else tab.title
            else -> tab.title
        }
        Row(
            Modifier.fillMaxWidth().background(if (selected) colors.breadcrumb else colors.toolbar)
                .statusBarsPadding().height(56.dp).clickable(onClick = onActivate),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                when {
                    selected -> viewModel.clearSelection(paneIndex)
                    filterBarOpen -> closeSearch()
                    else -> openDrawer()
                }
            }) {
                if (selected || filterBarOpen) Icon(Icons.Outlined.Close, "Close", tint = Color.White)
                else Icon(Icons.Outlined.Menu, "Navigation", tint = Color.White)
            }
            if (filterBarOpen && !selected) {
                BasicTextField(
                    value = tab.filterQuery,
                    onValueChange = { viewModel.setPaneFilter(paneIndex, it) },
                    modifier = Modifier.weight(1f).focusRequester(requestFocus),
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 18.sp, color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    decorationBox = { inner ->
                        if (tab.filterQuery.isEmpty()) Text("Search this folder", color = Color.White.copy(alpha = .75f))
                        inner()
                    }
                )
                LaunchedEffect(Unit) { requestFocus.requestFocus() }
            } else {
                Text(if (selected) "${tab.selectedIds.size} selected" else title, fontSize = 20.sp,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (selected) {
                    IconButton(onClick = { viewModel.selectAll(paneIndex, displayedEntries) }) { Icon(Icons.Filled.SelectAll, "Select all", tint = Color.White) }
                    if (tab.location !is PaneLocation.ArchiveVirtualDir) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Delete", tint = Color.White) }
                    }
                } else {
                    IconButton(onClick = { onActivate(); filterBarOpen = true }) {
                        Icon(Icons.Outlined.Search, "Search", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { onActivate(); sortOpen = true }) { Icon(Icons.Outlined.Sort, "Sort", tint = Color.White) }
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            Order.entries.forEach { option ->
                                DropdownMenuItem(text = { Text(option.name) },
                                    trailingIcon = { if (option == order) Icon(Icons.Outlined.Check, null) },
                                    onClick = { order = option; sortOpen = false })
                            }
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { onActivate(); overflowExpanded = true }) { Icon(Icons.Outlined.MoreVert, "Options", tint = Color.White) }
                DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                    fun choose(action: () -> Unit) { overflowExpanded = false; action() }
                    DropdownMenuItem(text = { Text("Refresh") }, onClick = { choose { viewModel.refreshPane(paneIndex) } })
                    val local = tab.location as? PaneLocation.LocalDir
                    if (local != null) {
                        DropdownMenuItem(text = { Text(if (local.path in favorites) "Remove bookmark" else "Add bookmark") },
                            onClick = { choose { viewModel.toggleFavorite(local.path) } })
                    }
                    DropdownMenuItem(text = { Text("New tab") }, onClick = { choose { viewModel.addTab(paneIndex) } })
                    if (paneState.tabs.size > 1) {
                        paneState.tabs.forEachIndexed { index, other ->
                            DropdownMenuItem(text = { Text(other.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = { if (index == paneState.activeTabIndex) Icon(Icons.Outlined.Check, null) },
                                onClick = { choose { viewModel.selectTab(paneIndex, index) } })
                        }
                        DropdownMenuItem(text = { Text("Close tab") },
                            onClick = { choose { viewModel.closeTab(paneIndex, paneState.activeTabIndex) } })
                    }
                    DropdownMenuItem(
                        text = { Text("Select / Deselect All", color = colors.text) },
                        leadingIcon = { Icon(Icons.Outlined.Check, null, tint = colors.muted) },
                        onClick = {
                            overflowExpanded = false
                            viewModel.selectAll(paneIndex, displayedEntries)
                        }
                    )
                    if (tab.location is PaneLocation.LocalDir) DropdownMenuItem(
                        text = { Text("Calculate Folder Size", color = colors.text) },
                        leadingIcon = { Icon(Icons.Outlined.Info, null, tint = colors.muted) },
                        onClick = {
                            overflowExpanded = false
                            viewModel.computeDirStats(paneIndex)
                        }
                    )
                    if (tab.location is PaneLocation.LocalDir) DropdownMenuItem(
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
        PathBar(tab, volumes, colors) { location, label ->
            onActivate()
            viewModel.jumpTo(paneIndex, location, label)
        }
        if (isActivePane) tab.dirStats?.let {
            Text(it, color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                tab.loading && tab.entries.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                tab.error != null -> {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(tab.error, color = colors.danger, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(
                                onClick = { viewModel.refreshPane(paneIndex) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text("Retry", color = colors.text)
                            }
                        }
                    }
                }
                displayedEntries.isEmpty() -> {
                    Column(
                        Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, null, tint = colors.accent, modifier = Modifier.size(40.dp))
                        Text(
                            if (tab.filterQuery.isNotBlank()) "No items match \"${tab.filterQuery}\"" else "Folder is empty",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                        if (tab.filterQuery.isNotBlank()) {
                            TextButton(onClick = closeSearch) { Text("Clear filter") }
                        } else if (tab.location !is PaneLocation.ArchiveVirtualDir) {
                            Button(onClick = onNewFolder) { Text("Create folder") }
                        }
                    }
                }

                else -> key(tab.id, tab.location) {
                    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 80.dp)) {
                        items(displayedEntries, key = { it.id }) { entry ->
                            val isSelected = entry.id in tab.selectedIds
                            var rowMenu by remember { mutableStateOf(false) }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                                    .background(if (isSelected) colors.accentSoft else Color.Transparent)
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

                                val image = when {
                                    isSelected -> Icons.Filled.CheckCircle
                                    entry.isDir -> Icons.Filled.Folder
                                    entry.isArchive -> Icons.Filled.FolderZip
                                    entry.isApkPackage -> Icons.Filled.Android
                                    entry.mimeType.startsWith("image/") -> Icons.Filled.Image
                                    entry.mimeType.startsWith("video/") -> Icons.Filled.Movie
                                    entry.mimeType.startsWith("audio/") -> Icons.Filled.MusicNote
                                    else -> Icons.Filled.Description
                                }
                                val tone = when {
                                    isSelected -> colors.accent
                                    entry.isDir -> if (colors.isDark) Color(0xFFC6AC79) else Color(0xFF967B4D)
                                    entry.isArchive -> if (colors.isDark) Color(0xFFAB9ABA) else Color(0xFF82738F)
                                    entry.isApkPackage -> if (colors.isDark) Color(0xFF8FA58A) else Color(0xFF687F63)
                                    entry.mimeType.startsWith("image/") -> if (colors.isDark) Color(0xFF82A7A2) else Color(0xFF557D78)
                                    else -> if (colors.isDark) Color(0xFF90A5BA) else Color(0xFF637C94)
                                }
                                Icon(image, null, Modifier.padding(horizontal = 14.dp).size(36.dp), tint = tone)
                                Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
                                    Text(entry.name, color = colors.text, fontSize = 16.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val date = remember(entry.modifiedMs, dateFormat) {
                                        if (entry.modifiedMs > 0) dateFormat.format(Date(entry.modifiedMs)) else ""
                                    }
                                    if (date.isNotEmpty()) Text(date, color = colors.muted, fontSize = 12.sp)
                                }
                                if (entry.isEncryptedArchiveEntry) Icon(Icons.Outlined.Lock, "Encrypted", tint = colors.muted, modifier = Modifier.size(16.dp))
                                if (!entry.isDir) Text(remember(entry.sizeBytes) { formatBytes(entry.sizeBytes) },
                                    color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
                                Box {
                                    IconButton(onClick = { onActivate(); rowMenu = true }, modifier = Modifier.width(40.dp)) {
                                        Icon(Icons.Outlined.MoreVert, "Options for ${entry.name}", tint = colors.faint, modifier = Modifier.size(20.dp))
                                    }
                                    if (rowMenu) DropdownMenu(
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
                    }
                }
            }
            if (isActivePane && !selected && !filterBarOpen && tab.error == null && tab.location !is PaneLocation.ArchiveVirtualDir) {
                Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    FloatingActionButton(
                        onClick = { createOpen = true }, shape = CircleShape,
                        containerColor = colors.accent, contentColor = colors.onAccent
                    ) { Icon(Icons.Outlined.Add, "New") }
                    DropdownMenu(expanded = createOpen, onDismissRequest = { createOpen = false }) {
                        DropdownMenuItem(text = { Text("New folder") }, leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                            onClick = { createOpen = false; onNewFolder() })
                        DropdownMenuItem(text = { Text("New tab") }, leadingIcon = { Icon(Icons.Outlined.Add, null) },
                            onClick = { createOpen = false; viewModel.addTab(paneIndex) })
                    }
                }
            }
        }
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
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(18.dp))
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
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
            ) {
                Text(if (info.isSplitBundle) "Install Split Bundle" else "Install APK", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onHash,
                shape = RoundedCornerShape(12.dp),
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
        shape = RoundedCornerShape(18.dp),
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
