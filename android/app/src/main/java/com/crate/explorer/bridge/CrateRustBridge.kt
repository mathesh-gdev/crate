package com.crate.explorer.bridge

import uniffi.rf_android_bridge.ArchiveFormat
import uniffi.rf_android_bridge.ArchiveItem
import uniffi.rf_android_bridge.DirScanStats
import uniffi.rf_android_bridge.DownloadCallback
import uniffi.rf_android_bridge.DownloadHandle
import uniffi.rf_android_bridge.DownloadStatusInfo
import uniffi.rf_android_bridge.ExtractResult
import uniffi.rf_android_bridge.HashResult
import uniffi.rf_android_bridge.NearbyBridge
import uniffi.rf_android_bridge.NearbyEventCallback
import uniffi.rf_android_bridge.ProgressListener
import uniffi.rf_android_bridge.archiveAdd
import uniffi.rf_android_bridge.archiveCreate
import uniffi.rf_android_bridge.archiveDelete
import uniffi.rf_android_bridge.archiveExtract
import uniffi.rf_android_bridge.archiveIsEditable
import uniffi.rf_android_bridge.archiveIsSupported
import uniffi.rf_android_bridge.archiveList
import uniffi.rf_android_bridge.archiveNeedsPassword
import uniffi.rf_android_bridge.hashFile
import uniffi.rf_android_bridge.newDownloadHandle
import uniffi.rf_android_bridge.runDownload
import uniffi.rf_android_bridge.scanDirStats
import uniffi.rf_android_bridge.startNearby

/**
 * Kotlin facade over the compiled Rust UniFFI library (`librf_android_bridge.so`).
 */
object CrateRustBridge {
    fun isArchiveSupported(path: String): Boolean = archiveIsSupported(path)

    fun isArchiveEditable(path: String): Boolean = archiveIsEditable(path)

    fun needsPassword(path: String): Boolean = archiveNeedsPassword(path)

    fun listArchive(path: String, password: String? = null): List<ArchiveItem> =
        archiveList(path, password)

    fun extractArchive(
        archivePath: String,
        destDir: String,
        onlyEntries: List<String> = emptyList(),
        password: String? = null,
        onProgress: (done: Long, total: Long, current: String) -> Unit = { _, _, _ -> }
    ): ExtractResult = archiveExtract(
        archivePath = archivePath,
        destDir = destDir,
        onlyEntries = onlyEntries,
        password = password,
        cb = object : ProgressListener {
            override fun onProgress(done: ULong, total: ULong, current: String) {
                onProgress(done.toLong(), total.toLong(), current)
            }
        }
    )

    fun createArchive(
        sources: List<String>,
        destArchive: String,
        format: ArchiveFormat = ArchiveFormat.ZIP,
        level: Int = 5,
        password: String? = null,
        onProgress: (done: Long, total: Long, current: String) -> Unit = { _, _, _ -> }
    ): String = archiveCreate(
        sourcePaths = sources,
        destArchive = destArchive,
        format = format,
        level = level.toUInt(),
        password = password,
        cb = object : ProgressListener {
            override fun onProgress(done: ULong, total: ULong, current: String) {
                onProgress(done.toLong(), total.toLong(), current)
            }
        }
    )

    fun addToArchive(
        archivePath: String,
        sources: List<String>,
        innerDir: String = "",
        password: String? = null
    ) {
        archiveAdd(archivePath, sources, innerDir, password, object : ProgressListener {
            override fun onProgress(done: ULong, total: ULong, current: String) {}
        })
    }

    fun deleteFromArchive(
        archivePath: String,
        innerPaths: List<String>,
        password: String? = null
    ) {
        archiveDelete(archivePath, innerPaths, password, object : ProgressListener {
            override fun onProgress(done: ULong, total: ULong, current: String) {}
        })
    }

    fun scanDir(path: String): DirScanStats = scanDirStats(path)

    fun computeHashes(path: String): HashResult = hashFile(path)

    fun startLanNode(
        deviceName: String,
        stateDir: String,
        inboxDir: String,
        autoAcceptTrusted: Boolean,
        listener: NearbyEventCallback
    ): NearbyBridge = startNearby(deviceName, stateDir, inboxDir, autoAcceptTrusted, listener)

    fun createDownloadController(): DownloadHandle = newDownloadHandle()

    fun downloadSegmented(
        url: String,
        destDir: String,
        fileName: String? = null,
        expectedSha256: String? = null,
        handle: DownloadHandle,
        onProgress: (DownloadStatusInfo) -> Unit
    ): String = runDownload(
        url = url,
        destDir = destDir,
        fileName = fileName,
        expectedSha256 = expectedSha256,
        expectedBlake3 = null,
        handle = handle,
        cb = object : DownloadCallback {
            override fun onProgress(status: DownloadStatusInfo) {
                onProgress(status)
            }
        }
    )
}
