package com.crate.explorer.ui.explorer

import android.Manifest
import com.crate.explorer.ui.theme.Appearance
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.crate.explorer.bridge.CrateRustBridge
import com.crate.explorer.data.apk.ApkManager
import com.crate.explorer.data.apk.ApkPackageInfo
import com.crate.explorer.data.network.RemoteEntry
import com.crate.explorer.data.network.SftpClient
import com.crate.explorer.data.network.SftpProfile
import com.crate.explorer.data.network.SmbClient
import com.crate.explorer.data.network.SmbProfile
import com.crate.explorer.data.network.WifiFileServer
import com.crate.explorer.data.storage.FileEntry
import com.crate.explorer.data.storage.PaneLocation
import com.crate.explorer.data.storage.StorageRepo
import com.crate.explorer.data.storage.StorageVolumeInfo
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.service.CrateTransferService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.rf_android_bridge.ArchiveFormat
import uniffi.rf_android_bridge.DownloadHandle
import uniffi.rf_android_bridge.DownloadStatusInfo
import uniffi.rf_android_bridge.HashResult
import uniffi.rf_android_bridge.NearbyBridge
import uniffi.rf_android_bridge.NearbyEventCallback
import uniffi.rf_android_bridge.OfferInfo
import uniffi.rf_android_bridge.PeerInfo
import uniffi.rf_android_bridge.VisibilityMode
import java.io.File
import java.util.UUID

data class PaneTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val location: PaneLocation,
    val entries: List<FileEntry> = emptyList(),
    val loading: Boolean = false,
    val scanId: Long = 0,
    val error: String? = null,
    val selectedIds: Set<String> = emptySet(),
    val dirStats: String? = null,
    val filterQuery: String = "",
)

data class PaneState(
    val tabs: List<PaneTab>,
    val activeTabIndex: Int = 0,
) {
    val activeTab: PaneTab get() = tabs[activeTabIndex.coerceIn(tabs.indices)]
}

data class TransferProgressItem(
    val id: Long,
    val label: String,
    val done: Long,
    val total: Long,
    val doneOk: Boolean? = null,
    val message: String = "",
)

data class PairingPromptState(
    val peerId: String,
    val peerName: String,
    val code: String,
)

data class DownloadTaskState(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val destDir: String,
    val fileName: String,
    val expectedSha256: String? = null,
    val phase: String = "starting",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBps: Long = 0L,
    val etaSeconds: Long = 0L,
    val activeStreams: Int = 0,
    val finalPath: String = "",
    val error: String? = null,
    val paused: Boolean = false,
    val handle: DownloadHandle = CrateRustBridge.createDownloadController(),
)

data class LanUiState(
    val running: Boolean = false,
    val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
    val visibility: VisibilityMode = VisibilityMode.EVERYONE,
    val deviceId: String = "",
    val fingerprint: String = "",
    val port: Int = 0,
    val statusReady: Boolean = false,
    val statusReason: String = "Not started",
    val peers: List<PeerInfo> = emptyList(),
    val incomingOffers: List<OfferInfo> = emptyList(),
    val pairingPrompt: PairingPromptState? = null,
    val lanTransfers: List<TransferProgressItem> = emptyList(),
    val pendingSharePaths: List<String> = emptyList(),
)

data class NetworkUiState(
    val smbProfile: SmbProfile = SmbProfile("", "", "", ""),
    val smbPath: String = "",
    val smbEntries: List<RemoteEntry> = emptyList(),
    val sftpProfile: SftpProfile = SftpProfile("", 22, "", "", "/"),
    val sftpPath: String = "/",
    val sftpEntries: List<RemoteEntry> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val wifiServerRunning: Boolean = false,
    val wifiIp: String = "127.0.0.1",
    val wifiRootPath: String = "",
)

data class ExplorerUiState(
    val leftPane: PaneState,
    val rightPane: PaneState,
    val activePaneIndex: Int = 0,
    val appearance: Appearance = Appearance.System,
    val favorites: Set<String> = emptySet(),
    val recentFiles: List<FileEntry> = emptyList(),
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val showHidden: Boolean = false,
    val hasAllFilesPermission: Boolean = true,
    val snackbarMessage: String? = null,
    val inspectedApk: ApkPackageInfo? = null,
    val inspectedHashes: Pair<String, HashResult>? = null,
    val passwordPromptForArchive: Pair<Int, String>? = null,
    val busyOverlayMessage: String? = null,
    val lan: LanUiState = LanUiState(),
    val network: NetworkUiState = NetworkUiState(),
    val downloads: List<DownloadTaskState> = emptyList(),
)

class ExplorerViewModel(application: Application) : AndroidViewModel(application) {

    private val scanIds = java.util.concurrent.atomic.AtomicLong()
    private val repo = StorageRepo(application)
    private val apkManager = ApkManager(application)
    private val smbClient = SmbClient()
    private val sftpClient = SftpClient()
    private val wifiServer = WifiFileServer()

    @Volatile
    private var nearbyBridge: NearbyBridge? = null

    @Volatile
    private var lanStarting: Boolean = false

    private val defaultRoot = repo.defaultInternalPath()

    private val _state = MutableStateFlow(
        ExplorerUiState(
            leftPane = PaneState(
                tabs = listOf(PaneTab(title = "Internal", location = PaneLocation.LocalDir(defaultRoot)))
            ),
            rightPane = PaneState(
                tabs = listOf(
                    PaneTab(
                        title = "Downloads",
                        location = PaneLocation.LocalDir(
                            File(defaultRoot, "Download").absolutePath
                        )
                    )
                )
            ),
            hasAllFilesPermission = checkAllFilesPermission(),
            network = NetworkUiState(wifiRootPath = defaultRoot, wifiIp = ""),
        )
    )
    val state: StateFlow<ExplorerUiState> = _state.asStateFlow()

    private val preferences by lazy {
        getApplication<Application>().getSharedPreferences("appearance_and_places", 0)
    }
    private val settingsIo = Dispatchers.IO.limitedParallelism(1)

    init {
        viewModelScope.launch(settingsIo) {
            val mode = preferences.getString("mode", null)
            val pins = preferences.getStringSet("pins", emptySet()).orEmpty().toSet()
            _state.update { it.copy(
                appearance = Appearance.entries.firstOrNull { choice -> choice.name == mode } ?: Appearance.System,
                favorites = pins,
            ) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ip = wifiServer.localIpAddress()
            _state.update { it.copy(network = it.network.copy(wifiIp = ip)) }
        }
        refreshVolumes()
        if (state.value.hasAllFilesPermission) {
            refreshPane(0)
            refreshPane(1)
        }
    }

    override fun onCleared() {
        val bridge = nearbyBridge
        nearbyBridge = null
        Thread {
            runCatching { bridge?.shutdown() }
            runCatching { wifiServer.stop() }
        }.start()
        CrateTransferService.stop(getApplication())
        super.onCleared()
    }

    fun checkAllFilesPermission(): Boolean {
        val app = getApplication<Application>()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val r = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            val w = ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            r && w
        }
    }

    fun recheckPermissions() {
        val granted = checkAllFilesPermission()
        if (granted == state.value.hasAllFilesPermission) return
        _state.update { it.copy(hasAllFilesPermission = granted) }
        refreshVolumes()
        refreshPane(0)
        refreshPane(1)
    }

    fun clearSnackbar() {
        _state.update { it.copy(snackbarMessage = null) }
    }

    fun setAppearance(mode: Appearance) {
        viewModelScope.launch(settingsIo) {
            _state.update { it.copy(appearance = mode) }
            preferences.edit().putString("mode", mode.name).apply()
        }
    }

    fun toggleFavorite(path: String) {
        viewModelScope.launch(settingsIo) {
            val pins = state.value.favorites
            val next = if (path in pins) pins - path else pins + path
            _state.update { it.copy(favorites = next) }
            preferences.edit().putStringSet("pins", next).apply()
        }
    }

    fun openFolder(path: String) {
        val pane = state.value.activePaneIndex
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(path)
            if (dir.isDirectory && dir.canRead()) {
                navigateTab(pane, PaneLocation.LocalDir(path), dir.name)
            } else postMessage("Folder unavailable: ${dir.name}")
        }
    }

    fun clearSelection(paneIndex: Int) {
        updateActiveTab(paneIndex) { it.copy(selectedIds = emptySet()) }
    }

    fun setActivePane(paneIndex: Int) {
        _state.update { it.copy(activePaneIndex = paneIndex.coerceIn(0, 1)) }
    }

    fun setPaneFilter(paneIndex: Int, query: String) {
        updateActiveTab(paneIndex) { it.copy(filterQuery = query) }
    }

    fun toggleShowHidden() {
        _state.update { it.copy(showHidden = !it.showHidden) }
        refreshPane(0)
        refreshPane(1)
    }

    fun refreshVolumes() {
        viewModelScope.launch(Dispatchers.IO) {
            val vols = repo.listStorageVolumes()
            _state.update { it.copy(volumes = vols) }
        }
    }

    fun buildSafInitialUri(subFolder: String): Uri = repo.buildSafInitialUri(subFolder)

    fun onSafTreeGranted(paneIndex: Int, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repo.persistTreeUri(uri) }
                .onFailure { postMessage("Could not keep access to this folder") }
            refreshVolumes()
        }
        val label = uri.lastPathSegment?.substringAfter(':') ?: "SAF Storage"
        navigateTab(
            paneIndex,
            PaneLocation.SafTreeDir(treeUri = uri, currentUri = uri, displayPath = label),
            title = label.substringAfterLast('/')
        )
    }

    fun addTab(paneIndex: Int) {
        val current = paneOf(paneIndex).activeTab
        val newTab = PaneTab(
            title = current.title,
            location = current.location,
            entries = current.entries,
        )
        updatePane(paneIndex) { pane ->
            pane.copy(
                tabs = pane.tabs + newTab,
                activeTabIndex = pane.tabs.size,
            )
        }
    }

    fun selectTab(paneIndex: Int, tabIndex: Int) {
        updatePane(paneIndex) { pane ->
            pane.copy(activeTabIndex = tabIndex.coerceIn(pane.tabs.indices))
        }
        refreshPane(paneIndex)
    }

    fun closeTab(paneIndex: Int, tabIndex: Int) {
        val pane = paneOf(paneIndex)
        if (pane.tabs.size <= 1) return
        val nextTabs = pane.tabs.toMutableList().apply { removeAt(tabIndex) }
        val nextIndex = (if (tabIndex < pane.activeTabIndex) pane.activeTabIndex - 1 else pane.activeTabIndex).coerceAtMost(nextTabs.lastIndex)
        updatePane(paneIndex) { it.copy(tabs = nextTabs, activeTabIndex = nextIndex) }
    }

    fun switchVolume(paneIndex: Int, volume: StorageVolumeInfo) {
        when {
            volume.rootTreeUri != null -> {
                val label = volume.label
                navigateTab(
                    paneIndex,
                    PaneLocation.SafTreeDir(volume.rootTreeUri, volume.rootTreeUri, label),
                    title = label
                )
            }
            volume.rootPath != null -> {
                navigateTab(
                    paneIndex,
                    PaneLocation.LocalDir(volume.rootPath),
                    title = volume.label
                )
            }
        }
    }

    fun jumpTo(paneIndex: Int, location: PaneLocation, title: String) {
        if (paneOf(paneIndex).activeTab.location != location) navigateTab(paneIndex, location, title)
    }

    fun refreshPane(paneIndex: Int) {
        val tab = paneOf(paneIndex).activeTab
        val showHidden = _state.value.showHidden
        val scan = scanIds.incrementAndGet()
        updateActiveTab(paneIndex) {
            if (it.id == tab.id && it.location == tab.location) it.copy(loading = true, error = null, scanId = scan)
            else it
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                when (val loc = tab.location) {
                    is PaneLocation.LocalDir -> repo.listLocalDir(loc.path, showHidden)
                    is PaneLocation.SafTreeDir -> repo.listSafDir(loc.currentUri, showHidden)
                    is PaneLocation.ArchiveVirtualDir -> listArchiveFolder(loc)
                }
            }
            // A slow provider must never deliver old entries into another tab.
            updatePane(paneIndex) { pane ->
                val index = pane.tabs.indexOfFirst { it.id == tab.id && it.scanId == scan }
                if (index < 0) return@updatePane pane
                val current = pane.tabs[index]
                val next = result.fold(
                    onSuccess = { list -> current.copy(entries = list, loading = false, error = null, selectedIds = emptySet()) },
                    onFailure = { err -> current.copy(loading = false, error = err.message ?: "Failed to read folder") }
                )
                pane.copy(tabs = pane.tabs.toMutableList().apply { set(index, next) })
            }
        }
    }

    fun canNavigateUp(paneIndex: Int): Boolean {
        val loc = paneOf(paneIndex).activeTab.location
        return when (loc) {
            is PaneLocation.LocalDir -> {
                val cur = File(loc.path)
                val parent = cur.parentFile ?: return false
                loc.path != defaultRoot && parent.path != "/storage/emulated" && parent.path != "/storage"
            }
            is PaneLocation.SafTreeDir -> loc.ancestors.isNotEmpty()
            is PaneLocation.ArchiveVirtualDir -> true
        }
    }

    fun openRecent(entry: FileEntry) {
        val index = state.value.activePaneIndex
        val parent = File(entry.path).parentFile ?: return
        navigateTab(index, PaneLocation.LocalDir(parent.path), parent.name)
        openEntry(index, entry)
    }

    fun openEntry(paneIndex: Int, entry: FileEntry) {
        val tab = paneOf(paneIndex).activeTab
        when (val loc = tab.location) {
            is PaneLocation.LocalDir -> {
                if (!entry.isDir) {
                    _state.update { current ->
                        current.copy(recentFiles = (listOf(entry) + current.recentFiles.filterNot { it.path == entry.path }).take(8))
                    }
                }
                if (entry.isDir) {
                    navigateTab(paneIndex, PaneLocation.LocalDir(entry.path), entry.name)
                } else if (entry.isApkPackage) {
                    inspectApk(entry.path)
                } else if (entry.isArchive) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val needsPass = runCatching { CrateRustBridge.needsPassword(entry.path) }
                            .getOrDefault(false)
                        if (needsPass) {
                            _state.update { it.copy(passwordPromptForArchive = paneIndex to entry.path) }
                        } else {
                            openArchiveVirtual(paneIndex, entry.path, null)
                        }
                    }
                } else {
                    openLocalFile(entry)
                }
            }
            is PaneLocation.SafTreeDir -> {
                val childUri = entry.safUri ?: return
                if (entry.isDir) {
                    val nextDisplay = "${loc.displayPath}/${entry.name}"
                    val nextAncestors = loc.ancestors + (loc.currentUri to loc.displayPath)
                    navigateTab(
                        paneIndex,
                        PaneLocation.SafTreeDir(loc.treeUri, childUri, nextDisplay, nextAncestors),
                        entry.name
                    )
                } else {
                    postMessage("SAF file: ${entry.name} (${formatBytes(entry.sizeBytes)})")
                }
            }
            is PaneLocation.ArchiveVirtualDir -> {
                if (entry.isDir) {
                    navigateTab(paneIndex, loc.copy(innerDir = entry.path), entry.name)
                } else {
                    extractArchiveEntry(paneIndex, entry, toOppositePane = false)
                }
            }
        }
    }

    fun openLocalFile(entry: FileEntry) {
        viewModelScope.launch {
            runCatching { apkManager.openWithSystem(entry.path, entry.mimeType) }
                .onFailure { err -> postMessage("No viewer found for ${entry.name}: ${err.message}") }
        }
    }

    fun extractArchiveEntry(paneIndex: Int, entry: FileEntry, toOppositePane: Boolean) {
        extractFiles(paneIndex, listOf(entry.path), toOppositePane)
    }

    fun extractSelection(paneIndex: Int, toOppositePane: Boolean) {
        val tab = paneOf(paneIndex).activeTab
        val selected = tab.entries.filter { it.id in tab.selectedIds }
        if (selected.any { it.isDir }) {
            postMessage("Open the folder and select the files to extract")
            return
        }
        extractFiles(paneIndex, selected.map { it.path }, toOppositePane)
    }

    private fun extractFiles(paneIndex: Int, paths: List<String>, toOppositePane: Boolean) {
        if (paths.isEmpty()) return
        val loc = paneOf(paneIndex).activeTab.location as? PaneLocation.ArchiveVirtualDir ?: return
        val destPath = if (toOppositePane) {
            (paneOf(1 - paneIndex).activeTab.location as? PaneLocation.LocalDir)?.path
                ?: return postMessage("Open a local folder in the other pane first")
        } else {
            loc.returnLocalPath
        }
        _state.update { it.copy(busyOverlayMessage = "Extracting ${paths.size} file(s)…") }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                CrateRustBridge.extractArchive(
                    archivePath = loc.hostArchivePath,
                    destDir = destPath,
                    onlyEntries = paths,
                    password = loc.password
                )
            }
            _state.update { it.copy(busyOverlayMessage = null) }
            res.onSuccess {
                postMessage("Extracted ${paths.size} file(s) to ${File(destPath).name}")
                refreshPane(0)
                refreshPane(1)
            }.onFailure { err ->
                postMessage("Extract error: ${err.message}")
            }
        }
    }

    fun submitArchivePassword(password: String) {
        val pending = _state.value.passwordPromptForArchive ?: return
        _state.update { it.copy(passwordPromptForArchive = null) }
        openArchiveVirtual(pending.first, pending.second, password)
    }

    fun dismissArchivePassword() {
        _state.update { it.copy(passwordPromptForArchive = null) }
    }

    private fun openArchiveVirtual(paneIndex: Int, archivePath: String, password: String?) {
        val currentLoc = paneOf(paneIndex).activeTab.location
        val returnDir = (currentLoc as? PaneLocation.LocalDir)?.path
            ?: File(archivePath).parent
            ?: defaultRoot
        navigateTab(
            paneIndex,
            PaneLocation.ArchiveVirtualDir(
                hostArchivePath = archivePath,
                innerDir = "",
                password = password,
                returnLocalPath = returnDir
            ),
            title = File(archivePath).name
        )
    }

    fun navigateUp(paneIndex: Int) {
        val tab = paneOf(paneIndex).activeTab
        when (val loc = tab.location) {
            is PaneLocation.LocalDir -> {
                val parent = File(loc.path).parentFile ?: return
                if (!canNavigateUp(paneIndex)) return
                viewModelScope.launch(Dispatchers.IO) {
                    if (!parent.canRead()) postMessage("At root storage boundary")
                    else if (paneOf(paneIndex).activeTab.location == loc) {
                        navigateTab(paneIndex, PaneLocation.LocalDir(parent.absolutePath), parent.name.ifBlank { "/" })
                    }
                }
            }
            is PaneLocation.SafTreeDir -> {
                val prev = loc.ancestors.lastOrNull() ?: return
                navigateTab(
                    paneIndex,
                    PaneLocation.SafTreeDir(
                        treeUri = loc.treeUri,
                        currentUri = prev.first,
                        displayPath = prev.second,
                        ancestors = loc.ancestors.dropLast(1)
                    ),
                    prev.second.substringAfterLast('/')
                )
            }
            is PaneLocation.ArchiveVirtualDir -> {
                val trimmed = loc.innerDir.trimEnd('/')
                if (trimmed.isEmpty()) {
                    navigateTab(
                        paneIndex,
                        PaneLocation.LocalDir(loc.returnLocalPath),
                        File(loc.returnLocalPath).name.ifBlank { "Storage" }
                    )
                } else {
                    val parentInner = trimmed.substringBeforeLast('/', "")
                    val title = if (parentInner.isEmpty()) File(loc.hostArchivePath).name else parentInner.substringAfterLast('/')
                    navigateTab(paneIndex, loc.copy(innerDir = parentInner), title)
                }
            }
        }
    }

    fun toggleSelectEntry(paneIndex: Int, entryId: String) {
        updateActiveTab(paneIndex) { tab ->
            val next = if (entryId in tab.selectedIds) tab.selectedIds - entryId else tab.selectedIds + entryId
            tab.copy(selectedIds = next)
        }
    }

    fun selectAll(paneIndex: Int, visible: List<FileEntry>) {
        updateActiveTab(paneIndex) { tab ->
            val all = visible.mapTo(mutableSetOf()) { it.id }
            tab.copy(selectedIds = if (tab.selectedIds == all) emptySet() else all)
        }
    }

    fun createFolder(paneIndex: Int, name: String) {
        val loc = paneOf(paneIndex).activeTab.location
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.createFolder(loc, name)
            postMessage(if (ok) "Created folder $name" else "Could not create folder $name")
            refreshPane(paneIndex)
        }
    }

    fun renameEntry(paneIndex: Int, entry: FileEntry, newName: String) {
        val loc = paneOf(paneIndex).activeTab.location
        if (loc is PaneLocation.ArchiveVirtualDir) {
            postMessage("Rename inside virtual archive is not supported")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.renameEntry(entry, newName)
            postMessage(if (ok) "Renamed to $newName" else "Rename failed (name exists or invalid)")
            refreshPane(paneIndex)
        }
    }

    fun deleteSelected(paneIndex: Int) {
        val tab = paneOf(paneIndex).activeTab
        val selected = tab.entries.filter { it.id in tab.selectedIds }
        if (selected.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            when (val loc = tab.location) {
                is PaneLocation.ArchiveVirtualDir -> {
                    val paths = selected.map { it.path }
                    runCatching {
                        CrateRustBridge.deleteFromArchive(loc.hostArchivePath, paths, loc.password)
                    }.onSuccess {
                        postMessage("Deleted ${paths.size} item(s) from archive")
                    }.onFailure {
                        postMessage("Archive delete failed: ${it.message}")
                    }
                }
                else -> {
                    var count = 0
                    selected.forEach { if (repo.deleteEntry(it)) count++ }
                    postMessage("Deleted $count of ${selected.size} item(s)")
                }
            }
            refreshPane(paneIndex)
        }
    }

    fun copyOrMoveToOtherPane(sourcePaneIndex: Int, move: Boolean) {
        val srcTab = paneOf(sourcePaneIndex).activeTab
        val dstPaneIndex = 1 - sourcePaneIndex
        val dstLoc = paneOf(dstPaneIndex).activeTab.location
        val items = srcTab.entries.filter { it.id in srcTab.selectedIds }
        if (items.isEmpty()) {
            postMessage("Select one or more items first")
            return
        }

        _state.update { it.copy(busyOverlayMessage = if (move) "Moving ${items.size} item(s)…" else "Copying ${items.size} item(s)…") }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                when {
                    srcTab.location is PaneLocation.ArchiveVirtualDir && dstLoc is PaneLocation.LocalDir -> {
                        val arc = srcTab.location
                        CrateRustBridge.extractArchive(
                            archivePath = arc.hostArchivePath,
                            destDir = dstLoc.path,
                            onlyEntries = items.map { it.path },
                            password = arc.password
                        )
                    }
                    srcTab.location is PaneLocation.LocalDir && dstLoc is PaneLocation.ArchiveVirtualDir -> {
                        CrateRustBridge.addToArchive(
                            archivePath = dstLoc.hostArchivePath,
                            sources = items.map { it.path },
                            innerDir = dstLoc.innerDir,
                            password = dstLoc.password
                        )
                    }
                    else -> {
                        items.forEach { item -> repo.copyOrMove(item, dstLoc, move) }
                    }
                }
            }
            _state.update { it.copy(busyOverlayMessage = null) }
            res.onSuccess {
                postMessage("${if (move) "Moved" else "Copied"} ${items.size} item(s) to opposite pane")
            }.onFailure { err ->
                postMessage("Transfer error: ${err.message}")
            }
            refreshPane(sourcePaneIndex)
            refreshPane(dstPaneIndex)
        }
    }

    fun extractArchive(
        sourcePaneIndex: Int,
        archiveEntry: FileEntry,
        toOppositePane: Boolean,
        password: String? = null,
    ) {
        val dstLoc = paneOf(1 - sourcePaneIndex).activeTab.location as? PaneLocation.LocalDir
        val curLoc = paneOf(sourcePaneIndex).activeTab.location as? PaneLocation.LocalDir
        val destPath = if (toOppositePane) {
            dstLoc?.path ?: File(archiveEntry.path).parent ?: defaultRoot
        } else {
            curLoc?.path ?: File(archiveEntry.path).parent ?: defaultRoot
        }
        val outDir = File(destPath, File(archiveEntry.name).nameWithoutExtension)
        _state.update { it.copy(busyOverlayMessage = "Extracting ${archiveEntry.name}…") }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                outDir.mkdirs()
                CrateRustBridge.extractArchive(archiveEntry.path, outDir.absolutePath, password = password)
            }
            _state.update { it.copy(busyOverlayMessage = null) }
            res.onSuccess { r ->
                postMessage("Extracted ${r.files} files to ${outDir.name}")
                refreshPane(1 - sourcePaneIndex)
                refreshPane(sourcePaneIndex)
            }.onFailure { err ->
                postMessage("Extract failed: ${err.message}")
            }
        }
    }

    fun compressSelection(paneIndex: Int, archiveName: String, format: ArchiveFormat, password: String?) {
        val tab = paneOf(paneIndex).activeTab
        val loc = tab.location as? PaneLocation.LocalDir ?: run {
            postMessage("Open a local directory to create an archive")
            return
        }
        val selected = tab.entries.filter { it.id in tab.selectedIds }
        if (selected.isEmpty()) {
            postMessage("Select files or folders to compress")
            return
        }
        val ext = when (format) {
            ArchiveFormat.ZIP -> ".zip"
            ArchiveFormat.SEVEN_Z -> ".7z"
            ArchiveFormat.TAR_ZST -> ".tar.zst"
        }
        val finalName = if (archiveName.lowercase().endsWith(ext)) archiveName else "$archiveName$ext"
        val destPath = File(loc.path, finalName).absolutePath
        _state.update { it.copy(busyOverlayMessage = "Creating $finalName…") }
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                CrateRustBridge.createArchive(
                    sources = selected.map { it.path },
                    destArchive = destPath,
                    format = format,
                    level = 5,
                    password = password?.ifBlank { null }
                )
            }
            _state.update { it.copy(busyOverlayMessage = null) }
            res.onSuccess {
                postMessage("Created $finalName")
                refreshPane(paneIndex)
            }.onFailure { err ->
                postMessage("Compress failed: ${err.message}")
            }
        }
    }

    fun computeDirStats(paneIndex: Int) {
        val loc = paneOf(paneIndex).activeTab.location as? PaneLocation.LocalDir ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { CrateRustBridge.scanDir(loc.path) }
                .onSuccess { stats ->
                    val msg = "${stats.fileCount} files, ${stats.dirCount} dirs (${formatBytes(stats.totalBytes.toLong())})"
                    updateActiveTab(paneIndex) { if (it.location == loc) it.copy(dirStats = msg) else it }
                }
                .onFailure { postMessage("Scan failed: ${it.message}") }
        }
    }

    fun inspectHashes(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { CrateRustBridge.computeHashes(path) }
                .onSuccess { hash ->
                    _state.update { it.copy(inspectedHashes = File(path).name to hash) }
                }
                .onFailure { postMessage("Hash error: ${it.message}") }
        }
    }

    fun dismissHashes() {
        _state.update { it.copy(inspectedHashes = null) }
    }

    fun inspectApk(path: String) {
        viewModelScope.launch {
            runCatching { apkManager.inspect(path) }
                .onSuccess { info -> _state.update { it.copy(inspectedApk = info) } }
                .onFailure { postMessage("APK inspect error: ${it.message}") }
        }
    }

    fun installApk(path: String) {
        viewModelScope.launch {
            runCatching { apkManager.install(path) }
                .onSuccess { msg -> postMessage(msg) }
                .onFailure { err -> postMessage("Install failed: ${err.message}") }
        }
    }

    fun dismissApkInspector() {
        _state.update { it.copy(inspectedApk = null) }
    }

    private fun listArchiveFolder(loc: PaneLocation.ArchiveVirtualDir): List<FileEntry> {
        val all = CrateRustBridge.listArchive(loc.hostArchivePath, loc.password)
        val prefix = loc.innerDir.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val dirs = linkedMapOf<String, FileEntry>()
        val files = mutableListOf<FileEntry>()
        for (item in all) {
            val clean = item.path.replace('\\', '/').trim('/')
            if (clean.isEmpty()) continue
            if (prefix.isNotEmpty() && !clean.startsWith(prefix)) continue
            val rest = clean.removePrefix(prefix)
            if (rest.isEmpty()) continue
            val slash = rest.indexOf('/')
            if (slash >= 0) {
                val dirName = rest.substring(0, slash)
                val fullInner = "$prefix$dirName"
                if (fullInner !in dirs) {
                    dirs[fullInner] = FileEntry(
                        id = "arcdir:$fullInner",
                        name = dirName,
                        path = fullInner,
                        isDir = true,
                        sizeBytes = 0L,
                        modifiedMs = item.modifiedMs,
                        isArchive = false,
                        isApkPackage = false,
                        mimeType = "inode/directory",
                        isEncryptedArchiveEntry = item.encrypted,
                    )
                }
            } else if (item.isDir) {
                val fullInner = "$prefix$rest"
                dirs[fullInner] = FileEntry(
                    id = "arcdir:$fullInner",
                    name = rest,
                    path = fullInner,
                    isDir = true,
                    sizeBytes = 0L,
                    modifiedMs = item.modifiedMs,
                    isArchive = false,
                    isApkPackage = false,
                    mimeType = "inode/directory",
                    isEncryptedArchiveEntry = item.encrypted,
                )
            } else {
                files += FileEntry(
                    id = "arcfile:$clean",
                    name = rest,
                    path = clean,
                    isDir = false,
                    sizeBytes = item.size.toLong(),
                    modifiedMs = item.modifiedMs,
                    isArchive = false,
                    isApkPackage = false,
                    mimeType = "application/octet-stream",
                    isEncryptedArchiveEntry = item.encrypted,
                )
            }
        }
        return (dirs.values.sortedBy { it.name.lowercase() }) + files.sortedBy { it.name.lowercase() }
    }

    // -------------------------------------------------------------------------
    // Network (SMB / SFTP / Wi-Fi Server)
    // -------------------------------------------------------------------------

    fun updateSmbProfile(profile: SmbProfile) {
        _state.update { it.copy(network = it.network.copy(smbProfile = profile)) }
    }

    fun connectAndListSmb(dirPath: String = _state.value.network.smbPath) {
        val prof = _state.value.network.smbProfile
        if (prof.host.isBlank() || prof.share.isBlank()) {
            _state.update { it.copy(network = it.network.copy(error = "Enter SMB host and share name")) }
            return
        }
        _state.update { it.copy(network = it.network.copy(busy = true, error = null)) }
        viewModelScope.launch {
            runCatching { smbClient.list(prof, dirPath) }
                .onSuccess { entries ->
                    _state.update {
                        it.copy(network = it.network.copy(smbPath = dirPath, smbEntries = entries, busy = false))
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(network = it.network.copy(busy = false, error = "SMB error: ${err.message}"))
                    }
                }
        }
    }

    fun downloadSmbEntry(entry: RemoteEntry) {
        if (entry.isDir) {
            connectAndListSmb(entry.path)
            return
        }
        val destDir = activeLocalDirOrDefault()
        val outFile = File(destDir, entry.name)
        val prof = _state.value.network.smbProfile
        _state.update { it.copy(network = it.network.copy(busy = true, error = null)) }
        viewModelScope.launch {
            runCatching { smbClient.download(prof, entry.path, outFile) }
                .onSuccess {
                    _state.update { it.copy(network = it.network.copy(busy = false)) }
                    postMessage("Downloaded ${entry.name} via SMB")
                    refreshPane(_state.value.activePaneIndex)
                }
                .onFailure { err ->
                    _state.update { it.copy(network = it.network.copy(busy = false, error = err.message)) }
                }
        }
    }

    fun uploadSelectedToSmb() {
        val selected = selectedLocalFilesInActivePane()
        if (selected.isEmpty()) {
            postMessage("Select local files in the active pane first")
            return
        }
        val prof = _state.value.network.smbProfile
        val remoteDir = _state.value.network.smbPath
        _state.update { it.copy(network = it.network.copy(busy = true, error = null)) }
        viewModelScope.launch {
            runCatching { selected.forEach { smbClient.upload(prof, it, remoteDir) } }
                .onSuccess {
                    _state.update { it.copy(network = it.network.copy(busy = false)) }
                    postMessage("Uploaded ${selected.size} file(s) to SMB")
                    connectAndListSmb(remoteDir)
                }
                .onFailure { err ->
                    _state.update { it.copy(network = it.network.copy(busy = false, error = err.message)) }
                }
        }
    }

    fun updateSftpProfile(profile: SftpProfile) {
        _state.update { it.copy(network = it.network.copy(sftpProfile = profile)) }
    }

    fun connectAndListSftp(dirPath: String = _state.value.network.sftpProfile.remotePath) {
        val prof = _state.value.network.sftpProfile
        if (prof.host.isBlank() || prof.username.isBlank()) {
            _state.update { it.copy(network = it.network.copy(error = "Enter SFTP host and username")) }
            return
        }
        _state.update { it.copy(network = it.network.copy(busy = true, error = null)) }
        viewModelScope.launch {
            runCatching { sftpClient.list(prof, dirPath) }
                .onSuccess { entries ->
                    _state.update {
                        it.copy(network = it.network.copy(sftpPath = dirPath, sftpEntries = entries, busy = false))
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(network = it.network.copy(busy = false, error = "SFTP error: ${err.message}")) }
                }
        }
    }

    fun downloadSftpEntry(entry: RemoteEntry) {
        if (entry.isDir) {
            connectAndListSftp(entry.path)
            return
        }
        val destDir = activeLocalDirOrDefault()
        val outFile = File(destDir, entry.name)
        val prof = _state.value.network.sftpProfile
        _state.update { it.copy(network = it.network.copy(busy = true, error = null)) }
        viewModelScope.launch {
            runCatching { sftpClient.download(prof, entry.path, outFile) }
                .onSuccess {
                    _state.update { it.copy(network = it.network.copy(busy = false)) }
                    postMessage("Downloaded ${entry.name} via SFTP")
                    refreshPane(_state.value.activePaneIndex)
                }
                .onFailure { err ->
                    _state.update { it.copy(network = it.network.copy(busy = false, error = err.message)) }
                }
        }
    }

    fun uploadSelectedToSftp() {
        val selected = selectedLocalFilesInActivePane()
        if (selected.isEmpty()) {
            postMessage("Select local files in the active pane first")
            return
        }
        val prof = _state.value.network.sftpProfile
        val remoteDir = _state.value.network.sftpPath
        _state.update { it.copy(network = it.network.copy(busy = true, error = null)) }
        viewModelScope.launch {
            runCatching { selected.forEach { sftpClient.upload(prof, it, remoteDir) } }
                .onSuccess {
                    _state.update { it.copy(network = it.network.copy(busy = false)) }
                    postMessage("Uploaded ${selected.size} file(s) to SFTP")
                    connectAndListSftp(remoteDir)
                }
                .onFailure { err ->
                    _state.update { it.copy(network = it.network.copy(busy = false, error = err.message)) }
                }
        }
    }

    fun toggleWifiFileServer() {
        val running = wifiServer.isRunning
        if (running) {
            viewModelScope.launch(Dispatchers.IO) {
                wifiServer.stop()
                _state.update { it.copy(network = it.network.copy(wifiServerRunning = false)) }
                postMessage("Stopped Wi-Fi HTTP/FTP server")
            }
        } else {
            val root = activeLocalDirOrDefault()
            val rootFile = File(root)
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { wifiServer.start(rootFile) }
                    .onSuccess {
                        val ip = wifiServer.localIpAddress()
                        _state.update {
                            it.copy(
                                network = it.network.copy(
                                    wifiServerRunning = true,
                                    wifiIp = ip,
                                    wifiRootPath = root
                                )
                            )
                        }
                        postMessage("Wi-Fi Server live at http://$ip:8080")
                    }
                    .onFailure { err -> postMessage("Server error: ${err.message}") }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Ferry LAN Share (Rust rf-nearby)
    // -------------------------------------------------------------------------

    fun startLanNode(deviceName: String = _state.value.lan.deviceName) {
        if (nearbyBridge != null || lanStarting) return
        lanStarting = true
        val app = getApplication<Application>()
        CrateTransferService.update(app, "Crate Ferry LAN", "Listening on _crate._udp.local.")

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val stateDir = File(app.filesDir, "nearby_state").apply { mkdirs() }.absolutePath
                val preferredInbox = File(defaultRoot, "Download/Crate")
                val inboxDir = if (preferredInbox.exists() || preferredInbox.mkdirs()) {
                    preferredInbox.absolutePath
                } else {
                    File(app.getExternalFilesDir("Inbox") ?: app.filesDir, "Crate").apply { mkdirs() }.absolutePath
                }
                val bridge = CrateRustBridge.startLanNode(
                    deviceName = deviceName.ifBlank { "Crate Android" },
                    stateDir = stateDir,
                    inboxDir = inboxDir,
                    autoAcceptTrusted = false,
                    listener = object : NearbyEventCallback {
                        override fun onPeersChanged(peers: List<PeerInfo>) {
                            _state.update { it.copy(lan = it.lan.copy(peers = peers)) }
                        }

                        override fun onOffer(offer: OfferInfo) {
                            _state.update {
                                it.copy(lan = it.lan.copy(incomingOffers = it.lan.incomingOffers + offer))
                            }
                            CrateTransferService.update(
                                app,
                                "Incoming Ferry Offer",
                                "${offer.peerName} wants to send ${offer.itemNames.size} item(s)"
                            )
                        }

                        override fun onReceiving(offer: OfferInfo) {
                            upsertLanTransfer(
                                TransferProgressItem(
                                    id = offer.transferId.toLong(),
                                    label = "Receiving from ${offer.peerName}",
                                    done = 0L,
                                    total = offer.totalBytes.toLong(),
                                )
                            )
                        }

                        override fun onProgress(transferId: ULong, done: ULong, total: ULong) {
                            val d = done.toLong()
                            val t = total.toLong()
                            upsertLanTransfer(
                                TransferProgressItem(
                                    id = transferId.toLong(),
                                    label = "LAN Transfer #${transferId}",
                                    done = d,
                                    total = t
                                )
                            )
                            val pct = if (t > 0) ((d * 100L) / t).toInt() else 0
                            CrateTransferService.update(app, "Crate Ferry Transfer", "${formatBytes(d)} / ${formatBytes(t)}", pct, 100)
                        }

                        override fun onFinished(transferId: ULong, ok: Boolean, error: String, paths: List<String>) {
                            val id = transferId.toLong()
                            _state.update { s ->
                                val list = s.lan.lanTransfers.map { item ->
                                    if (item.id == id) {
                                        item.copy(
                                            done = item.total,
                                            doneOk = ok,
                                            message = if (ok) "Saved ${paths.size} file(s)" else error
                                        )
                                    } else {
                                        item
                                    }
                                }
                                s.copy(lan = s.lan.copy(lanTransfers = list))
                            }
                            refreshPane(0)
                            refreshPane(1)
                            CrateTransferService.update(app, "Crate Ferry LAN", if (ok) "Transfer complete" else "Transfer failed: $error")
                        }

                        override fun onPairingCode(peerId: String, code: String) {
                            val name = _state.value.lan.peers.firstOrNull { it.id == peerId }?.name ?: peerId
                            _state.update {
                                it.copy(lan = it.lan.copy(pairingPrompt = PairingPromptState(peerId, name, code)))
                            }
                        }

                        override fun onPaired(peerId: String, ok: Boolean) {
                            _state.update { it.copy(lan = it.lan.copy(pairingPrompt = null)) }
                            postMessage(if (ok) "Device paired!" else "Pairing declined")
                        }

                        override fun onStatus(ready: Boolean, reason: String) {
                            _state.update {
                                it.copy(
                                    lan = it.lan.copy(
                                        statusReady = ready,
                                        statusReason = if (ready) "Ready (_crate._udp.local.)" else reason
                                    )
                                )
                            }
                        }
                    }
                )
                nearbyBridge = bridge
                bridge.setVisibility(_state.value.lan.visibility)
                _state.update {
                    it.copy(
                        lan = it.lan.copy(
                            running = true,
                            deviceName = deviceName,
                            deviceId = bridge.deviceId(),
                            fingerprint = bridge.fingerprint(),
                            port = bridge.port().toInt(),
                            statusReady = true,
                            statusReason = "Ready (_crate._udp.local.)"
                        )
                    )
                }
            } catch (err: Exception) {
                postMessage("LAN Ferry start failed: ${err.message}")
            } finally {
                lanStarting = false
            }
        }
    }

    fun stopLanNode() {
        val bridge = nearbyBridge
        nearbyBridge = null
        CrateTransferService.stop(getApplication())
        _state.update {
            it.copy(
                lan = it.lan.copy(
                    running = false,
                    statusReady = false,
                    statusReason = "Stopped",
                    peers = emptyList(),
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { bridge?.shutdown() }
        }
    }

    fun setLanVisibility(mode: VisibilityMode) {
        _state.update { it.copy(lan = it.lan.copy(visibility = mode)) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nearbyBridge?.setVisibility(mode) }
        }
    }

    fun refreshLanPeers() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nearbyBridge?.refresh() }
        }
    }

    fun pairPeer(peerId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nearbyBridge?.pair(peerId) }
                .onFailure { postMessage("Pair failed: ${errOrDefault(it)}") }
        }
    }

    fun confirmPairing(peerId: String, accept: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nearbyBridge?.confirmPairing(peerId, accept) }
            _state.update { it.copy(lan = it.lan.copy(pairingPrompt = null)) }
        }
    }

    fun sendToPeer(peerId: String, paths: List<String>) {
        if (paths.isEmpty()) {
            postMessage("Select files in Explorer or share from Android first")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val id = nearbyBridge?.sendPaths(peerId, paths) ?: error("Ferry is offline")
                upsertLanTransfer(
                    TransferProgressItem(
                        id = id.toLong(),
                        label = "Sending ${paths.size} item(s)",
                        done = 0L,
                        total = paths.sumOf { File(it).length() },
                    )
                )
                _state.update { it.copy(lan = it.lan.copy(pendingSharePaths = emptyList())) }
            }.onFailure { postMessage("Send failed: ${errOrDefault(it)}") }
        }
    }

    fun sendToAddress(address: String, paths: List<String>) {
        if (paths.isEmpty()) {
            postMessage("Select files in Explorer first")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val id = nearbyBridge?.sendToAddress(address.trim(), paths) ?: error("Ferry is offline")
                upsertLanTransfer(
                    TransferProgressItem(
                        id = id.toLong(),
                        label = "Direct send -> $address",
                        done = 0L,
                        total = paths.sumOf { File(it).length() },
                    )
                )
            }.onFailure { postMessage("Direct send failed: ${errOrDefault(it)}") }
        }
    }

    fun acceptOffer(offerId: ULong) {
        val destDir = activeLocalDirOrDefault()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nearbyBridge?.acceptOffer(offerId, destDir) }
                .onSuccess {
                    _state.update { s ->
                        s.copy(lan = s.lan.copy(incomingOffers = s.lan.incomingOffers.filterNot { it.id == offerId }))
                    }
                }
                .onFailure { postMessage("Accept error: ${errOrDefault(it)}") }
        }
    }

    fun rejectOffer(offerId: ULong) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { nearbyBridge?.rejectOffer(offerId) }
            _state.update { s ->
                s.copy(lan = s.lan.copy(incomingOffers = s.lan.incomingOffers.filterNot { it.id == offerId }))
            }
        }
    }

    fun queueSharedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val staged = repo.stageUrisToCache(uris)
            if (staged.isNotEmpty()) {
                _state.update { s ->
                    s.copy(lan = s.lan.copy(pendingSharePaths = (s.lan.pendingSharePaths + staged).distinct()))
                }
                postMessage("Ready to send ${staged.size} shared file(s) via Crate Ferry")
            }
        }
    }

    fun stageActiveSelectionForLan() {
        val paths = selectedLocalPathsInActivePane()
        if (paths.isEmpty()) {
            postMessage("Select local files or folders in Explorer first")
            return
        }
        _state.update { s ->
            s.copy(lan = s.lan.copy(pendingSharePaths = (s.lan.pendingSharePaths + paths).distinct()))
        }
        postMessage("Staged ${paths.size} item(s) for Crate Ferry LAN")
    }

    fun clearPendingSharePaths() {
        _state.update { it.copy(lan = it.lan.copy(pendingSharePaths = emptyList())) }
    }

    // -------------------------------------------------------------------------
    // Segmented Download Accelerator (Rust rf-download)
    // -------------------------------------------------------------------------

    fun startSegmentedDownload(
        url: String,
        destDir: String = activeLocalDirOrDefault(),
        fileName: String? = null,
        expectedSha256: String? = null,
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            postMessage("Enter a valid http:// or https:// URL")
            return
        }
        val task = DownloadTaskState(
            url = cleanUrl,
            destDir = destDir,
            fileName = fileName?.ifBlank { null } ?: cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "download.bin" },
            expectedSha256 = expectedSha256?.ifBlank { null },
        )
        _state.update { it.copy(downloads = listOf(task) + it.downloads) }
        launchDownloadWorker(task, task.handle)
    }

    private fun launchDownloadWorker(task: DownloadTaskState, handle: DownloadHandle) {
        val app = getApplication<Application>()
        CrateTransferService.update(app, "Crate Accelerator", "Downloading ${task.fileName}")

        viewModelScope.launch(Dispatchers.IO) {
            var lastTick = 0L
            var lastPhase = ""
            val result = runCatching {
                CrateRustBridge.downloadSegmented(
                    url = task.url,
                    destDir = task.destDir,
                    fileName = task.fileName.ifBlank { null },
                    expectedSha256 = task.expectedSha256,
                    handle = handle,
                    onProgress = progress@{ info: DownloadStatusInfo ->
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastTick < 150 && info.phase == lastPhase) return@progress
                        lastPhase = info.phase
                        lastTick = now
                        updateDownload(task.id) { cur ->
                            cur.copy(
                                phase = info.phase,
                                finalPath = info.finalPath.ifBlank { cur.finalPath },
                                downloadedBytes = info.downloadedBytes.toLong(),
                                totalBytes = info.totalBytes.toLong(),
                                speedBps = info.speedBps.toLong(),
                                etaSeconds = info.etaSeconds.toLong(),
                                activeStreams = info.activeStreams.toInt(),
                            )
                        }
                        val pct = if (info.totalBytes > 0UL) {
                            ((info.downloadedBytes.toDouble() / info.totalBytes.toDouble()) * 100.0).toInt()
                        } else 0
                        CrateTransferService.update(
                            app,
                            "Crate Accelerator (${info.activeStreams}x)",
                            "${task.fileName} • ${formatBytes(info.speedBps.toLong())}/s",
                            pct,
                            100
                        )
                    }
                )
            }
            result.onSuccess { outPath ->
                when (outPath) {
                    "PAUSED" -> {
                        updateDownload(task.id) {
                            it.copy(phase = "paused", paused = true, speedBps = 0L)
                        }
                        CrateTransferService.update(app, "Crate Accelerator", "Paused: ${task.fileName}")
                    }
                    "CANCELLED" -> {
                        updateDownload(task.id) {
                            it.copy(phase = "cancelled", error = "Cancelled", speedBps = 0L, paused = false)
                        }
                    }
                    else -> {
                        updateDownload(task.id) {
                            it.copy(phase = "completed", finalPath = outPath, speedBps = 0L, etaSeconds = 0L, paused = false)
                        }
                        postMessage("Saved ${File(outPath).name}")
                        refreshPane(0)
                        refreshPane(1)
                    }
                }
            }.onFailure { err ->
                updateDownload(task.id) {
                    it.copy(phase = "failed", error = err.message ?: "Download error", speedBps = 0L, paused = false)
                }
            }
        }
    }

    fun togglePauseDownload(id: String) {
        val task = _state.value.downloads.firstOrNull { it.id == id } ?: return
        if (task.paused || task.phase == "failed") {
            val freshHandle = CrateRustBridge.createDownloadController()
            val updated = task.copy(
                paused = false,
                phase = "resuming",
                error = null,
                handle = freshHandle,
            )
            updateDownload(id) { updated }
            launchDownloadWorker(updated, freshHandle)
        } else {
            task.handle.pause()
            updateDownload(id) { it.copy(paused = true, phase = "pausing", speedBps = 0L) }
        }
    }

    fun cancelDownload(id: String) {
        val task = _state.value.downloads.firstOrNull { it.id == id } ?: return
        task.handle.cancel()
        updateDownload(id) { it.copy(phase = "cancelled", paused = false, error = "Cancelled", speedBps = 0L) }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    fun activeLocalDirOrDefault(): String =
        (paneOf(_state.value.activePaneIndex).activeTab.location as? PaneLocation.LocalDir)?.path
            ?: defaultRoot

    fun selectedLocalPathsInActivePane(): List<String> {
        val tab = paneOf(_state.value.activePaneIndex).activeTab
        if (tab.location !is PaneLocation.LocalDir) return emptyList()
        return tab.entries.filter { it.id in tab.selectedIds }.map { it.path }
    }

    private fun selectedLocalFilesInActivePane(): List<File> =
        selectedLocalPathsInActivePane().map(::File).filter { it.isFile }

    private fun paneOf(index: Int): PaneState =
        if (index == 0) _state.value.leftPane else _state.value.rightPane

    private fun updatePane(index: Int, transform: (PaneState) -> PaneState) {
        _state.update { s ->
            if (index == 0) s.copy(leftPane = transform(s.leftPane))
            else s.copy(rightPane = transform(s.rightPane))
        }
    }

    private fun updateActiveTab(paneIndex: Int, transform: (PaneTab) -> PaneTab) {
        updatePane(paneIndex) { pane ->
            val idx = pane.activeTabIndex.coerceIn(pane.tabs.indices)
            val updated = pane.tabs.toMutableList()
            updated[idx] = transform(updated[idx])
            pane.copy(tabs = updated)
        }
    }

    private fun navigateTab(paneIndex: Int, location: PaneLocation, title: String) {
        updateActiveTab(paneIndex) {
            it.copy(location = location, title = title, selectedIds = emptySet(), dirStats = null,
                filterQuery = "", entries = emptyList(), loading = true, error = null, scanId = 0)
        }
        refreshPane(paneIndex)
    }

    private fun upsertLanTransfer(item: TransferProgressItem) {
        _state.update { s ->
            val list = s.lan.lanTransfers.toMutableList()
            val idx = list.indexOfFirst { it.id == item.id }
            if (idx >= 0) list[idx] = item else list.add(0, item)
            s.copy(lan = s.lan.copy(lanTransfers = list))
        }
    }

    private fun updateDownload(id: String, transform: (DownloadTaskState) -> DownloadTaskState) {
        _state.update { s ->
            s.copy(downloads = s.downloads.map { if (it.id == id) transform(it) else it })
        }
    }

    private fun errOrDefault(t: Throwable): String = t.message ?: t::class.java.simpleName

    private fun postMessage(msg: String) {
        _state.update { it.copy(snackbarMessage = msg) }
    }
}
