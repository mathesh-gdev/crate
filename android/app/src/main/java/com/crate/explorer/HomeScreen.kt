package com.crate.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
internal fun PlacesDrawer(
    state: ExplorerUiState,
    model: ExplorerViewModel,
    navigate: (Int) -> Unit,
    appearance: () -> Unit,
    saf: (String) -> Unit,
    pick: () -> Unit,
) {
    val c = CrateThemeTokens.colors
    val root = state.volumes.firstOrNull { it.id == "internal" }?.rootPath
    ModalDrawerSheet(
        drawerShape = RectangleShape,
        drawerContainerColor = c.surface,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.width(310.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().background(c.toolbar).statusBarsPadding().padding(horizontal = 16.dp).height(72.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Crate", fontWeight = FontWeight.Medium, fontSize = 22.sp, color = Color.White, modifier = Modifier.weight(1f))
            IconButton(onClick = { navigate(0); appearance() }) {
                Icon(Icons.Outlined.Palette, "Appearance", tint = Color.White)
            }
        }
        LazyColumn(Modifier.navigationBarsPadding()) {
            item { Section("Storage") }
            items(state.volumes) { volume ->
                Place(if (volume.id == "internal") "Internal memory" else volume.label,
                    if (volume.isRemovable) Icons.Outlined.SdCard else Icons.Outlined.Storage,
                    if (!volume.isSafProtected && volume.totalBytes > 0) "${formatBytes(volume.freeBytes)} free of ${formatBytes(volume.totalBytes)}" else null
                ) {
                    model.switchVolume(state.activePaneIndex, volume)
                    navigate(0)
                }
            }
            item { Section("Bookmarks") }
            items(state.favorites.sorted()) { path ->
                Place(path.substringAfterLast('/'), Icons.Outlined.Star, path) {
                    model.openFolder(path); navigate(0)
                }
            }
            if (root != null) {
                items(listOf(
                    Triple("Downloads", "Download", Icons.Outlined.Download),
                    Triple("Documents", "Documents", Icons.Outlined.Description),
                    Triple("Camera", "DCIM", Icons.Outlined.CameraAlt),
                    Triple("Pictures", "Pictures", Icons.Outlined.Image),
                    Triple("Music", "Music", Icons.Outlined.MusicNote),
                    Triple("Videos", "Movies", Icons.Outlined.Movie)
                )) { (label, folder, icon) ->
                    Place(label, icon) { model.openFolder("$root/$folder"); navigate(0) }
                }
            }
            item { Section("Tools") }
            item { Place("Files", Icons.Outlined.Folder) { navigate(0) } }
            item { Place("Network", Icons.Outlined.Lan) { navigate(1) } }
            item { Place("Transfers", Icons.Outlined.SwapVert) { navigate(2) } }
            item { Place("Send with Ferry", Icons.Outlined.NearMe) { navigate(2); pick() } }
            items(listOf("data", "obb")) { folder ->
                Place("Link Android/$folder", Icons.Outlined.CreateNewFolder) { navigate(0); saf(folder) }
            }
            if (state.recentFiles.isNotEmpty()) {
                item { Section("Recents") }
                items(state.recentFiles) { file ->
                    Place(file.name, Icons.Outlined.History) { model.openRecent(file); navigate(0) }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    val c = CrateThemeTokens.colors
    HorizontalDivider(color = c.divider)
    Text(title, color = c.accent, fontWeight = FontWeight.Medium, fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
}

@Composable
private fun Place(label: String, icon: ImageVector, detail: String? = null, action: () -> Unit) {
    val c = CrateThemeTokens.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = action).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Icon(icon, null, tint = c.muted, modifier = Modifier.size(23.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
            if (detail != null) Text(detail, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
