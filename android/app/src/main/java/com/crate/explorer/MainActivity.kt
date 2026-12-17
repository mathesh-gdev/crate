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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.crate.explorer.ui.theme.CrateColors
import com.crate.explorer.ui.theme.CrateTheme
import com.crate.explorer.ui.theme.CrateThemeTokens
import com.crate.explorer.ui.transfer.TransferScreen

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
            CrateTheme {
                val colors = CrateThemeTokens.colors
                val uiState by viewModel.state.collectAsState()
                var currentNav by rememberSaveable { mutableIntStateOf(if (uiState.lan.pendingSharePaths.isNotEmpty()) 2 else 0) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(uiState.snackbarMessage) {
                    val msg = uiState.snackbarMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearSnackbar()
                }

                val routeBadge = when (currentNav) {
                    0 -> "PANE ${uiState.activePaneIndex + 1}"
                    1 -> "NETWORK"
                    else -> "TRANSFERS"
                }

                Scaffold(
                    containerColor = colors.shell,
                    topBar = {
                        WorkbenchTopBar(
                            colors = colors,
                            routeBadge = routeBadge,
                        )
                    },
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                shape = RoundedCornerShape(4.dp),
                                containerColor = colors.elevated,
                                contentColor = colors.text,
                                actionColor = colors.accent,
                            )
                        }
                    },
                    bottomBar = {
                        WorkbenchBottomBar(
                            colors = colors,
                            currentNav = currentNav,
                            onSelectNav = { currentNav = it },
                        )
                    }
                ) { padding ->
                    Column(modifier = Modifier.padding(padding)) {
                        // Show incoming Ferry offers from any tab so they're never missed
                        if (currentNav != 2 && uiState.lan.incomingOffers.isNotEmpty()) {
                            val offer = uiState.lan.incomingOffers.first()
                            Surface(
                                shape = RoundedCornerShape(6.dp),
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
                                        shape = RoundedCornerShape(4.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accent,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    ) {
                                        Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.rejectOffer(offer.id) },
                                        shape = RoundedCornerShape(4.dp),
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

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentNav) {
                                0 -> DualPaneScreen(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    onRequestAllFilesAccess = { requestAllFilesAccess() },
                                    onRequestSafFolder = { sub -> requestSafFolder(sub) },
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

                // Global 6-digit Ferry pairing confirmation dialog
                uiState.lan.pairingPrompt?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = { viewModel.confirmPairing(prompt.peerId, false) },
                        shape = RoundedCornerShape(6.dp),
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
                                    shape = RoundedCornerShape(4.dp),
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
                                shape = RoundedCornerShape(4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = Color.White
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

@Composable
private fun WorkbenchTopBar(
    colors: CrateColors,
    routeBadge: String,
) {
    Surface(
        color = colors.frame,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .background(colors.accent, RoundedCornerShape(6.dp))
                ) {
                    Text(
                        text = "C",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "CRATE",
                    color = colors.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = colors.elevated,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        text = routeBadge,
                        color = colors.muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)
        }
    }
}

@Composable
private fun WorkbenchBottomBar(
    colors: CrateColors,
    currentNav: Int,
    onSelectNav: (Int) -> Unit,
) {
    Surface(
        color = colors.frame,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WorkbenchNavItem(
                    label = "Explorer",
                    icon = Icons.Outlined.Folder,
                    selected = currentNav == 0,
                    colors = colors,
                    onClick = { onSelectNav(0) },
                    modifier = Modifier.weight(1f)
                )
                WorkbenchNavItem(
                    label = "Network",
                    icon = Icons.Outlined.Wifi,
                    selected = currentNav == 1,
                    colors = colors,
                    onClick = { onSelectNav(1) },
                    modifier = Modifier.weight(1f)
                )
                WorkbenchNavItem(
                    label = "Transfers",
                    icon = Icons.Outlined.Download,
                    selected = currentNav == 2,
                    colors = colors,
                    onClick = { onSelectNav(2) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WorkbenchNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    colors: CrateColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = if (selected) colors.accentSoft else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.accentBorder) else null,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(2.dp)
                        .background(colors.accent, RoundedCornerShape(1.dp))
                )
                Spacer(Modifier.height(3.dp))
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.accent else colors.muted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.text else colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
