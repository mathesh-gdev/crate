package com.crate.explorer.data.network

import com.crate.explorer.data.storage.formatBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WifiFileServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var httpSocket: ServerSocket? = null
    private var ftpSocket: ServerSocket? = null
    private var httpJob: Job? = null
    private var ftpJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start(rootDir: File, httpPort: Int = 8080, ftpPort: Int = 2121) {
        stop()
        val canonicalRoot = rootDir.canonicalFile
        httpSocket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(httpPort))
        }
        ftpSocket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(ftpPort))
        }
        isRunning = true

        httpJob = scope.launch {
            val server = httpSocket ?: return@launch
            while (isActive && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                launch { runCatching { handleHttpClient(client, canonicalRoot) } }
            }
        }

        ftpJob = scope.launch {
            val server = ftpSocket ?: return@launch
            while (isActive && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                launch { runCatching { handleFtpClient(client, canonicalRoot) } }
            }
        }
    }

    fun stop() {
        isRunning = false
        runCatching { httpSocket?.close() }
        runCatching { ftpSocket?.close() }
        httpSocket = null
        ftpSocket = null
        httpJob?.cancel()
        ftpJob?.cancel()
        httpJob = null
        ftpJob = null
    }

    fun localIpAddress(): String {
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull()
            ?: return "127.0.0.1"
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    return addr.hostAddress ?: continue
                }
            }
        }
        return "127.0.0.1"
    }

    private fun handleHttpClient(socket: Socket, root: File) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }
            val parts = requestLine.split(' ')
            if (parts.size < 2 || parts[0] != "GET") {
                writeHttpError(s, 405, "Method Not Allowed")
                return
            }
            val rawTarget = parts[1]
            val relPath = URLDecoder.decode(rawTarget.substringBefore('?').trimStart('/'), "UTF-8")
            val target = resolveConfined(root, relPath)
            if (target == null || !target.exists()) {
                writeHttpError(s, 404, "Not Found")
                return
            }

            val out = s.getOutputStream()
            if (target.isDirectory) {
                val html = buildDirectoryHtml(root, target)
                val body = html.toByteArray(StandardCharsets.UTF_8)
                val header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/html; charset=utf-8\r\n" +
                    "Content-Length: ${body.size}\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(header.toByteArray(StandardCharsets.UTF_8))
                out.write(body)
                out.flush()
            } else {
                val safeName = target.name.replace("\"", "_")
                val header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: application/octet-stream\r\n" +
                    "Content-Length: ${target.length()}\r\n" +
                    "Content-Disposition: attachment; filename=\"$safeName\"\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(header.toByteArray(StandardCharsets.UTF_8))
                target.inputStream().use { it.copyTo(out, bufferSize = 256 * 1024) }
                out.flush()
            }
        }
    }

    private fun writeHttpError(s: Socket, code: Int, reason: String) {
        val msg = "$code $reason".toByteArray(StandardCharsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain\r\nContent-Length: ${msg.size}\r\nConnection: close\r\n\r\n"
        runCatching {
            s.getOutputStream().write(header.toByteArray(StandardCharsets.UTF_8))
            s.getOutputStream().write(msg)
            s.getOutputStream().flush()
        }
    }

    private fun buildDirectoryHtml(root: File, dir: File): String {
        val rel = dir.canonicalFile.relativeTo(root).path.replace('\\', '/')
        val display = if (rel.isEmpty()) "/" else "/$rel"
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val rows = StringBuilder()
        if (dir.canonicalFile != root) {
            val parentRel = dir.canonicalFile.parentFile?.relativeTo(root)?.path?.replace('\\', '/').orEmpty()
            val href = "/" + parentRel.split('/').filter { it.isNotEmpty() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            rows.append("<tr><td><a href=\"$href\">.. (Parent Directory)</a></td><td>DIR</td><td></td></tr>")
        }
        val items = (dir.listFiles() ?: emptyArray())
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
        for (item in items) {
            val itemRel = item.canonicalFile.relativeTo(root).path.replace('\\', '/')
            val href = "/" + itemRel.split('/').filter { it.isNotEmpty() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val label = escapeHtml(item.name) + if (item.isDirectory) "/" else ""
            val size = if (item.isDirectory) "DIR" else escapeHtml(formatBytes(item.length()))
            val dateStr = dateFmt.format(Date(item.lastModified()))
            rows.append("<tr><td><a href=\"$href\">$label</a></td><td>$size</td><td>$dateStr</td></tr>")
        }
        return """
            <!doctype html>
            <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Crate Wi-Fi Server — ${escapeHtml(display)}</title>
            <style>
            body{font-family:system-ui,sans-serif;background:#18181B;color:#F4F4F5;margin:24px;}
            h1{color:#EA580C;font-size:20px;} a{color:#FB923C;text-decoration:none;} a:hover{text-decoration:underline;}
            table{width:100%;border-collapse:collapse;margin-top:16px;} td,th{padding:10px 8px;border-bottom:1px solid #3F3F46;text-align:left;}
            </style></head>
            <body><h1>Crate Explorer — ${escapeHtml(display)}</h1>
            <table><tr><th>Name</th><th>Size</th><th>Modified</th></tr>$rows</table>
            </body></html>
        """.trimIndent()
    }

    private fun handleFtpClient(control: Socket, root: File) {
        control.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8))
            var cwd = root
            var passiveServer: ServerSocket? = null
            var activeAddr: InetSocketAddress? = null
            val listFmt = SimpleDateFormat("MMM dd HH:mm", Locale.US)

            fun reply(code: Int, text: String) {
                writer.write("$code $text\r\n")
                writer.flush()
            }

            fun openDataSocket(): Socket? {
                val ps = passiveServer
                if (ps != null) {
                    val data = runCatching { ps.accept() }.getOrNull()
                    runCatching { ps.close() }
                    passiveServer = null
                    return data
                }
                val active = activeAddr ?: return null
                activeAddr = null
                return runCatching { Socket(active.address, active.port) }.getOrNull()
            }

            reply(220, "Crate Wi-Fi FTP Server Ready")
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    val cmd = line.substringBefore(' ').uppercase(Locale.ROOT)
                    val arg = line.substringAfter(' ', "").trim()
                    when (cmd) {
                        "USER" -> reply(331, "Anonymous login ok")
                        "PASS" -> reply(230, "Logged in")
                        "SYST" -> reply(215, "UNIX Type: L8")
                        "FEAT" -> {
                            writer.write("211-Features:\r\n UTF8\r\n PASV\r\n SIZE\r\n211 End\r\n")
                            writer.flush()
                        }
                        "OPTS" -> reply(200, "OK")
                        "TYPE" -> reply(200, "Type set")
                        "PWD", "XPWD" -> {
                            val rel = "/" + cwd.canonicalFile.relativeTo(root).path.replace('\\', '/')
                            reply(257, "\"${rel.replace("//", "/")}\"")
                        }
                        "CWD" -> {
                            val next = resolveFtpPath(root, cwd, arg)
                            if (next != null && next.isDirectory) {
                                cwd = next
                                reply(250, "Directory changed")
                            } else {
                                reply(550, "Directory not found")
                            }
                        }
                        "CDUP" -> {
                            val parent = cwd.canonicalFile.parentFile
                            if (parent != null && isInsideRoot(root, parent)) {
                                cwd = parent
                            }
                            reply(250, "OK")
                        }
                        "PASV" -> {
                            runCatching { passiveServer?.close() }
                            val ps = ServerSocket(0)
                            passiveServer = ps
                            val port = ps.localPort
                            val localIp = (sock.localAddress as? Inet4Address)?.hostAddress
                                ?.takeUnless { it == "0.0.0.0" }
                                ?: localIpAddress()
                            val ip = localIp.replace('.', ',')
                            val p1 = port / 256
                            val p2 = port % 256
                            reply(227, "Entering Passive Mode ($ip,$p1,$p2)")
                        }
                        "PORT" -> {
                            val nums = arg.split(',').mapNotNull { it.toIntOrNull() }
                            if (nums.size == 6) {
                                val host = "${nums[0]}.${nums[1]}.${nums[2]}.${nums[3]}"
                                val port = nums[4] * 256 + nums[5]
                                activeAddr = InetSocketAddress(host, port)
                                reply(200, "PORT command successful")
                            } else {
                                reply(501, "Syntax error")
                            }
                        }
                        "SIZE" -> {
                            val f = resolveFtpPath(root, cwd, arg)
                            if (f != null && f.isFile) reply(213, "${f.length()}") else reply(550, "Not found")
                        }
                        "LIST", "NLST" -> {
                            val listTarget = if (arg.isEmpty() || arg.startsWith("-")) {
                                cwd
                            } else {
                                resolveFtpPath(root, cwd, arg)
                            }
                            if (listTarget == null || !listTarget.exists()) {
                                reply(550, "Directory not found")
                            } else {
                                reply(150, "Opening data connection")
                                val data = openDataSocket()
                                if (data == null) {
                                    reply(425, "Can't open data connection")
                                } else {
                                    data.use { ds ->
                                        val out = BufferedWriter(OutputStreamWriter(ds.getOutputStream(), StandardCharsets.UTF_8))
                                        val files = (listTarget.listFiles() ?: emptyArray())
                                            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
                                        for (f in files) {
                                            if (cmd == "NLST") {
                                                out.write("${f.name}\r\n")
                                            } else {
                                                val perm = if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                                                val size = if (f.isDirectory) 0L else f.length()
                                                val date = listFmt.format(Date(f.lastModified()))
                                                out.write("$perm 1 crate crate $size $date ${f.name}\r\n")
                                            }
                                        }
                                        out.flush()
                                    }
                                    reply(226, "Transfer complete")
                                }
                            }
                        }
                        "RETR" -> {
                            val f = resolveFtpPath(root, cwd, arg)
                            if (f == null || !f.isFile) {
                                reply(550, "File not found")
                            } else {
                                reply(150, "Opening data connection")
                                val data = openDataSocket()
                                if (data == null) {
                                    reply(425, "Can't open data connection")
                                } else {
                                    data.use { ds -> f.inputStream().use { it.copyTo(ds.getOutputStream(), 128 * 1024) } }
                                    reply(226, "Transfer complete")
                                }
                            }
                        }
                        "STOR" -> {
                            val f = resolveFtpPath(root, cwd, arg)
                            if (f == null || f.parentFile?.exists() != true) {
                                reply(550, "Invalid path")
                            } else {
                                reply(150, "Opening data connection")
                                val data = openDataSocket()
                                if (data == null) {
                                    reply(425, "Can't open data connection")
                                } else {
                                    data.use { ds -> f.outputStream().use { ds.getInputStream().copyTo(it, 128 * 1024) } }
                                    reply(226, "Transfer complete")
                                }
                            }
                        }
                        "MKD" -> {
                            val d = resolveFtpPath(root, cwd, arg)
                            if (d != null && d.mkdirs()) reply(257, "\"$arg\" created") else reply(550, "Failed")
                        }
                        "DELE", "RMD" -> {
                            val target = resolveFtpPath(root, cwd, arg)
                            if (target != null && target != root && target.deleteRecursively()) {
                                reply(250, "Deleted")
                            } else {
                                reply(550, "Delete failed")
                            }
                        }
                        "QUIT" -> {
                            reply(221, "Goodbye")
                            break
                        }
                        else -> reply(502, "Command not implemented")
                    }
                }
            } finally {
                runCatching { passiveServer?.close() }
            }
        }
    }

    private fun resolveFtpPath(root: File, cwd: File, arg: String): File? {
        val candidate = if (arg.startsWith('/')) {
            File(root, arg.trimStart('/'))
        } else {
            File(cwd, arg)
        }
        val canon = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        return if (isInsideRoot(root, canon)) canon else null
    }

    private fun resolveConfined(root: File, relPath: String): File? {
        val candidate = if (relPath.isEmpty()) root else File(root, relPath)
        val canon = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        return if (isInsideRoot(root, canon)) canon else null
    }

    private fun isInsideRoot(root: File, canon: File): Boolean {
        if (canon == root) return true
        val prefix = if (root.path == "/") "/" else "${root.path}${File.separator}"
        return canon.path.startsWith(prefix)
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
