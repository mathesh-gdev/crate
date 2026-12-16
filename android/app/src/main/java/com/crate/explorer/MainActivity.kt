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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.DualPaneScreen
import com.crate.explorer.ui.explorer.ExplorerViewModel
import com.crate.explorer.ui.network.NetworkScreen
import com.crate.explorer.ui.theme.CrateTheme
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

    @OptIn(ExperimentalMaterial3Api::class)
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
                val uiState by viewModel.state.collectAsState()
                var currentNav by rememberSaveable { mutableIntStateOf(if (uiState.lan.pendingSharePaths.isNotEmpty()) 2 else 0) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(uiState.snackbarMessage) {
                    val msg = uiState.snackbarMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearSnackbar()
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    when (currentNav) {
                                        0 -> "Crate Explorer"
                                        1 -> "Network & Servers"
                                        else -> "Ferry & Accelerator"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = currentNav == 0,
                                onClick = { currentNav = 0 },
                                icon = { Icon(Icons.Outlined.Folder, null) },
                                label = { Text("Explorer") }
                            )
                            NavigationBarItem(
                                selected = currentNav == 1,
                                onClick = { currentNav = 1 },
                                icon = { Icon(Icons.Outlined.Wifi, null) },
                                label = { Text("Network") }
                            )
                            NavigationBarItem(
                                selected = currentNav == 2,
                                onClick = { currentNav = 2 },
                                icon = { Icon(Icons.Outlined.Download, null) },
                                label = { Text("Transfers") }
                            )
                        }
                    }
                ) { padding ->
                    Column(modifier = Modifier.padding(padding)) {
                        // Show incoming Ferry offers from any tab so they're never missed
                        if (currentNav != 2 && uiState.lan.incomingOffers.isNotEmpty()) {
                            val offer = uiState.lan.incomingOffers.first()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Ferry from ${offer.peerName}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "${offer.itemNames.size} item(s) • ${formatBytes(offer.totalBytes.toLong())}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Button(onClick = { viewModel.acceptOffer(offer.id) }) { Text("Accept") }
                                    OutlinedButton(onClick = { viewModel.rejectOffer(offer.id) }) { Text("Reject") }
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
                        title = { Text("Pair with ${prompt.peerName}") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Confirm the 6-digit code matches the other Crate device:")
                                Text(
                                    prompt.code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        confirmButton = {
                            Button(onClick = { viewModel.confirmPairing(prompt.peerId, true) }) { Text("Confirm Pair") }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.confirmPairing(prompt.peerId, false) }) { Text("Decline") }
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
