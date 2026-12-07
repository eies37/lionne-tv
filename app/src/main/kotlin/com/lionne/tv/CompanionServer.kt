package com.lionne.tv

import android.util.Log
import android.util.Base64
import org.json.JSONObject
import java.net.InetAddress
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketTimeoutException
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * API locale de la télécommande Clairine. Aucun contrôle n'est accepté avant
 * association par le code visible sur la TV. Ne dépend d'aucun serveur cloud.
 */
internal class CompanionServer(
    private val onCommand: (type: String, value: String) -> String,
) {
    companion object { const val PORT = 8877 }
    private val random = SecureRandom()
    val pin: String = (100000 + random.nextInt(900000)).toString()
    private val token = ByteArray(32).also(random::nextBytes).let {
        Base64.encodeToString(it, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }
    private val running = AtomicBoolean(false)
    private val workers = Executors.newFixedThreadPool(3)
    private val failures = mutableMapOf<String, Pair<Int, Long>>()
    private var socket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var discoverySocket: DatagramSocket? = null
    private var discoveryThread: Thread? = null

    fun start(): Boolean = try {
        socket = ServerSocket(PORT, 8, InetAddress.getByName("0.0.0.0"))
        running.set(true)
        acceptThread = Thread({
            while (running.get()) {
                try {
                    val peer = socket?.accept() ?: break
                    workers.execute { handle(peer) }
                } catch (e: Exception) {
                    if (running.get()) Log.w("ClairineRemote", "Connexion refusée", e)
                }
            }
        }, "ClairineRemoteAccept").also { it.isDaemon = true; it.start() }
        // Découverte automatique : le téléphone n'a jamais besoin d'afficher l'adresse IP.
        // Uniquement un identifiant de service, aucun secret ni jeton transmis.
        try {
            discoverySocket = DatagramSocket(PORT + 1).apply { soTimeout = 1000 }
            discoveryThread = Thread({
                val incoming = ByteArray(128)
                while (running.get()) {
                    try {
                        val packet = DatagramPacket(incoming, incoming.size)
                        discoverySocket?.receive(packet) ?: break
                        val sender = packet.address
                        if (!sender.isSiteLocalAddress && !sender.isLoopbackAddress) continue
                        val request = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        if (request == "CLAIRINE_DISCOVER_V1") {
                            val response = "CLAIRINE_TV_V1".toByteArray(Charsets.UTF_8)
                            discoverySocket?.send(DatagramPacket(response, response.size, sender, packet.port))
                        }
                    } catch (_: SocketTimeoutException) {
                        // Réveil périodique pour observer stop().
                    } catch (e: Exception) {
                        if (running.get()) Log.w("ClairineRemote", "Découverte indisponible", e)
                    }
                }
            }, "ClairineRemoteDiscovery").also { it.isDaemon = true; it.start() }
        } catch (e: Exception) {
            Log.w("ClairineRemote", "UDP discovery indisponible (la télécommande peut réessayer)", e)
        }
        true
    } catch (e: Exception) {
        Log.e("ClairineRemote", "Port local indisponible", e)
        false
    }

    fun stop() {
        running.set(false)
        runCatching { socket?.close() }
        runCatching { discoverySocket?.close() }
        workers.shutdownNow()
        acceptThread?.interrupt()
        discoveryThread?.interrupt()
    }

    private fun handle(peer: Socket) {
        peer.use { client ->
            try {
                client.soTimeout = 4000
                val ip = client.inetAddress
                if (!ip.isSiteLocalAddress && !ip.isLoopbackAddress) {
                    respond(client, 403, JSONObject().put("error", "Réseau local uniquement"))
                    return
                }
                // Parse HTTP headers and JSON body as bytes, not UTF-8 characters:
                // Content-Length is byte-counted and French speech contains multibyte accents.
                val input = client.getInputStream()
                val rawHeader = java.io.ByteArrayOutputStream()
                var matched = 0
                while (matched < 4 && rawHeader.size() < 8192) {
                    val byte = input.read()
                    if (byte < 0) return
                    rawHeader.write(byte)
                    matched = if (byte == "\r\n\r\n"[matched].code) matched + 1
                        else if (byte == '\r'.code) 1 else 0
                }
                if (matched != 4) return
                val lines = rawHeader.toString("ISO-8859-1").split("\r\n")
                val parts = lines.firstOrNull()?.split(" ") ?: return
                if (parts.size < 2) return
                val method = parts[0]
                val route = parts[1]
                var length = 0
                var auth = ""
                if (lines.size > 35) return
                for (header in lines.drop(1)) {
                    if (header.length > 2048) return
                    when {
                        header.startsWith("Content-Length:", true) ->
                            length = header.substringAfter(':').trim().toIntOrNull() ?: return
                        header.startsWith("X-Clairine-Token:", true) ->
                            auth = header.substringAfter(':').trim()
                    }
                }
                if (length !in 0..4096) {
                    respond(client, 413, JSONObject().put("error", "Message trop long"))
                    return
                }
                val bytes = ByteArray(length)
                var received = 0
                while (received < length) {
                    val n = input.read(bytes, received, length - received)
                    if (n <= 0) return
                    received += n
                }
                val body = if (length > 0) JSONObject(String(bytes, Charsets.UTF_8)) else JSONObject()
                if (route == "/health" && method == "GET") {
                    respond(client, 200, JSONObject().put("app", "Clairine TV").put("version", 1))
                    return
                }
                if (route == "/pair" && method == "POST") {
                    val host = ip.hostAddress.orEmpty()
                    val now = System.currentTimeMillis()
                    val state = synchronized(failures) { failures[host] }
                    if (state != null && state.first >= 5 && now - state.second < 60000) {
                        respond(client, 429, JSONObject().put("error", "Trop de tentatives. Réessaie dans une minute."))
                        return
                    }
                    if (body.optString("pin") != pin) {
                        synchronized(failures) {
                            val count = if (state == null || now - state.second > 60000) 1 else state.first + 1
                            failures[host] = count to now
                        }
                        respond(client, 403, JSONObject().put("error", "Code incorrect"))
                        return
                    }
                    synchronized(failures) { failures.remove(host) }
                    respond(client, 200, JSONObject().put("token", token).put("status", "paired"))
                    return
                }
                // Compare exact bearer token; un téléphone non associé ne pilote jamais la TV.
                if (auth != token || !running.get()) {
                    respond(client, 401, JSONObject().put("error", "Associe le téléphone sur la TV"))
                    return
                }
                when {
                    route == "/key" && method == "POST" -> {
                        val value = body.optString("key")
                        if (value !in setOf("up", "down", "left", "right", "ok", "back", "home")) {
                            respond(client, 400, JSONObject().put("error", "Touche inconnue"))
                        } else {
                            respond(client, 200, JSONObject().put("reply", onCommand("key", value)))
                        }
                    }
                    route == "/claire" && method == "POST" -> {
                        val phrase = body.optString("text").trim().take(400)
                        if (phrase.isBlank()) {
                            respond(client, 400, JSONObject().put("error", "Demande vide"))
                        } else {
                            respond(client, 200, JSONObject().put("reply", onCommand("claire", phrase)))
                        }
                    }
                    else -> respond(client, 404, JSONObject().put("error", "Commande inconnue"))
                }
            } catch (e: Exception) {
                Log.w("ClairineRemote", "Requête rejetée", e)
                runCatching { respond(client, 400, JSONObject().put("error", "Requête invalide")) }
            }
        }
    }

    private fun respond(socket: Socket, status: Int, json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        val label = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val header = "HTTP/1.1 $status $label\r\nContent-Type: application/json; charset=utf-8\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\nContent-Length: ${bytes.size}\r\n\r\n"
        socket.getOutputStream().write(header.toByteArray(Charsets.US_ASCII))
        socket.getOutputStream().write(bytes)
        socket.getOutputStream().flush()
    }
}
