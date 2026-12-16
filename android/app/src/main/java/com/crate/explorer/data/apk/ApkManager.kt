package com.crate.explorer.data.apk

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.crate.explorer.bridge.CrateRustBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class PackageInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let {
                    runCatching { context.startActivity(it) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "Package installed", Toast.LENGTH_SHORT).show()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?: "Package installation failed ($status)"
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}

data class ApkPackageInfo(
    val fileName: String,
    val filePath: String,
    val isSplitBundle: Boolean,
    val appLabel: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val splitEntries: List<String>,
    val icon: Bitmap?,
    val sizeBytes: Long,
)

class ApkManager(private val context: Context) {

    suspend fun inspect(path: String): ApkPackageInfo = withContext(Dispatchers.IO) {
        val file = File(path)
        val lower = file.name.lowercase(Locale.ROOT)
        if (lower.endsWith(".apk")) {
            val pm = context.packageManager
            val flags = PackageManager.GET_PERMISSIONS
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(path, flags)
            }
            val appInfo = pkgInfo?.applicationInfo?.apply {
                sourceDir = path
                publicSourceDir = path
            }
            val iconBitmap = appInfo?.let { info ->
                runCatching {
                    val d = info.loadIcon(pm)
                    if (d is BitmapDrawable) {
                        d.bitmap
                    } else {
                        val bmp = Bitmap.createBitmap(
                            d.intrinsicWidth.coerceAtLeast(64),
                            d.intrinsicHeight.coerceAtLeast(64),
                            Bitmap.Config.ARGB_8888
                        )
                        val canvas = Canvas(bmp)
                        d.setBounds(0, 0, canvas.width, canvas.height)
                        d.draw(canvas)
                        bmp
                    }
                }.getOrNull()
            }
            val versionCode = if (pkgInfo == null) {
                0L
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            ApkPackageInfo(
                fileName = file.name,
                filePath = file.absolutePath,
                isSplitBundle = false,
                appLabel = appInfo?.loadLabel(pm)?.toString() ?: file.nameWithoutExtension,
                packageName = pkgInfo?.packageName ?: "Unknown package",
                versionName = pkgInfo?.versionName ?: "—",
                versionCode = versionCode,
                minSdk = appInfo?.minSdkVersion ?: 0,
                targetSdk = appInfo?.targetSdkVersion ?: 0,
                permissions = pkgInfo?.requestedPermissions?.toList() ?: emptyList(),
                splitEntries = listOf(file.name),
                icon = iconBitmap,
                sizeBytes = file.length(),
            )
        } else {
            val entries = runCatching { CrateRustBridge.listArchive(path) }.getOrDefault(emptyList())
            val apks = entries.filter { !it.isDir && it.path.lowercase(Locale.ROOT).endsWith(".apk") }
                .map { it.path }
            ApkPackageInfo(
                fileName = file.name,
                filePath = file.absolutePath,
                isSplitBundle = true,
                appLabel = file.nameWithoutExtension,
                packageName = "Split bundle (${apks.size} APKs)",
                versionName = "Bundle",
                versionCode = 0L,
                minSdk = 0,
                targetSdk = 0,
                permissions = emptyList(),
                splitEntries = apks,
                icon = null,
                sizeBytes = file.length(),
            )
        }
    }

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    suspend fun install(path: String): String = withContext(Dispatchers.IO) {
        if (!canInstallPackages()) {
            withContext(Dispatchers.Main) { openInstallPermissionSettings() }
            return@withContext "Allow 'Install unknown apps' for Crate in Settings, then tap Install again."
        }
        val file = File(path)
        val lower = file.name.lowercase(Locale.ROOT)
        if (lower.endsWith(".apk")) {
            val uri = resolveShareableUri(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) { context.startActivity(intent) }
            "Opened system package installer for ${file.name}"
        } else {
            val stageDir = File(context.cacheDir, "apk_stage_${System.currentTimeMillis()}").apply { mkdirs() }
            try {
                CrateRustBridge.extractArchive(path, stageDir.absolutePath)
                val apkFiles = stageDir.walkTopDown()
                    .filter { it.isFile && it.name.lowercase(Locale.ROOT).endsWith(".apk") }
                    .toList()
                if (apkFiles.isEmpty()) error("No APK files found inside ${file.name}")

                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                val sessionId = installer.createSession(params)
                val session = installer.openSession(sessionId)
                session.use { s ->
                    apkFiles.forEachIndexed { idx, apk ->
                        s.openWrite("split_$idx.apk", 0, apk.length()).use { out ->
                            apk.inputStream().use { input -> input.copyTo(out, 256 * 1024) }
                            s.fsync(out)
                        }
                    }
                    val callbackIntent = Intent(context, PackageInstallReceiver::class.java)
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val pi = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                    s.commit(pi.intentSender)
                }
                "Confirm installation in system prompt (${apkFiles.size} split APKs)"
            } finally {
                stageDir.deleteRecursively()
            }
        }
    }

    suspend fun openWithSystem(path: String, mimeType: String): String = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) error("File not found: ${file.name}")
        val uri = resolveShareableUri(file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(viewIntent, "Open ${file.name}")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
        "Opening ${file.name}"
    }

    private fun resolveShareableUri(file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrElse {
            val cacheStage = File(context.cacheDir, "open_cache").apply {
                if (exists()) listFiles()?.forEach { old -> old.delete() } else mkdirs()
            }
            val staged = File(cacheStage, file.name)
            file.inputStream().use { input -> staged.outputStream().use { out -> input.copyTo(out, 256 * 1024) } }
            FileProvider.getUriForFile(context, authority, staged)
        }
    }
}
