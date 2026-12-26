package com.example.service

import com.example.data.HeartbeatPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Strictly local loopback HTTP server bound exclusively to 127.0.0.1:8080.
 * Receives heartbeats from rejoin_heartbeat.txt via POST JSON or GET query without leaving the device.
 */
class LocalHeartbeatServer(
    private val port: Int = DEFAULT_PORT,
    private val onHeartbeat: (HeartbeatPayload) -> Unit,
    private val onDisconnect: (HeartbeatPayload) -> Unit = {},
    private val onLog: (String, Boolean) -> Unit
) {
    companion object {
        const val DEFAULT_PORT = 8080
        private const val LOOPBACK_HOST = "127.0.0.1"
        private const val MAX_BODY_BYTES = 16 * 1024
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    @Synchronized
    fun start(): Boolean {
        if (_isRunning.value && serverSocket?.isClosed == false) return true
        stop()
        return try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName(LOOPBACK_HOST), port), 32)
            }
            serverSocket = socket
            _isRunning.value = true
            onLog("Local HTTP Server เปิดทำงานที่ $LOOPBACK_HOST:$port", false)

            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    try {
                        val client = socket.accept()
                        launch { handleClient(client) }
                    } catch (_: Exception) {
                        if (socket.isClosed) break
                    }
                }
                _isRunning.value = false
            }
            true
        } catch (e: Exception) {
            _isRunning.value = false
            onLog("เปิด Local HTTP Server พอร์ต $port ไม่สำเร็จ: ${e.message}", true)
            false
        }
    }

    @Synchronized
    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        if (_isRunning.value) {
            _isRunning.value = false
            onLog("ปิด Local HTTP Server พอร์ต $port แล้ว", false)
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 4000
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0)?.uppercase() ?: ""
                val rawTarget = parts.getOrNull(1) ?: "/"
                val path = rawTarget.substringBefore("?")
                val queryString = rawTarget.substringAfter("?", "")

                var contentLength = 0
                var isChunked = false
                while (true) {
                    val headerLine = readAsciiLine(input) ?: break
                    if (headerLine.isEmpty()) break
                    val colonIdx = headerLine.indexOf(':')
                    if (colonIdx > 0) {
                        val name = headerLine.substring(0, colonIdx).trim().lowercase()
                        val value = headerLine.substring(colonIdx + 1).trim()
                        if (name == "content-length") {
                            contentLength = value.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
                        } else if (name == "transfer-encoding" && value.lowercase().contains("chunked")) {
                            isChunked = true
                        }
                    }
                }

                when {
                    method == "GET" && (path == "/" || path == "/health" || path == "/status") -> {
                        writeResponse(
                            output,
                            200,
                            "OK",
                            """{"ok":true,"service":"clone-rejoin-manager","port":$port}"""
                        )
                    }

                    method == "GET" && path == "/heartbeat" -> {
                        val payload = parseHeartbeatQuery(queryString)
                        if (payload != null) {
                            onHeartbeat(payload)
                            writeResponse(output, 200, "OK", """{"ok":true}""")
                        } else {
                            onLog("รับ GET /heartbeat แต่ข้อมูลไม่ครบ: $queryString", true)
                            writeResponse(output, 400, "Bad Request", """{"ok":false,"error":"invalid_query"}""")
                        }
                    }

                    method == "POST" && path == "/heartbeat" -> {
                        val bodyBytes = if (isChunked) {
                            readChunkedBytes(input, MAX_BODY_BYTES)
                        } else {
                            readFixedBytes(input, contentLength)
                        }
                        val bodyText = bodyBytes.toString(Charsets.UTF_8).trim()
                        val payload = parseHeartbeatJson(bodyText)
                        if (payload != null) {
                            onHeartbeat(payload)
                            writeResponse(output, 200, "OK", """{"ok":true}""")
                        } else {
                            onLog("รับ POST /heartbeat แต่ JSON ไม่ถูกต้อง (${bodyText.take(80)})", true)
                            writeResponse(output, 400, "Bad Request", """{"ok":false,"error":"invalid_json"}""")
                        }
                    }

                    method == "GET" && path == "/disconnect" -> {
                        val payload = parseHeartbeatQuery(queryString)
                        if (payload != null) {
                            onDisconnect(payload)
                            writeResponse(output, 200, "OK", """{"ok":true}""")
                        } else {
                            writeResponse(output, 400, "Bad Request", """{"ok":false,"error":"invalid_query"}""")
                        }
                    }

                    method == "POST" && path == "/disconnect" -> {
                        val bodyBytes = if (isChunked) {
                            readChunkedBytes(input, MAX_BODY_BYTES)
                        } else {
                            readFixedBytes(input, contentLength)
                        }
                        val bodyText = bodyBytes.toString(Charsets.UTF_8).trim()
                        val payload = parseHeartbeatJson(bodyText)
                        if (payload != null) {
                            onDisconnect(payload)
                            writeResponse(output, 200, "OK", """{"ok":true}""")
                        } else {
                            writeResponse(output, 400, "Bad Request", """{"ok":false,"error":"invalid_json"}""")
                        }
                    }

                    else -> {
                        writeResponse(output, 404, "Not Found", """{"ok":false,"error":"not_found"}""")
                    }
                }
            }
        }
    }

    private fun parseHeartbeatQuery(query: String): HeartbeatPayload? {
        if (query.isBlank()) return null
        val params = mutableMapOf<String, String>()
        for (pair in query.split("&")) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = pair.substring(0, eq).trim()
            val v = runCatching {
                java.net.URLDecoder.decode(pair.substring(eq + 1), Charsets.UTF_8.name())
            }.getOrDefault(pair.substring(eq + 1)).trim()
            params[k] = v
        }
        val pkg = params["packageName"].orEmpty()
        val username = params["username"].orEmpty()
        val userId = params["userId"].orEmpty()
        if (pkg.isBlank() && username.isBlank() && userId.isBlank()) return null
        return HeartbeatPayload(
            packageName = pkg,
            username = username,
            userId = userId,
            placeId = params["placeId"].orEmpty(),
            jobId = params["jobId"].orEmpty(),
            receivedAtMs = System.currentTimeMillis()
        )
    }

    private fun parseHeartbeatJson(raw: String): HeartbeatPayload? {
        if (raw.isEmpty()) return null
        return runCatching {
            val json = JSONObject(raw)
            val pkg = json.optString("packageName", "").trim()
            val username = json.optString("username", "").trim()
            val userId = json.optString("userId", "").trim()
            if (pkg.isBlank() && username.isBlank() && userId.isBlank()) return null
            HeartbeatPayload(
                packageName = pkg,
                username = username,
                userId = userId,
                placeId = json.optString("placeId", "").trim(),
                jobId = json.optString("jobId", "").trim(),
                receivedAtMs = System.currentTimeMillis()
            )
        }.getOrNull()
    }

    private fun readChunkedBytes(input: BufferedInputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        while (out.size() < maxBytes) {
            val sizeLine = readAsciiLine(input)?.trim()?.substringBefore(";") ?: break
            val chunkSize = sizeLine.toIntOrNull(16) ?: break
            if (chunkSize <= 0) break
            val allowed = minOf(chunkSize, maxBytes - out.size())
            val chunk = readFixedBytes(input, allowed)
            out.write(chunk)
            // Skip trailing CRLF after chunk data
            readAsciiLine(input)
        }
        return out.toByteArray()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var foundAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (foundAny) sb.toString() else null
            foundAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 4096) break
        }
        return sb.toString()
    }

    private fun readFixedBytes(input: BufferedInputStream, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == length) buffer else buffer.copyOf(offset)
    }

    private fun writeResponse(output: OutputStream, status: Int, reason: String, jsonBody: String) {
        val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(Charsets.US_ASCII)
        output.write(header)
        output.write(bodyBytes)
        output.flush()
    }
}
