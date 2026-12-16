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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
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

    private val safTreeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        viewModel.onSafTreeGranted(viewModel.state.value.activePaneIndex, uri)
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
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
                    androidx.compose.foundation.layout.Box(modifier = Modifier.padding(padding)) {
                        when (currentNav) {
                            0 -> DualPaneScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onRequestAllFilesAccess = { requestAllFilesAccess() },
                                onRequestSafFolder = { sub -> requestSafFolder(sub) },
                                onOpenTransfersTab = { currentNav = 2 }
                            )
                            1 -> NetworkScreen(uiState = uiState, viewModel = viewModel)
                            else -> TransferScreen(uiState = uiState, viewModel = viewModel)
                        }
                    }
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
