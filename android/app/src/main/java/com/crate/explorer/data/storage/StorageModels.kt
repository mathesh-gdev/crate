package com.crate.explorer.data.storage

import android.net.Uri
import java.util.Locale

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val rootPath: String?,
    val rootTreeUri: Uri?,
    val isRemovable: Boolean,
    val isSafProtected: Boolean,
    val freeBytes: Long,
    val totalBytes: Long,
)

sealed interface PaneLocation {
    data class LocalDir(val path: String) : PaneLocation
    data class SafTreeDir(
        val treeUri: Uri,
        val currentUri: Uri,
        val displayPath: String,
        val ancestors: List<Pair<Uri, String>> = emptyList(),
    ) : PaneLocation
    data class ArchiveVirtualDir(
        val hostArchivePath: String,
        val innerDir: String,
        val password: String? = null,
        val returnLocalPath: String,
    ) : PaneLocation
}

data class FileEntry(
    val id: String,
    val name: String,
    val path: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val isArchive: Boolean,
    val isApkPackage: Boolean,
    val mimeType: String,
    val safUri: Uri? = null,
    val isEncryptedArchiveEntry: Boolean = false,
)

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble() / 1024.0
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return String.format(Locale.US, if (value >= 10.0) "%.1f %s" else "%.2f %s", value, units[idx])
}

fun isSupportedArchiveName(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".zip") ||
        lower.endsWith(".7z") ||
        lower.endsWith(".rar") ||
        lower.endsWith(".tar") ||
        lower.endsWith(".tgz") ||
        lower.endsWith(".tar.gz") ||
        lower.endsWith(".txz") ||
        lower.endsWith(".tar.xz") ||
        lower.endsWith(".tzst") ||
        lower.endsWith(".tar.zst") ||
        lower.endsWith(".iso")
}

fun isApkPackageName(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".apk") || lower.endsWith(".apks") || lower.endsWith(".xapk")
}
