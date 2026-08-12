package com.agentedu.fullnative.codex

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder

/**
 * 브라우저가 http://localhost:1455/auth/callback?code=..&state=.. 로 리다이렉트하면
 * 그 code/state 를 받아오는 아주 작은 로컬 HTTP 서버. (openai_codex_auth.py 의 콜백 서버 대응)
 */
object LoopbackServer {
    data class Redirect(val code: String?, val state: String?)

    suspend fun awaitRedirect(
        timeoutMs: Int = 180_000,
        onListening: () -> Unit = {},
    ): Redirect = withContext(Dispatchers.IO) {
        ServerSocket().use { server ->
            server.reuseAddress = true
            server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), CodexAuth.CALLBACK_PORT))
            server.soTimeout = timeoutMs
            onListening()
            while (true) {
                val socket = try {
                    server.accept()
                } catch (e: SocketTimeoutException) {
                    return@withContext Redirect(null, null)
                }
                socket.use { s ->
                    val requestLine = readRequestLine(s)
                    val path = requestLine.split(" ").getOrNull(1).orEmpty()
                    if (path.startsWith("/auth/callback")) {
                        val params = parseQuery(path)
                        respond(s, params["code"] != null)
                        return@withContext Redirect(params["code"], params["state"])
                    } else {
                        respond(s, false)
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            Redirect(null, null)
        }
    }

    private fun readRequestLine(socket: Socket): String =
        socket.getInputStream().bufferedReader().readLine() ?: ""

    private fun parseQuery(path: String): Map<String, String> {
        val query = path.substringAfter('?', "")
        if (query.isEmpty()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val i = pair.indexOf('=')
            if (i < 0) return@mapNotNull null
            val key = pair.substring(0, i)
            val value = runCatching { URLDecoder.decode(pair.substring(i + 1), "UTF-8") }.getOrDefault("")
            key to value
        }.toMap()
    }

    private fun respond(socket: Socket, ok: Boolean) {
        val message = if (ok) {
            "<h2>✅ 로그인 성공</h2><p>이 탭을 닫고 앱으로 돌아가세요.</p>"
        } else {
            "<h2>대기 중…</h2>"
        }
        val body = "<!doctype html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<title>문해력 풀네이티브</title></head><body style=\"font-family:sans-serif;text-align:center;padding:40px\">" +
            message + "</body></html>"
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(header.toByteArray(Charsets.UTF_8))
            write(bytes)
            flush()
        }
    }
}
