package com.crate.explorer.data.network

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.EnumSet
import java.util.Locale

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val modifiedMs: Long,
)

data class SmbProfile(
    val host: String,
    val share: String,
    val username: String,
    val password: String,
    val domain: String = "",
)

data class SftpProfile(
    val host: String,
    val port: Int = 22,
    val username: String,
    val password: String,
    val remotePath: String = "/",
)

class SmbClient {

    suspend fun list(profile: SmbProfile, dirPath: String): List<RemoteEntry> =
        withContext(Dispatchers.IO) {
            SMBClient().use { client ->
                client.connect(profile.host.trim()).use { conn ->
                    val auth = if (profile.username.isBlank()) {
                        AuthenticationContext.anonymous()
                    } else {
                        AuthenticationContext(
                            profile.username.trim(),
                            profile.password.toCharArray(),
                            profile.domain.ifBlank { null }
                        )
                    }
                    conn.authenticate(auth).use { session ->
                        val share = session.connectShare(profile.share.trim()) as DiskShare
                        val clean = dirPath.trim().trim('/')
                        val entries = share.list(clean)
                        entries.asSequence()
                            .filter { it.fileName != "." && it.fileName != ".." }
                            .map { info ->
                                val isDir = EnumWithValue.EnumUtils.isSet(
                                    info.fileAttributes,
                                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                                )
                                val full = if (clean.isEmpty()) info.fileName else "$clean/${info.fileName}"
                                RemoteEntry(
                                    name = info.fileName,
                                    path = full,
                                    isDir = isDir,
                                    sizeBytes = if (isDir) 0L else info.endOfFile,
                                    modifiedMs = info.lastWriteTime.toEpochMillis(),
                                )
                            }
                            .sortedWith(compareBy<RemoteEntry>({ !it.isDir }, { it.name.lowercase(Locale.ROOT) }))
                            .toList()
                    }
                }
            }
        }

    suspend fun download(profile: SmbProfile, remotePath: String, destFile: File) =
        withContext(Dispatchers.IO) {
            SMBClient().use { client ->
                client.connect(profile.host.trim()).use { conn ->
                    val auth = if (profile.username.isBlank()) {
                        AuthenticationContext.anonymous()
                    } else {
                        AuthenticationContext(
                            profile.username.trim(),
                            profile.password.toCharArray(),
                            profile.domain.ifBlank { null }
                        )
                    }
                    conn.authenticate(auth).use { session ->
                        val share = session.connectShare(profile.share.trim()) as DiskShare
                        val smbFile = share.openFile(
                            remotePath.replace('/', '\\').trimStart('\\'),
                            EnumSet.of(AccessMask.GENERIC_READ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null
                        )
                        smbFile.use { rf ->
                            destFile.parentFile?.mkdirs()
                            rf.inputStream.use { input ->
                                destFile.outputStream().use { output ->
                                    input.copyTo(output, bufferSize = 256 * 1024)
                                }
                            }
                        }
                    }
                }
            }
        }

    suspend fun upload(profile: SmbProfile, localFile: File, remoteDir: String) =
        withContext(Dispatchers.IO) {
            SMBClient().use { client ->
                client.connect(profile.host.trim()).use { conn ->
                    val auth = if (profile.username.isBlank()) {
                        AuthenticationContext.anonymous()
                    } else {
                        AuthenticationContext(
                            profile.username.trim(),
                            profile.password.toCharArray(),
                            profile.domain.ifBlank { null }
                        )
                    }
                    conn.authenticate(auth).use { session ->
                        val share = session.connectShare(profile.share.trim()) as DiskShare
                        val cleanDir = remoteDir.trim().trim('/')
                        val remotePath = if (cleanDir.isEmpty()) localFile.name else "$cleanDir\\${localFile.name}"
                        val smbFile = share.openFile(
                            remotePath.replace('/', '\\'),
                            EnumSet.of(AccessMask.GENERIC_WRITE),
                            EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OVERWRITE_IF,
                            null
                        )
                        smbFile.use { rf ->
                            localFile.inputStream().use { input ->
                                rf.outputStream.use { output ->
                                    input.copyTo(output, bufferSize = 256 * 1024)
                                }
                            }
                        }
                    }
                }
            }
        }
}

class SftpClient {

    suspend fun list(profile: SftpProfile, dirPath: String): List<RemoteEntry> =
        withContext(Dispatchers.IO) {
            withSftp(profile) { sftp ->
                val target = dirPath.ifBlank { "/" }
                val raw = sftp.ls(target)
                raw.asSequence()
                    .filterIsInstance<ChannelSftp.LsEntry>()
                    .filter { it.filename != "." && it.filename != ".." }
                    .map { entry ->
                        val base = target.trimEnd('/')
                        val full = if (base.isEmpty()) "/${entry.filename}" else "$base/${entry.filename}"
                        RemoteEntry(
                            name = entry.filename,
                            path = full,
                            isDir = entry.attrs.isDir,
                            sizeBytes = if (entry.attrs.isDir) 0L else entry.attrs.size,
                            modifiedMs = entry.attrs.mTime.toLong() * 1000L,
                        )
                    }
                    .sortedWith(compareBy<RemoteEntry>({ !it.isDir }, { it.name.lowercase(Locale.ROOT) }))
                    .toList()
            }
        }

    suspend fun download(profile: SftpProfile, remotePath: String, destFile: File) =
        withContext(Dispatchers.IO) {
            withSftp(profile) { sftp ->
                destFile.parentFile?.mkdirs()
                sftp.get(remotePath, destFile.absolutePath)
            }
        }

    suspend fun upload(profile: SftpProfile, localFile: File, remoteDir: String) =
        withContext(Dispatchers.IO) {
            withSftp(profile) { sftp ->
                val base = remoteDir.trimEnd('/')
                val remotePath = if (base.isEmpty()) "/${localFile.name}" else "$base/${localFile.name}"
                sftp.put(localFile.absolutePath, remotePath)
            }
        }

    private fun <T> withSftp(profile: SftpProfile, block: (ChannelSftp) -> T): T {
        val jsch = JSch()
        val session = jsch.getSession(profile.username.trim(), profile.host.trim(), profile.port)
        session.setPassword(profile.password)
        session.setConfig("StrictHostKeyChecking", "no")
        session.timeout = 15_000
        session.connect(15_000)
        val channel = session.openChannel("sftp") as ChannelSftp
        try {
            channel.connect(15_000)
            return block(channel)
        } finally {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }
}
