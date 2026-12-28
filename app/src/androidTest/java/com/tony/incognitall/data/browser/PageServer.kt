package com.tony.incognitall.data.browser

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Serves [body] at every address without its own entry, on the device only. */
internal class PageServer : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int = socket.localPort
    val requests: MutableList<String> = CopyOnWriteArrayList()

    val redirects = ConcurrentHashMap<String, String>()
    val bodies = ConcurrentHashMap<String, String>()

    /** Addresses that answer only after a few seconds. */
    val slowPaths: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile var body = ""
    @Volatile var policy: String? = null

    init {
        thread(isDaemon = true) {
            try {
                while (true) socket.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    val request = reader.readLine() ?: return@use
                    while (!reader.readLine().isNullOrEmpty()) Unit
                    val path = request.split(' ')[1]
                    requests += path
                    if (path in slowPaths) Thread.sleep(SLOW_MILLIS)
                    redirects[path]?.let { target ->
                        client.getOutputStream().write(
                            "HTTP/1.1 302 Found\r\nLocation: $target\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                                .toByteArray(),
                        )
                        return@use
                    }
                    val html = "<!doctype html><title>page</title>" +
                        "<meta name=viewport content='width=device-width'>" +
                        "<style>a,button{position:fixed;inset:0;width:100%;height:100%}</style>${bodies[path] ?: body}"
                    val header = policy?.let { "Content-Security-Policy: $it\r\n" }.orEmpty()
                    client.getOutputStream().write(
                        ("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n$header" +
                            "Content-Length: ${html.toByteArray().size}\r\nConnection: close\r\n\r\n$html")
                            .toByteArray(),
                    )
                }
            } catch (_: SocketException) {
                // Closed by the test.
            }
        }
    }

    override fun close() = socket.close()

    private companion object {
        const val SLOW_MILLIS = 4_000L
    }
}
