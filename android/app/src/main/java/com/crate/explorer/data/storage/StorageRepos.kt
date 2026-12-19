package com.crate.explorer.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

class StorageRepo(private val context: Context) {

    fun defaultInternalPath(): String =
        Environment.getExternalStorageDirectory().absolutePath

    fun buildSafInitialUri(subFolder: String): Uri {
        val docId = when (subFolder.lowercase(Locale.ROOT)) {
            "obb" -> "primary:Android/obb"
            else -> "primary:Android/data"
        }
        return DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            docId
        )
    }

    fun persistTreeUri(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
    }

    fun listStorageVolumes(): List<StorageVolumeInfo> {
        val out = mutableListOf<StorageVolumeInfo>()
        val internalRoot = Environment.getExternalStorageDirectory()
        val internalStat = safeStatFs(internalRoot)
        out += StorageVolumeInfo(
            id = "internal",
            label = "Internal Storage",
            rootPath = internalRoot.absolutePath,
            rootTreeUri = null,
            isRemovable = false,
            isSafProtected = false,
            freeBytes = internalStat.first,
            totalBytes = internalStat.second,
        )

        val storageManager = context.getSystemService(StorageManager::class.java)
        if (storageManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            storageManager.storageVolumes.forEach { vol ->
                if (!vol.isPrimary && vol.state == Environment.MEDIA_MOUNTED) {
                    val dir = vol.directory ?: return@forEach
                    val stat = safeStatFs(dir)
                    out += StorageVolumeInfo(
                        id = "vol_${vol.uuid ?: dir.name}",
                        label = vol.getDescription(context) ?: "External Drive",
                        rootPath = dir.absolutePath,
                        rootTreeUri = null,
                        isRemovable = vol.isRemovable,
                        isSafProtected = false,
                        freeBytes = stat.first,
                        totalBytes = stat.second,
                    )
                }
            }
        } else {
            val seen = mutableSetOf(internalRoot.absolutePath)
            context.getExternalFilesDirs(null).filterNotNull().forEach { appDir ->
                val idx = appDir.absolutePath.indexOf("/Android/data/")
                if (idx > 0) {
                    val root = File(appDir.absolutePath.substring(0, idx))
                    if (root.exists() && seen.add(root.absolutePath)) {
                        val stat = safeStatFs(root)
                        out += StorageVolumeInfo(
                            id = "ext_${root.name}",
                            label = "SD / USB (${root.name})",
                            rootPath = root.absolutePath,
                            rootTreeUri = null,
                            isRemovable = true,
                            isSafProtected = false,
                            freeBytes = stat.first,
                            totalBytes = stat.second,
                        )
                    }
                }
            }
        }

        context.contentResolver.persistedUriPermissions.forEach { perm ->
            if (!perm.isReadPermission) return@forEach
            val docId = runCatching { DocumentsContract.getTreeDocumentId(perm.uri) }.getOrNull().orEmpty()
            val label = when {
                docId.endsWith("Android/data") -> "Android/data (SAF)"
                docId.endsWith("Android/obb") -> "Android/obb (SAF)"
                else -> "SAF: ${docId.substringAfter(':')}"
            }
            out += StorageVolumeInfo(
                id = "saf_${perm.uri}",
                label = label,
                rootPath = null,
                rootTreeUri = perm.uri,
                isRemovable = false,
                isSafProtected = true,
                freeBytes = internalStat.first,
                totalBytes = internalStat.second,
            )
        }

        return out
    }

    private val entryOrder = compareBy<FileEntry> { !it.isDir }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }

    fun listLocalDir(dirPath: String, showHidden: Boolean): List<FileEntry> {
        val dir = File(dirPath)
        val children = dir.listFiles() ?: emptyArray()
        return children.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { file ->
                val isDir = file.isDirectory
                FileEntry(
                    id = file.absolutePath,
                    name = file.name,
                    path = file.absolutePath,
                    isDir = isDir,
                    sizeBytes = if (isDir) 0L else file.length(),
                    modifiedMs = file.lastModified(),
                    isArchive = !isDir && isSupportedArchiveName(file.name),
                    isApkPackage = !isDir && isApkPackageName(file.name),
                    mimeType = if (isDir) "inode/directory" else guessMime(file.name),
                    safUri = null,
                )
            }
            .sortedWith(entryOrder)
            .toList()
    }

    // Read all metadata in one query. DocumentFile getters each issue their own provider call.
    fun listSafDir(currentUri: Uri, showHidden: Boolean): List<FileEntry> {
        val parentId = if (DocumentsContract.isDocumentUri(context, currentUri))
            DocumentsContract.getDocumentId(currentUri) else DocumentsContract.getTreeDocumentId(currentUri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(currentUri, parentId)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val files = ArrayList<FileEntry>()
        val cursor = context.contentResolver.query(children, columns, null, null, null)
            ?: error("Unable to read linked folder")
        cursor.use {
            while (it.moveToNext()) {
                val name = it.getString(1) ?: continue
                if (!showHidden && name.startsWith(".")) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(currentUri, it.getString(0))
                val type = it.getString(2) ?: guessMime(name)
                val dir = type == DocumentsContract.Document.MIME_TYPE_DIR
                val path = uri.toString()
                files.add(FileEntry(
                    id = path, name = name, path = path, isDir = dir,
                    sizeBytes = if (dir) 0L else it.getLong(3), modifiedMs = it.getLong(4),
                    isArchive = !dir && isSupportedArchiveName(name),
                    isApkPackage = !dir && isApkPackageName(name),
                    mimeType = type, safUri = uri,
                ))
            }
        }
        files.sortWith(entryOrder)
        return files
    }

    fun createFolder(location: PaneLocation, name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || clean == "." || clean == ".." || clean.contains('/')) return false
        return when (location) {
            is PaneLocation.LocalDir -> File(location.path, clean).mkdirs()
            is PaneLocation.SafTreeDir -> {
                val parent = DocumentFile.fromTreeUri(context, location.currentUri) ?: return false
                parent.createDirectory(clean) != null
            }
            is PaneLocation.ArchiveVirtualDir -> false
        }
    }

    fun renameEntry(entry: FileEntry, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty() || clean == "." || clean == ".." || clean.contains('/')) return false
        val safUri = entry.safUri
        return if (safUri != null) {
            DocumentFile.fromTreeUri(context, safUri)?.renameTo(clean) ?: false
        } else {
            val src = File(entry.path)
            val dst = File(src.parentFile ?: return false, clean)
            if (dst.exists()) return false
            src.renameTo(dst)
        }
    }

    fun deleteEntry(entry: FileEntry): Boolean {
        val safUri = entry.safUri
        return if (safUri != null) {
            DocumentFile.fromTreeUri(context, safUri)?.delete() ?: false
        } else {
            File(entry.path).deleteRecursively()
        }
    }

    fun copyOrMove(entry: FileEntry, dest: PaneLocation, move: Boolean) {
        when (dest) {
            is PaneLocation.LocalDir -> {
                val targetDir = File(dest.path)
                val target = File(targetDir, entry.name)
                if (entry.safUri != null) {
                    val safDoc = DocumentFile.fromTreeUri(context, entry.safUri)
                        ?: error("Cannot access source document")
                    copySafDocToLocal(safDoc, target)
                    if (move) safDoc.delete()
                } else {
                    val src = File(entry.path)
                    val canonSrc = src.canonicalFile
                    val canonDstDir = targetDir.canonicalFile
                    val canonTarget = target.canonicalFile
                    if (canonDstDir == canonSrc || canonDstDir.path.startsWith(canonSrc.path + File.separator)) {
                        error("Cannot copy or move a folder into itself")
                    }
                    if (canonTarget == canonSrc) {
                        if (move) return
                        val copyTarget = allocateCopyName(targetDir, src)
                        if (!src.copyRecursively(copyTarget, overwrite = false)) {
                            error("Copy failed for ${src.name}")
                        }
                        return
                    }
                    if (move && src.renameTo(target)) return
                    if (!src.copyRecursively(target, overwrite = true)) {
                        error("Transfer failed for ${src.name}")
                    }
                    if (move && !src.deleteRecursively()) {
                        error("Copied ${src.name} but could not remove source")
                    }
                }
            }
            is PaneLocation.SafTreeDir -> {
                val destParent = DocumentFile.fromTreeUri(context, dest.currentUri)
                    ?: error("Cannot access destination SAF folder")
                if (entry.safUri != null) {
                    if (entry.safUri == dest.currentUri) error("Cannot copy a folder into itself")
                    val srcDoc = DocumentFile.fromTreeUri(context, entry.safUri)
                        ?: error("Cannot access source document")
                    copySafDocToSafDir(srcDoc, destParent)
                    if (move) srcDoc.delete()
                } else {
                    val src = File(entry.path)
                    copyLocalFileToSafDir(src, destParent)
                    if (move && !src.deleteRecursively()) {
                        error("Copied ${src.name} to SAF but could not remove source")
                    }
                }
            }
            is PaneLocation.ArchiveVirtualDir -> {
                error("Use Add to Archive to copy into an archive")
            }
        }
    }

    fun stageUrisToCache(uris: List<Uri>): List<String> {
        val stageDir = File(context.cacheDir, "shared_outgoing").apply { mkdirs() }
        val out = mutableListOf<String>()
        uris.forEachIndexed { idx, uri ->
            val name = resolveUriDisplayName(uri) ?: "shared_item_${System.currentTimeMillis()}_$idx"
            val safeName = name.replace('/', '_')
            val dst = File(stageDir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dst.outputStream().use { output -> input.copyTo(output, bufferSize = 256 * 1024) }
                out += dst.absolutePath
            }
        }
        return out
    }

    private fun allocateCopyName(dir: File, src: File): File {
        val base = if (src.isDirectory) src.name else src.nameWithoutExtension
        val ext = if (src.isDirectory || src.extension.isEmpty()) "" else ".${src.extension}"
        var n = 1
        while (true) {
            val suffix = if (n == 1) " (copy)" else " (copy $n)"
            val candidate = File(dir, "$base$suffix$ext")
            if (!candidate.exists()) return candidate
            n++
        }
    }

    private fun resolveUriDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.path?.let { File(it).name }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun copySafDocToLocal(src: DocumentFile, dst: File) {
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles().forEach { child ->
                val name = child.name ?: return@forEach
                copySafDocToLocal(child, File(dst, name))
            }
        } else {
            context.contentResolver.openInputStream(src.uri)?.use { input ->
                dst.outputStream().use { output -> copyBuffered(input, output) }
            } ?: error("Cannot open ${src.name}")
        }
    }

    private fun copyLocalFileToSafDir(src: File, destParent: DocumentFile) {
        if (src.isDirectory) {
            val childDir = destParent.findFile(src.name) ?: destParent.createDirectory(src.name)
                ?: error("Cannot create SAF folder ${src.name}")
            src.listFiles()?.forEach { child -> copyLocalFileToSafDir(child, childDir) }
        } else {
            destParent.findFile(src.name)?.delete()
            val outDoc = destParent.createFile(guessMime(src.name), src.name)
                ?: error("Cannot create SAF file ${src.name}")
            src.inputStream().use { input ->
                context.contentResolver.openOutputStream(outDoc.uri)?.use { output ->
                    copyBuffered(input, output)
                } ?: error("Cannot write SAF file ${src.name}")
            }
        }
    }

    private fun copySafDocToSafDir(src: DocumentFile, destParent: DocumentFile) {
        val name = src.name ?: "item"
        if (src.isDirectory) {
            val childDir = destParent.findFile(name) ?: destParent.createDirectory(name)
                ?: error("Cannot create SAF folder $name")
            src.listFiles().forEach { child -> copySafDocToSafDir(child, childDir) }
        } else {
            destParent.findFile(name)?.delete()
            val outDoc = destParent.createFile(src.type ?: guessMime(name), name)
                ?: error("Cannot create SAF file $name")
            context.contentResolver.openInputStream(src.uri)?.use { input ->
                context.contentResolver.openOutputStream(outDoc.uri)?.use { output ->
                    copyBuffered(input, output)
                } ?: error("Cannot write $name")
            } ?: error("Cannot read $name")
        }
    }

    private fun copyBuffered(input: InputStream, output: OutputStream) {
        val buf = ByteArray(256 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
        }
        output.flush()
    }

    private fun safeStatFs(dir: File): Pair<Long, Long> = try {
        val stat = StatFs(dir.absolutePath)
        stat.availableBytes to stat.totalBytes
    } catch (_: Exception) {
        0L to 0L
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
