package com.crate.explorer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.DualPaneScreen
import com.crate.explorer.ui.explorer.ExplorerViewModel
import com.crate.explorer.ui.network.NetworkScreen
import com.crate.explorer.ui.theme.Appearance
import com.crate.explorer.ui.theme.CrateTheme
import com.crate.explorer.ui.theme.CrateThemeTokens
import com.crate.explorer.ui.transfer.TransferScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: ExplorerViewModel by viewModels()

    private val allFilesLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.recheckPermissions()
    }

    private val legacyStorageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.recheckPermissions()
    }

    private val safTreeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        viewModel.onSafTreeGranted(viewModel.state.value.activePaneIndex, uri)
    }

    private val pickFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.queueSharedUris(uris)
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIncomingShareIntent(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            var currentNav by rememberSaveable { mutableIntStateOf(0) }
            // Progress ticks belong to Transfers. Keep the file panes out of that update loop.
            val screenState = remember(currentNav) {
                val showTransfers = currentNav == 2
                viewModel.state.map { state ->
                    if (showTransfers) state else state.copy(
                        downloads = emptyList(),
                        lan = state.lan.copy(lanTransfers = emptyList())
                    )
                }.distinctUntilChanged()
            }
            val uiState by screenState.collectAsState(initial = viewModel.state.value)
            CrateTheme(uiState.appearance) {
                val colors = CrateThemeTokens.colors
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                val openDrawer: () -> Unit = { scope.launch { drawer.open() } }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(uiState.snackbarMessage) {
                    val msg = uiState.snackbarMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearSnackbar()
                }

                var choosingTheme by rememberSaveable { mutableStateOf(false) }
                BackHandler(currentNav != 0) { currentNav = 0 }
                LaunchedEffect(uiState.lan.pendingSharePaths) {
                    if (uiState.lan.pendingSharePaths.isNotEmpty()) currentNav = 2
                }
                if (choosingTheme) {
                    AlertDialog(
                        onDismissRequest = { choosingTheme = false },
                        title = { Text("Appearance") },
                        text = {
                            Column {
                                Appearance.entries.filter { it != Appearance.Dynamic || Build.VERSION.SDK_INT >= 31 }.forEach { mode ->
                                    Surface(
                                        onClick = { viewModel.setAppearance(mode) },
                                        shape = MaterialTheme.shapes.medium,
                                        color = if (uiState.appearance == mode) colors.accentSoft else Color.Transparent
                                    ) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(selected = uiState.appearance == mode, onClick = { viewModel.setAppearance(mode) })
                                            Text(when (mode) {
                                                Appearance.System -> "Follow system"
                                                Appearance.Black -> "Black · AMOLED"
                                                Appearance.Dynamic -> "Wallpaper colors"
                                                else -> "Crate ${mode.name}"
                                            })
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { choosingTheme = false }) { Text("Done") } }
                    )
                }
                ModalNavigationDrawer(
                    drawerState = drawer,
                    gesturesEnabled = drawer.isOpen,
                    drawerContent = {
                        PlacesDrawer(uiState, viewModel,
                            navigate = { route ->
                                currentNav = route
                                scope.launch { drawer.close() }
                            },
                            appearance = { choosingTheme = true },
                            saf = { requestSafFolder(it) },
                            pick = { pickFilesLauncher.launch(arrayOf("*/*")) }
                        )
                    }
                ) {
                    Scaffold(
                        containerColor = colors.surface,
                        topBar = {
                            if (currentNav != 0) {
                                Row(Modifier.fillMaxWidth().background(colors.toolbar).statusBarsPadding().height(56.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = openDrawer) { Icon(Icons.Outlined.Menu, "Navigation", tint = Color.White) }
                                    Text(if (currentNav == 1) "Network" else "Transfers",
                                        fontSize = 20.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                }
                            }
                        },
                        snackbarHost = {
                            SnackbarHost(snackbarHostState) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = colors.elevated,
                                    contentColor = colors.text,
                                    actionColor = colors.accent,
                                )
                            }
                        },
                        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    ) { padding ->
                        Column(modifier = Modifier.padding(padding).imePadding()) {
                            // Show incoming Ferry offers from any tab so they're never missed
                            if (currentNav != 2 && uiState.lan.incomingOffers.isNotEmpty()) {
                                if (currentNav == 0) Spacer(Modifier.statusBarsPadding())
                                val offer = uiState.lan.incomingOffers.first()
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = colors.accentSoft,
                                    border = BorderStroke(1.dp, colors.accentBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Ferry from ${offer.peerName}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${offer.itemNames.size} item(s) • ${formatBytes(offer.totalBytes.toLong())}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                color = colors.muted
                                            )
                                        }
                                        Button(
                                            onClick = { viewModel.acceptOffer(offer.id) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.accent,
                                                contentColor = colors.onAccent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.heightIn(min = 40.dp)
                                        ) {
                                            Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.rejectOffer(offer.id) },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, colors.border),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = colors.elevated,
                                                contentColor = colors.text
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.heightIn(min = 40.dp)
                                        ) {
                                            Text("Reject", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                when (currentNav) {
                                    0 -> DualPaneScreen(
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        openDrawer = openDrawer,
                                        onRequestAllFilesAccess = { requestAllFilesAccess() },
                                        onOpenTransfersTab = { currentNav = 2 }
                                    )
                                    1 -> NetworkScreen(uiState = uiState, viewModel = viewModel)
                                    else -> TransferScreen(
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        onPickFilesForLan = { pickFilesLauncher.launch(arrayOf("*/*")) }
                                    )
                                }
                            }
                        }
                    }
                }

                BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

                // Global 6-digit Ferry pairing confirmation dialog
                uiState.lan.pairingPrompt?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = { viewModel.confirmPairing(prompt.peerId, false) },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = colors.elevated,
                        titleContentColor = colors.text,
                        textContentColor = colors.muted,
                        title = {
                            Text("Pair with ${prompt.peerName}", fontWeight = FontWeight.SemiBold)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "Confirm the 6-digit code matches the other Crate device:",
                                    color = colors.muted,
                                    fontSize = 13.sp
                                )
                                Surface(
                                    color = colors.input,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        prompt.code,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 4.sp,
                                        color = colors.accent,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = { viewModel.confirmPairing(prompt.peerId, true) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                )
                            ) {
                                Text("Confirm Pair")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.confirmPairing(prompt.peerId, false) }) {
                                Text("Decline", color = colors.muted)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.recheckPermissions()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val u = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (u != null) uris += u
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) uris += list
            }
        }
        if (uris.isNotEmpty()) {
            viewModel.queueSharedUris(uris)
        }
    }

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { allFilesLauncher.launch(intent) }.onFailure {
                allFilesLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyStorageLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun requestSafFolder(subFolder: String) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, viewModel.buildSafInitialUri(subFolder))
        }
        safTreeLauncher.launch(intent)
    }
}
