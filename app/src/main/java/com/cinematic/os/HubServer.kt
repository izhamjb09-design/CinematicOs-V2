package com.cinematic.os

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/* A very small HTTPS server for devices on the same network. The caller supplies a TLS server socket.
   Pure Kotlin/JVM so the whole pairing and transfer protocol can be tested on a computer. */

class Peer(val id: String, val name: String, val ip: String) {
    @Volatile var approved = false
    @Volatile var clipboard = false
    @Volatile var lastSeen = 0L
    @Volatile var outSeq = 0
    @Volatile var outText = ""
}

class SharedFile(val id: Int, val name: String, val size: Long, val open: () -> InputStream)

class Transfer(val key: String, val name: String, val device: String, val total: Long, val incoming: Boolean) {
    @Volatile var done = 0L
    @Volatile var paused = false
    @Volatile var cancelled = false
    @Volatile var finished = false
    var startBytes = 0L
    var startAt = 0L
    @Volatile var lastAt = 0L
}

interface HubEvents {
    fun changed()
    /** A verified upload is complete. Move or copy [file]; the server deletes what is left of it. */
    fun received(file: File, name: String, device: String)
    fun sent(name: String, size: Long, device: String)
    fun clip(device: String, text: String)
}

class HubServer(
    private val socket: ServerSocket, private val dir: File, private val page: ByteArray,
    private val events: HubEvents, private val now: () -> Long = System::currentTimeMillis,
    private val maxFile: Long = 4L shl 30,
) {
    val peers = ConcurrentHashMap<String, Peer>()
    val transfers = ConcurrentHashMap<String, Transfer>()
    @Volatile var shared: List<SharedFile> = emptyList()
    @Volatile private var token = ""
    @Volatile var tokenExpires = 0L; private set
    @Volatile var lastActivity = now(); private set
    private val pool = Executors.newFixedThreadPool(8)
    private var failures = 0

    val port get() = socket.localPort

    fun start() {
        dir.mkdirs()
        Thread({
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: continue
                runCatching { pool.execute { serve(client) } }.onFailure { client.close() }
            }
        }, "hub-accept").apply { isDaemon = true }.start()
    }

    fun stop() {
        runCatching { socket.close() }
        pool.shutdownNow()
        peers.clear(); transfers.clear(); token = ""
        dir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
    }

    /** A new single-use pairing code. The previous one stops working. */
    fun newToken(validMillis: Long = 120_000): String {
        token = newSecret(); tokenExpires = now() + validMillis; failures = 0
        return token
    }

    fun approve(id: String) { peers[id]?.approved = true; events.changed() }
    fun revoke(id: String) {
        val name = peers.remove(id)?.name
        transfers.values.filter { it.device == name }.forEach { it.cancelled = true }
        events.changed()
    }

    fun sendClip(id: String, text: String): Boolean {
        val p = peers[id] ?: return false
        if (!p.approved || !p.clipboard) return false
        p.outText = text.take(100_000); p.outSeq++
        return true
    }

    private class Request(val method: String, val path: String, val query: Map<String, String>,
        val headers: Map<String, String>, val body: InputStream, val length: Long)

    private fun line(i: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 8192) {
            val c = i.read()
            if (c < 0) return null
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
        return null
    }

    private fun serve(client: Socket) {
        client.use { s ->
            runCatching {
                if (!isLocal(s.inetAddress)) return
                s.soTimeout = 30_000
                val input = BufferedInputStream(s.getInputStream(), 65536)
                val first = line(input)?.split(' ') ?: return
                if (first.size < 2) return
                val headers = HashMap<String, String>()
                while (headers.size < 60) {
                    val h = line(input) ?: return
                    if (h.isEmpty()) break
                    headers[h.substringBefore(':').trim().lowercase()] = h.substringAfter(':').trim()
                }
                val target = first[1]
                val query = target.substringAfter('?', "").split('&').filter { '=' in it }.associate {
                    it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
                }
                val out = s.getOutputStream()
                route(Request(first[0], target.substringBefore('?'), query, headers, input,
                    headers["content-length"]?.toLongOrNull() ?: 0L), s.inetAddress.hostAddress ?: "", out)
                out.flush()
            }
        }
    }

    private fun head(out: OutputStream, status: Int, type: String, length: Long, extra: String = "") {
        out.write(("HTTP/1.1 $status ${if (status < 300) "OK" else "Error"}\r\nContent-Type: $type\r\nContent-Length: $length\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n$extra\r\n").toByteArray())
    }

    private fun reply(out: OutputStream, status: Int, text: String = "", type: String = "text/plain; charset=utf-8") {
        val b = text.toByteArray()
        head(out, status, type, b.size.toLong()); out.write(b)
    }

    private fun quote(s: String) = buildString {
        append('"')
        for (c in s) when {
            c == '"' || c == '\\' -> append('\\').append(c)
            c < ' ' || c == '\u2028' || c == '\u2029' -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }

    private fun bodyText(r: Request, limit: Int): String? {
        if (r.length < 0 || r.length > limit) return null
        val b = ByteArray(r.length.toInt())
        var n = 0
        while (n < b.size) { val k = r.body.read(b, n, b.size - n); if (k < 0) return null; n += k }
        return String(b, Charsets.UTF_8)
    }

    private fun route(r: Request, ip: String, out: OutputStream) {
        if (r.method == "GET" && r.path == "/") {
            head(out, 200, "text/html; charset=utf-8", page.size.toLong(),
                "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'\r\n")
            out.write(page); return
        }
        if (r.method == "POST" && r.path == "/pair") return pair(r, ip, out)
        val peer = peers[r.headers["x-session"] ?: r.query["s"] ?: ""]
        if (peer == null || peer.ip != ip) return reply(out, 401, "Not paired")
        peer.lastSeen = now()
        if (r.path == "/state") return state(peer, out)
        if (!peer.approved) return reply(out, 403, "Waiting for approval on the tablet")
        lastActivity = now()
        when {
            r.path == "/up" -> upload(r, peer, out)
            r.path == "/file" && r.method == "GET" -> download(r, peer, out)
            r.path == "/clip" && r.method == "POST" -> {
                if (!peer.clipboard) return reply(out, 403, "Clipboard is off for this device")
                val text = bodyText(r, 400_000) ?: return reply(out, 413, "Text is too long")
                if (text.isNotEmpty()) events.clip(peer.name, text.take(100_000))
                reply(out, 200, "OK")
            }
            else -> reply(out, 404, "Not found")
        }
    }

    @Synchronized private fun pair(r: Request, ip: String, out: OutputStream) {
        val parts = bodyText(r, 400)?.split('\n') ?: return reply(out, 400)
        val ok = token.isNotEmpty() && now() < tokenExpires && parts[0] == token
        if (!ok) {
            if (++failures >= 10) token = ""
            return reply(out, 403, "This code has expired. Show a new QR code on the tablet.")
        }
        token = ""
        val name = safeName(parts.getOrElse(1) { "Device" }).take(40)
        val p = Peer(newSecret(), name, ip).also { it.lastSeen = now() }
        peers[p.id] = p
        lastActivity = now()
        events.changed()
        reply(out, 200, p.id)
    }

    private fun state(p: Peer, out: OutputStream) {
        val files = if (p.approved) shared.joinToString(",") { "{\"id\":${it.id},\"name\":${quote(it.name)},\"size\":${it.size}}" } else ""
        reply(out, 200, "{\"approved\":${p.approved},\"clipboard\":${p.clipboard},\"seq\":${p.outSeq}," +
            "\"text\":${quote(if (p.approved && p.clipboard) p.outText else "")},\"files\":[$files]}", "application/json")
    }

    private fun upload(r: Request, peer: Peer, out: OutputStream) {
        val name = safeName(r.query["name"] ?: "")
        val size = r.query["size"]?.toLongOrNull() ?: -1
        if (size <= 0 || size > maxFile) return reply(out, 413, "File is empty or too large")
        if (!allowedType(name)) return reply(out, 415, "Only photos, videos and documents are accepted")
        val key = "${peer.id.take(8)}|$size|$name"
        val part = File(dir, "${key.hashCode().toUInt()}-${peer.id.take(8)}.part")
        if (r.method == "DELETE") { part.delete(); transfers.remove(key); events.changed(); return reply(out, 200, "0") }
        val t = transfers.getOrPut(key) { Transfer(key, name, peer.name, size, true) }
        if (t.cancelled) { part.delete(); transfers.remove(key); return reply(out, 410, "Cancelled on the tablet") }
        if (r.method == "GET") return reply(out, 200, part.length().toString())
        if (t.paused) return reply(out, 423, "Paused on the tablet")
        val offset = r.headers["x-offset"]?.toLongOrNull() ?: 0
        if (offset != part.length()) return reply(out, 409, part.length().toString())
        if (r.length <= 0 || offset + r.length > size) return reply(out, 400, "Bad length")
        if (dir.usableSpace < size - offset + (50L shl 20)) return reply(out, 507, "The tablet does not have enough free space")
        if (t.startAt == 0L || now() - t.lastAt > 3000) { t.startAt = now(); t.startBytes = offset }
        RandomAccessFile(part, "rw").use { f ->
            f.seek(offset)
            val buf = ByteArray(65536)
            var left = r.length
            while (left > 0) {
                if (t.cancelled || peers[peer.id] == null) break
                val n = r.body.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
                if (n < 0) break
                f.write(buf, 0, n); left -= n
                t.done = f.filePointer; t.lastAt = now(); lastActivity = now()
            }
        }
        if (t.cancelled || peers[peer.id] == null) { part.delete(); transfers.remove(key); return reply(out, 410, "Cancelled on the tablet") }
        if (part.length() == size) {
            val first = ByteArray(16)
            val n = part.inputStream().use { it.read(first) }
            if (!contentMatches(name, first.copyOf(n.coerceAtLeast(0)))) {
                part.delete(); transfers.remove(key); events.changed()
                return reply(out, 422, "The file content does not match its type")
            }
            events.received(part, name, peer.name)
            part.delete(); t.finished = true; transfers.remove(key)
        }
        events.changed()
        reply(out, 200, (offset + r.length).toString())
    }

    private fun download(r: Request, peer: Peer, out: OutputStream) {
        val f = shared.find { it.id.toString() == r.query["id"] } ?: return reply(out, 404, "No longer shared")
        val from = Regex("bytes=(\\d+)-").find(r.headers["range"] ?: "")?.groupValues?.get(1)?.toLongOrNull() ?: 0
        if (from >= f.size && f.size > 0) return reply(out, 416)
        val key = "out|${peer.id.take(8)}|${f.id}"
        val t = Transfer(key, f.name, peer.name, f.size, false).also { it.startAt = now(); it.startBytes = from; it.done = from }
        transfers[key] = t
        val ascii = f.name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val utf = java.net.URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
        head(out, if (from > 0) 206 else 200, "application/octet-stream", f.size - from,
            "Content-Disposition: attachment; filename=\"$ascii\"; filename*=UTF-8''$utf\r\nAccept-Ranges: bytes\r\nETag: \"${f.id}-${f.size}\"\r\n" +
                if (from > 0) "Content-Range: bytes $from-${f.size - 1}/${f.size}\r\n" else "")
        try {
            f.open().use { input ->
                var skip = from
                while (skip > 0) { val k = input.skip(skip); if (k <= 0) return; skip -= k }
                val buf = ByteArray(65536)
                while (t.done < f.size) {
                    while (t.paused && !t.cancelled && peers[peer.id] != null) Thread.sleep(200)
                    if (t.cancelled || peers[peer.id] == null) return
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n); t.done += n; t.lastAt = now(); lastActivity = now()
                }
            }
            out.flush()
            if (t.done >= f.size) events.sent(f.name, f.size, peer.name)
        } finally {
            transfers.remove(key); events.changed()
        }
    }
}
