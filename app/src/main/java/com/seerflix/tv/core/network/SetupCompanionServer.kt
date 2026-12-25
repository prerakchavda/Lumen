package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.MS_PER_MINUTE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

data class CompanionFormResult(
    val jellyfinUrl: String = "",
    val jellyfinLocalUrl: String = "",
    val seerrUrl: String = "",
    val seerrLocalUrl: String = "",
    val trustSelfSigned: Boolean = false,
    val seerrApiKey: String = ""
)

/** @param lanAddress the address of this TV on the home network, or null when it has none. */
class SetupCompanionServer internal constructor(private val lanAddress: () -> String?) {
    @Inject
    constructor() : this({ findLanIpv4Address() })

    // Own small pool: handlers block on socket reads, and on the shared IO dispatcher a LAN
    // device holding many slow connections open could starve the whole app's IO.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(MAX_CLIENTS + 1))

    /** Guards starting, stopping and the hand-over from one form to the next. */
    private val lock = Any()
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val clientSlots = java.util.concurrent.Semaphore(MAX_CLIENTS)
    private val openClients = java.util.Collections.newSetFromMap(
        java.util.concurrent.ConcurrentHashMap<Socket, Boolean>()
    )
    private var idleJob: Job? = null

    /** Path segment of the form that may still be submitted; each one works once. */
    private val activeToken = AtomicReference<String?>(null)

    /** What the form is pre-filled with. */
    @Volatile
    private var formDefaults = CompanionFormResult()

    @Volatile
    private var expectedHost: String? = null

    /** The address of the form as shown on screen; a new one after every submission. */
    @Volatile
    var companionUrl: String? = null
        private set

    /**
     * @param jellyfinOnly the form only asks for a Jellyfin address (adding another server),
     *   not the Seerr fields of first-time setup.
     * @param onSubmitted called with what the phone sent. By then [companionUrl] is the address of a
     *   fresh form (the submitted one is spent), so the QR code on screen has to be updated.
     * @param onExpired called when the server shuts itself down after [IDLE_TIMEOUT_MS] without a
     *   request (so the form isn't left listening on the LAN while the app sits in the background).
     */
    fun start(
        currentValues: CompanionFormResult = CompanionFormResult(),
        jellyfinOnly: Boolean = false,
        onExpired: () -> Unit = {},
        onSubmitted: (CompanionFormResult) -> Unit
    ): String? {
        stop()
        val lanIp = lanAddress() ?: return null
        // Bind only to the LAN interface we advertise (not 0.0.0.0, which would also expose the
        // form on VPN/other interfaces).
        val socket = runCatching {
            ServerSocket(0, 8, InetAddress.getByName(lanIp))
        }.getOrNull() ?: return null
        // Unguessable path segment shown only in the on-screen QR/URL: other devices on the LAN
        // can neither read the pre-filled form (server URLs; the Seerr API key is never sent) nor push
        // server URLs to the TV.
        val token = generateAccessToken()
        val host = "$lanIp:${socket.localPort}"
        val url = formUrl(host, token)
        synchronized(lock) {
            serverSocket = socket
            formDefaults = currentValues.copy(seerrApiKey = "")
            activeToken.set(token)
            expectedHost = host
            companionUrl = url
            restartIdleTimer(socket, onExpired)
            acceptJob = acceptClients(socket, jellyfinOnly, onExpired, onSubmitted)
        }
        return url
    }

    /** Synchronized with [stop], so a connection racing it can't leave a timer behind. */
    private fun restartIdleTimer(socket: ServerSocket, onExpired: () -> Unit) = synchronized(lock) {
        if (serverSocket !== socket) return@synchronized
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_TIMEOUT_MS)
            val expired = synchronized(lock) {
                // A connection may have restarted the timer while this one was firing.
                (isActive && serverSocket === socket).also { if (it) stop() }
            }
            if (expired) onExpired()
        }
    }

    private fun acceptClients(
        socket: ServerSocket,
        jellyfinOnly: Boolean,
        onExpired: () -> Unit,
        onSubmitted: (CompanionFormResult) -> Unit
    ): Job =
        scope.launch {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                // Any connection attempt counts as activity for the idle shutdown.
                restartIdleTimer(socket, onExpired)
                // The form being served now: a submission replaces it for later connections.
                val token = activeToken.get().orEmpty()
                // A phone needs one or two connections; turn away anything beyond a few at once.
                if (!clientSlots.tryAcquire()) {
                    runCatching { client.close() }
                    continue
                }
                openClients.add(client)
                // ATOMIC: a stop() between accept and start must still run the finally block,
                // or the slot leaks and, after a few, every phone connection is refused.
                launch(start = kotlinx.coroutines.CoroutineStart.ATOMIC) {
                    try {
                        // Never let one bad connection crash the app (uncaught exception in scope).
                        runCatching { handleClient(client, token, formDefaults, jellyfinOnly, onSubmitted) }
                    } finally {
                        runCatching { client.close() }
                        openClients.remove(client)
                        clientSlots.release()
                    }
                }
            }
        }

    /**
     * Spends [token] and puts a fresh form in its place, pre-filled with what was [submitted] so a
     * typo can be corrected from the phone. False when it was already spent, or the server stopped.
     */
    private fun replaceForm(token: String, submitted: CompanionFormResult): Boolean = synchronized(lock) {
        val host = expectedHost
        val next = generateAccessToken()
        // Whoever swaps the token out first owns the submission; a double tap or a replay loses.
        val spent = host != null && activeToken.compareAndSet(token, next)
        if (spent) {
            // The Seerr API key is never served back over plain HTTP.
            formDefaults = submitted.copy(seerrApiKey = "")
            companionUrl = formUrl(host.orEmpty(), next)
        }
        spent
    }

    fun stop() = synchronized(lock) {
        idleJob?.cancel()
        idleJob = null
        acceptJob?.cancel()
        acceptJob = null
        activeToken.set(null)
        expectedHost = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        // In-flight connections would otherwise outlive the setup screen.
        openClients.toList().forEach { runCatching { it.close() } }
        openClients.clear()
        companionUrl = null
    }

    /** Stops the server and cancels its background coroutine scope (call from ViewModel.onCleared). */
    fun close() {
        stop()
        scope.coroutineContext[Job]?.cancel()
    }

    private fun handleClient(
        socket: Socket,
        token: String,
        defaults: CompanionFormResult,
        jellyfinOnly: Boolean,
        onSubmitted: (CompanionFormResult) -> Unit
    ) {
        socket.use { client ->
            client.soTimeout = 3_000
            val input = BufferedInputStream(client.getInputStream())
            val req = readHttpRequest(input) ?: run {
                writeHttpResponse(
                    client,
                    status = "400 Bad Request",
                    html = "<!doctype html><title>Bad Request</title>"
                )
                return
            }
            if (req.tooLarge) {
                writeHttpResponse(
                    client,
                    status = "413 Payload Too Large",
                    html = "<!doctype html><title>Too Large</title>"
                )
                return
            }
            val firstLine = req.headers.lineSequence().firstOrNull().orEmpty()
            val parts = firstLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase().orEmpty()
            val path = parts.getOrNull(1).orEmpty()

            // DNS rebinding protection: only accept requests addressed to our bound LAN IP:port.
            // Every browser sends Host, so a request without one is not from the phone form.
            val hostHeader = extractHeader(req.headers, "Host")
            val boundHost = expectedHost
            if (hostHeader == null || (boundHost != null && !hostHeader.equals(boundHost, ignoreCase = true))) {
                writeHttpResponse(client, status = "403 Forbidden", html = "<!doctype html><title>Forbidden</title>")
                return
            }

            if (activeToken.get() != token || !isAuthorizedPath(path, token)) {
                writeHttpResponse(client, status = "404 Not Found", html = "<!doctype html><title>Not found</title>")
                return
            }

            val subPath = path.removePrefix("/$token").substringBefore('?')
            if (method == "POST" && subPath.startsWith("/save")) {
                val parsed = runCatching { parseFormBody(req.body) }.getOrNull()
                if (parsed == null) {
                    writeHttpResponse(
                        client,
                        status = "400 Bad Request",
                        html = "<!doctype html><title>Invalid form</title>"
                    )
                    return
                }
                // Each form is submitted once, so a stale LAN tab can't replay it.
                if (!replaceForm(token, parsed)) {
                    writeHttpResponse(
                        client,
                        status = "404 Not Found",
                        html = "<!doctype html><title>Not found</title>"
                    )
                    return
                }
                onSubmitted(parsed)
                writeHttpResponse(
                    client,
                    status = "200 OK",
                    html = buildSavedHtml()
                )
            } else {
                writeHttpResponse(
                    client,
                    status = "200 OK",
                    html = buildFormHtml(defaults, token, jellyfinOnly)
                )
            }
        }
    }

    private data class ParsedHttpRequest(
        val headers: String,
        val body: String,
        val tooLarge: Boolean = false
    )

    private fun readHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val buf = ByteArrayOutputStream()
        val chunk = ByteArray(2048)
        var headerEndByte = -1
        var expectedBodyBytes = 0
        // Whole-request deadline: the socket timeout only bounds each read, so a client dripping
        // a byte every few seconds could otherwise hold its slot indefinitely.
        val deadline = System.currentTimeMillis() + REQUEST_DEADLINE_MS

        while (true) {
            if (System.currentTimeMillis() > deadline) return null
            // The loop ends by itself once the request is complete. A timeout or a dropped connection
            // before that is an error: acting on the part that did arrive would submit half a form.
            val read = runCatching { input.read(chunk) }.getOrDefault(-1)
            if (read <= 0) return null
            buf.write(chunk, 0, read)
            if (buf.size() > MAX_REQUEST_BYTES) {
                return ParsedHttpRequest(headers = "", body = "", tooLarge = true)
            }
            val rawBytes = buf.toByteArray()
            if (headerEndByte < 0) {
                headerEndByte = findHeaderEndIndex(rawBytes)
                if (headerEndByte >= 0) {
                    val headers = String(rawBytes, 0, headerEndByte, StandardCharsets.ISO_8859_1)
                    val contentLength = extractContentLength(headers)
                    if (contentLength < 0) return null
                    if (contentLength > MAX_REQUEST_BYTES) {
                        return ParsedHttpRequest(headers = headers, body = "", tooLarge = true)
                    }
                    expectedBodyBytes = contentLength
                }
            }
            if (headerEndByte >= 0) {
                val receivedBodyBytes = rawBytes.size - (headerEndByte + 4)
                if (receivedBodyBytes >= expectedBodyBytes) break
            }
        }
        val request = buf.toByteArray()
        return ParsedHttpRequest(
            headers = String(request, 0, headerEndByte, StandardCharsets.ISO_8859_1),
            body = String(request, headerEndByte + 4, expectedBodyBytes, StandardCharsets.UTF_8)
        )
    }

    private fun findHeaderEndIndex(bytes: ByteArray): Int {
        for (i in 0..bytes.size - 4) {
            if (bytes[i] == 13.toByte() && bytes[i + 1] == 10.toByte() &&
                bytes[i + 2] == 13.toByte() && bytes[i + 3] == 10.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private fun extractHeader(headers: String, name: String): String? =
        headers.lineSequence()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()

    private fun extractContentLength(headers: String): Int {
        val raw = extractHeader(headers, "Content-Length") ?: return 0
        return raw.toIntOrNull() ?: -1
    }

    private fun writeHttpResponse(socket: Socket, status: String, html: String) {
        val bodyBytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)

        runCatching {
            val out = socket.getOutputStream()
            out.write(headers)
            out.write(bodyBytes)
            out.flush()
        }
    }

    private fun seerrFieldsHtml(defaults: CompanionFormResult): String = """
            <label>Seerr / Jellyseerr URL (Optional — leave blank for Jellyfin-Only Mode)</label>
            <input type="text" inputmode="url" autocapitalize="off" autocorrect="off" spellcheck="false" name="seerrUrl" placeholder="https://seerr.example.com" value="${escapeHtml(
        defaults.seerrUrl
    )}"/>
            <label>Seerr Local LAN URL (Optional)</label>
            <input type="text" inputmode="url" autocapitalize="off" autocorrect="off" spellcheck="false" name="seerrLocalUrl" placeholder="http://192.168.1.50:5055" value="${escapeHtml(
        defaults.seerrLocalUrl
    )}"/>
            <label>Seerr API Key (Optional)</label>
            <input type="password" autocomplete="off" name="seerrApiKey" placeholder="Optional · leave blank to keep the current key" value=""/>
    """

    private fun buildFormHtml(defaults: CompanionFormResult, token: String, jellyfinOnly: Boolean = false): String = """
        <!doctype html>
        <html lang="en">
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1"/>
          <title>Lumen TV Setup</title>
          <style>
            body{background:#111;color:#fff;font-family:system-ui,-apple-system,sans-serif;padding:20px;max-width:480px;margin:0 auto;}
            h1{color:#e50914;font-size:24px;margin-bottom:8px;}
            p{color:#aaa;font-size:14px;margin-bottom:20px;}
            label{display:block;font-size:13px;font-weight:600;margin-top:14px;margin-bottom:6px;color:#ddd;}
            input[type=text],input[type=url],input[type=password]{width:100%;box-sizing:border-box;padding:12px;border-radius:8px;border:1px solid #333;background:#1e1e1e;color:#fff;font-size:15px;}
            .check{display:flex;align-items:center;gap:10px;margin-top:16px;}
            button{margin-top:22px;width:100%;padding:14px;border:none;border-radius:8px;background:#e50914;color:#fff;font-weight:700;font-size:16px;cursor:pointer;}
          </style>
        </head>
        <body>
          <h1>Lumen TV Companion</h1>
          <p>${if (jellyfinOnly) "Paste the address of the Jellyfin server you want to add to send it straight to your TV." else "Paste your server URLs from your phone to send them straight to your TV."}</p>
          <form method="POST" action="/$token/save">
            <label>Jellyfin URL (Remote or Primary)</label>
            <input type="text" inputmode="url" autocapitalize="off" autocorrect="off" spellcheck="false" name="jellyfinUrl" placeholder="https://jf.example.com" value="${escapeHtml(
        defaults.jellyfinUrl
    )}"/>
            <label>Jellyfin Local LAN URL (Optional)</label>
            <input type="text" inputmode="url" autocapitalize="off" autocorrect="off" spellcheck="false" name="jellyfinLocalUrl" placeholder="http://192.168.1.50:8096" value="${escapeHtml(
        defaults.jellyfinLocalUrl
    )}"/>
            ${if (jellyfinOnly) "" else seerrFieldsHtml(defaults)}
            <label class="check">
              <input type="checkbox" name="trustSelfSigned" value="true" ${if (defaults.trustSelfSigned) "checked" else ""}/>
              <span>Trust self-signed HTTPS certificates</span>
            </label>
            <button type="submit">Send to TV</button>
          </form>
        </body>
        </html>
    """.trimIndent()

    private fun buildSavedHtml(): String = """
        <!doctype html>
        <html lang="en">
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1"/>
          <title>Sent to TV</title>
          <style>
            body{background:#111;color:#fff;font-family:system-ui,sans-serif;padding:36px 20px;text-align:center;}
            h1{color:#46d369;}
          </style>
        </head>
        <body>
          <h1>Sent to Lumen TV!</h1>
          <p>Check your TV screen and click Test &amp; Continue.</p>
        </body>
        </html>
    """.trimIndent()

    private fun escapeHtml(value: String): String =
        value.replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    companion object {
        private const val MAX_CLIENTS = 4
        private const val MAX_REQUEST_BYTES = 32_768
        private const val REQUEST_DEADLINE_MS = 10_000L
        private val secureRandom = SecureRandom()

        private val HOME_NETWORK_INTERFACES = listOf("eth", "wlan", "en", "wl")
        private val OTHER_NETWORK_INTERFACES =
            listOf("tun", "tap", "ppp", "wg", "ipsec", "p2p", "rmnet", "ccmni", "dummy")

        /** The form stops listening after this long without a request from the phone. */
        const val IDLE_TIMEOUT_MS = 10 * MS_PER_MINUTE

        internal fun generateAccessToken(): String {
            val bytes = ByteArray(12)
            secureRandom.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        internal fun isAuthorizedPath(path: String, token: String): Boolean {
            if (token.isBlank()) return false
            val prefix = "/$token"
            return path == prefix || path.startsWith("$prefix/") || path.startsWith("$prefix?")
        }

        fun parseFormBody(body: String): CompanionFormResult {
            val fields = mutableMapOf<String, String>()
            body.split("&").forEach { pair ->
                if (pair.isBlank()) return@forEach
                val idx = pair.indexOf('=')
                if (idx <= 0) return@forEach
                val key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                val value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                fields[key] = value.trim()
            }
            return CompanionFormResult(
                jellyfinUrl = fields["jellyfinUrl"].orEmpty(),
                jellyfinLocalUrl = fields["jellyfinLocalUrl"].orEmpty(),
                seerrUrl = fields["seerrUrl"].orEmpty(),
                seerrLocalUrl = fields["seerrLocalUrl"].orEmpty(),
                trustSelfSigned = fields["trustSelfSigned"] == "true" || fields["trustSelfSigned"] == "on",
                seerrApiKey = fields["seerrApiKey"].orEmpty()
            )
        }

        private fun formUrl(host: String, token: String) = "http://$host/$token/"

        /**
         * Lower is better: the wired / Wi-Fi network a phone is on first; VPN, Wi-Fi Direct and
         * mobile data last, since a phone on the home network can't reach the TV through those.
         */
        internal fun interfaceRank(name: String): Int = when {
            OTHER_NETWORK_INTERFACES.any { name.startsWith(it, ignoreCase = true) } -> 2
            HOME_NETWORK_INTERFACES.any { name.startsWith(it, ignoreCase = true) } -> 0
            else -> 1
        }

        fun findLanIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                interfaces.asSequence()
                    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                    .sortedBy { interfaceRank(it.name) }
                    .flatMap { it.inetAddresses.toList().asSequence() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull()
        }
    }
}
