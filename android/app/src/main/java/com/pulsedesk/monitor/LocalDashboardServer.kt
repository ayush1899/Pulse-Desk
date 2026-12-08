package com.pulsedesk.monitor

import android.content.res.AssetManager
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Serves the PulseDesk UI and this phone's live metrics on localhost. */
class LocalDashboardServer(
    private val assets: AssetManager,
    private val metrics: PhoneMetrics,
) {
    private val running = AtomicBoolean(false)
    private val pool = Executors.newCachedThreadPool()
    private var server: ServerSocket? = null
    var port: Int = 0
        private set

    fun start(): String {
        val socket = ServerSocket()
        socket.reuseAddress = true
        var bound = -1
        for (candidate in 8765..8775) {
            try {
                socket.bind(InetSocketAddress("127.0.0.1", candidate))
                bound = candidate
                break
            } catch (_: Exception) {
            }
        }
        if (bound < 0) {
            throw IllegalStateException("Could not open a local port for the dashboard.")
        }
        server = socket
        port = bound
        running.set(true)
        pool.execute {
            while (running.get()) {
                try {
                    val client = socket.accept()
                    pool.execute { handle(client) }
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }
        return "http://127.0.0.1:$port/"
    }

    fun stop() {
        running.set(false)
        try {
            server?.close()
        } catch (_: Exception) {
        }
        pool.shutdownNow()
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 20000
        try {
            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            val headerBytes = readHeaders(input)
            if (headerBytes.isEmpty()) return
            val headerText = headerBytes.toString(Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val request = lines.firstOrNull()?.split(" ") ?: return
            if (request.size < 2) return
            val method = request[0]
            val target = request[1]
            val headers = HashMap<String, String>()
            lines.drop(1).forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).lowercase()] = line.substring(idx + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val body = ByteArray(length.coerceAtLeast(0))
            if (body.isNotEmpty()) {
                readExact(input, body)
            }
            if (isWebSocket(headers, target)) {
                serveWebSocket(socket, input, output, headers["sec-websocket-key"].orEmpty())
                return
            }
            if (method == "OPTIONS") {
                writeBytes(output, 204, "text/plain", ByteArray(0))
                return
            }
            route(method, target, body, output)
        } catch (_: Exception) {
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun route(method: String, target: String, body: ByteArray, output: OutputStream) {
        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "")
        when {
            path == "/api/health" -> json(output, """{"status":"ok","service":"pulsedesk-phone"}""")
            path == "/api/snapshot" -> json(output, metrics.snapshotJson())
            path == "/api/history" -> {
                val limit = queryParam(query, "limit")?.toIntOrNull() ?: 120
                json(output, metrics.historyJson(limit.coerceIn(1, 500)))
            }
            path == "/api/system" -> json(output, metrics.systemJson())
            path == "/api/processes" && method == "GET" -> {
                val limit = queryParam(query, "limit")?.toIntOrNull() ?: 50
                val sort = queryParam(query, "sort_by") ?: "cpu"
                json(output, metrics.processesJson(limit.coerceIn(1, 200), sort))
            }
            path == "/api/processes/kill" && method == "POST" -> {
                val payload = try {
                    JSONObject(body.toString(Charsets.UTF_8))
                } catch (_: Exception) {
                    JSONObject()
                }
                val pid = payload.optInt("pid", -1)
                val result = if (pid < 0) {
                    JSONObject().put("success", false).put("message", "Missing process id.")
                } else {
                    metrics.killProcess(pid)
                }
                json(output, result.toString())
            }
            method == "GET" -> serveAsset(output, path)
            else -> writeBytes(output, 404, "text/plain", "Not found".toByteArray())
        }
    }

    private fun serveAsset(output: OutputStream, path: String) {
        val relative = when {
            path == "/" -> "www/index.html"
            else -> "www" + path
        }
        val bytes = readAsset(relative)
        if (bytes != null) {
            writeBytes(output, 200, mime(relative), bytes)
            return
        }
        if (!path.startsWith("/api/") && !path.startsWith("/assets/")) {
            val index = readAsset("www/index.html")
            if (index != null) {
                writeBytes(output, 200, "text/html; charset=utf-8", index)
                return
            }
        }
        writeBytes(output, 404, "text/plain", "Not found".toByteArray())
    }

    private fun readAsset(path: String): ByteArray? {
        return try {
            assets.open(path).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    private fun serveWebSocket(socket: Socket, input: InputStream, output: OutputStream, key: String) {
        socket.soTimeout = 0
        val accept = Base64.encodeToString(
            MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).toByteArray(Charsets.US_ASCII)),
            Base64.NO_WRAP,
        )
        val response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n"
        output.write(response.toByteArray(Charsets.US_ASCII))
        output.flush()
        val open = AtomicBoolean(true)
        pool.execute {
            try {
                while (open.get()) {
                    val frame = readFrame(input) ?: break
                    val opcode = frame.first
                    if (opcode == 0x8) break
                    if (opcode == 0x9) writeFrame(output, 0xA, frame.second)
                }
            } catch (_: Exception) {
            } finally {
                open.set(false)
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
        try {
            while (open.get()) {
                writeFrame(output, 0x1, metrics.snapshotJson().toByteArray(Charsets.UTF_8))
                Thread.sleep(1500)
            }
        } catch (_: Exception) {
            open.set(false)
        }
    }

    private fun isWebSocket(headers: Map<String, String>, target: String): Boolean {
        return target.substringBefore('?') == "/api/ws/live" &&
            headers["upgrade"].equals("websocket", ignoreCase = true)
    }

    private fun json(output: OutputStream, body: String) {
        writeBytes(output, 200, "application/json; charset=utf-8", body.toByteArray(Charsets.UTF_8))
    }

    private fun writeBytes(output: OutputStream, status: Int, contentType: String, body: ByteArray) {
        val reason = if (status == 200) "OK" else if (status == 204) "No Content" else "Error"
        val header = "HTTP/1.1 $status $reason\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nCache-Control: no-cache\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun writeFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        output.write(0x80 or opcode)
        if (payload.size < 126) {
            output.write(payload.size)
        } else if (payload.size <= 65535) {
            output.write(126)
            output.write((payload.size shr 8) and 0xff)
            output.write(payload.size and 0xff)
        } else {
            output.write(127)
            for (shift in intArrayOf(56, 48, 40, 32, 24, 16, 8, 0)) {
                output.write((payload.size.toLong() shr shift).toInt() and 0xff)
            }
        }
        output.write(payload)
        output.flush()
    }

    private fun readFrame(input: InputStream): Pair<Int, ByteArray>? {
        val b0 = input.read()
        val b1 = input.read()
        if (b0 < 0 || b1 < 0) return null
        val opcode = b0 and 0x0f
        var len = b1 and 0x7f
        if (len == 126) {
            val hi = input.read()
            val lo = input.read()
            if (hi < 0 || lo < 0) return null
            len = (hi shl 8) or lo
        } else if (len == 127) {
            return null
        }
        val mask = ByteArray(4)
        if ((b1 and 0x80) != 0) {
            if (readExact(input, mask) != 4) return null
        }
        val payload = ByteArray(len)
        if (len > 0 && readExact(input, payload) != len) return null
        if ((b1 and 0x80) != 0) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
            }
        }
        return opcode to payload
    }

    private fun readHeaders(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        var matched = 0
        val pattern = byteArrayOf(13, 10, 13, 10)
        while (out.size() < 65536) {
            val value = input.read()
            if (value < 0) break
            out.write(value)
            if (value.toByte() == pattern[matched]) {
                matched += 1
                if (matched == 4) break
            } else {
                matched = if (value.toByte() == pattern[0]) 1 else 0
            }
        }
        return out.toByteArray()
    }

    private fun readExact(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val count = input.read(buffer, offset, buffer.size - offset)
            if (count < 0) return offset
            offset += count
        }
        return offset
    }

    private fun queryParam(query: String, name: String): String? {
        return query.split('&').firstNotNullOfOrNull { part ->
            val bits = part.split('=', limit = 2)
            if (bits.size == 2 && bits[0] == name) bits[1] else null
        }
    }

    private fun mime(path: String): String {
        return when {
            path.endsWith(".html") -> "text/html; charset=utf-8"
            path.endsWith(".js") -> "text/javascript; charset=utf-8"
            path.endsWith(".css") -> "text/css; charset=utf-8"
            path.endsWith(".svg") -> "image/svg+xml"
            path.endsWith(".json") -> "application/json"
            else -> "application/octet-stream"
        }
    }

    companion object {
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    }
}
