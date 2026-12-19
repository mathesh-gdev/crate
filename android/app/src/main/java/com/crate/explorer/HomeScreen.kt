package com.crate.explorer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crate.explorer.data.storage.formatBytes
import com.crate.explorer.ui.explorer.ExplorerUiState
import com.crate.explorer.ui.explorer.ExplorerViewModel
import com.crate.explorer.ui.theme.CrateThemeTokens

@Composable
internal fun HomeScreen(
    state: ExplorerUiState,
    model: ExplorerViewModel,
    browse: () -> Unit,
    grant: () -> Unit,
    transfers: () -> Unit,
    pick: () -> Unit,
    saf: (String) -> Unit,
) {
    val c = CrateThemeTokens.colors
    val internal = state.volumes.firstOrNull { it.id == "internal" }
    val folders = listOf(
        Triple("Downloads", "Download", Icons.Outlined.Download),
        Triple("Camera", "DCIM", Icons.Outlined.CameraAlt),
        Triple("Pictures", "Pictures", Icons.Outlined.Image),
        Triple("Documents", "Documents", Icons.Outlined.Description),
        Triple("Music", "Music", Icons.Outlined.MusicNote),
        Triple("Videos", "Movies", Icons.Outlined.Movie),
    )
    LaunchedEffect(Unit) { model.refreshVolumes() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 900.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp)
    ) {
        item {
            Surface(onClick = {
                if (!state.hasAllFilesPermission) grant()
                else { internal?.let { model.switchVolume(state.activePaneIndex, it) }; browse() }
            }, shape = MaterialTheme.shapes.extraLarge, color = c.elevated) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.linearGradient(listOf(c.accentSoft, c.secondary.copy(alpha = .06f))))
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val total = internal?.totalBytes ?: 0L
                    val free = internal?.freeBytes ?: 0L
                    val used = if (total > 0) (1f - free.toFloat() / total).coerceIn(0f, 1f) else 0f
                    Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(70.dp)) {
                            val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                            drawCircle(c.border, style = stroke)
                            if (used > 0) drawArc(c.accent, -90f, used * 360, false, style = stroke)
                        }
                        if (total > 0) Text("${(used * 100).toInt()}%", fontWeight = FontWeight.Bold, color = c.text)
                        else Icon(Icons.Outlined.Storage, null, tint = c.accent)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Internal storage", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        if (total > 0) Text("${formatBytes(free)} free of ${formatBytes(total)}", color = c.muted, fontSize = 13.sp)
                        Text(if (state.hasAllFilesPermission) "Browse files" else "Allow storage access",
                            color = c.accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = c.accent)
                }
            }
        }
        item { Heading("Quick access") }
        items(folders.chunked(3)) { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEachIndexed { i, (label, folder, icon) ->
                    Surface(
                        modifier = Modifier.weight(1f), color = c.surface, shape = MaterialTheme.shapes.large,
                        onClick = {
                            if (!state.hasAllFilesPermission) grant()
                            else internal?.rootPath?.let { model.openFolder("$it/$folder"); browse() }
                        }
                    ) {
                        Column(
                            Modifier.padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(icon, null, tint = if (i == 1) c.secondary else c.accent, modifier = Modifier.size(26.dp))
                            Text(label, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { Heading("Favorites") }
        if (state.favorites.isEmpty()) item {
            HomeRow("Pin a folder", "Open a folder and tap the star", Icons.Outlined.StarBorder, browse)
        }
        items(state.favorites.sorted()) { path ->
            HomeRow(path.substringAfterLast('/'), path, Icons.Outlined.Folder, { model.openFolder(path); browse() }) {
                IconButton(onClick = { model.toggleFavorite(path) }) { Icon(Icons.Outlined.Star, "Unpin", tint = c.accent) }
            }
        }
        if (state.recentFiles.isNotEmpty()) {
            item { Heading("Recently opened") }
            items(state.recentFiles) { file ->
                HomeRow(file.name, file.path.substringBeforeLast('/'), Icons.Outlined.History, { model.openRecent(file); browse() })
            }
        }
        item { Heading("Locations") }
        items(state.volumes.filterNot { it.id == "internal" }) { volume ->
            HomeRow(volume.label, volume.rootPath ?: "Linked folder", Icons.Outlined.Storage,
                { model.switchVolume(state.activePaneIndex, volume); browse() })
        }
        item {
            Row {
                listOf("data", "obb").forEach { folder ->
                    TextButton(onClick = { saf(folder) }, modifier = Modifier.weight(1f)) { Text("Link Android/$folder") }
                }
            }
        }
        item { Heading("Transfers") }
        item { HomeRow("Downloads", "Add a link or view progress", Icons.Outlined.Download, transfers) }
        item { HomeRow("Send with Ferry", "Choose files to share nearby", Icons.Outlined.NearMe, pick) }
    }
}

@Composable
private fun Heading(label: String) {
    Text(label, color = CrateThemeTokens.colors.text, fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun HomeRow(
    label: String, detail: String, icon: ImageVector, open: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val c = CrateThemeTokens.colors
    Surface(onClick = open, color = c.surface, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.background(c.accentSoft, CircleShape).padding(10.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = c.text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}
