package ava.music.net

import android.content.Context
import ava.music.App
import ava.music.data.Song
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.math.BigInteger
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Short shareable code for "IP + port". Pure & testable. */
object ListenCode {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ" // no I/L/O/U

    fun encode(ip: String, port: Int): String? {
        val parts = ip.split('.').map { it.toIntOrNull() ?: return null }
        if (parts.size != 4 || parts.any { it !in 0..255 } || port !in 1..65535) return null
        var value = BigInteger.ZERO
        parts.forEach { value = value.shiftLeft(8).or(BigInteger.valueOf(it.toLong())) }
        value = value.shiftLeft(16).or(BigInteger.valueOf(port.toLong()))
        val sb = StringBuilder()
        val base = BigInteger.valueOf(32)
        repeat(10) {
            sb.append(ALPHABET[value.mod(base).toInt()])
            value = value.shiftRight(5)
        }
        val s = sb.reverse().toString()
        return s.substring(0, 5) + "-" + s.substring(5)
    }

    fun decode(code: String): Pair<String, Int>? {
        val clean = code.uppercase().replace("-", "").replace(" ", "")
        if (clean.length != 10) return null
        var value = BigInteger.ZERO
        clean.forEach { c ->
            val idx = ALPHABET.indexOf(c)
            if (idx < 0) return null
            value = value.shiftLeft(5).or(BigInteger.valueOf(idx.toLong()))
        }
        if (value.bitLength() > 48) return null
        val port = value.and(BigInteger.valueOf(0xFFFF)).toInt()
        value = value.shiftRight(16)
        val octets = IntArray(4)
        for (i in 3 downTo 0) {
            octets[i] = value.and(BigInteger.valueOf(0xFF)).toInt()
            value = value.shiftRight(8)
        }
        if (port !in 1..65535 || octets[0] == 0) return null
        return octets.joinToString(".") to port
    }
}

data class ListenUiState(
    val role: Int = 0, // 0 none / 1 host / 2 guest
    val statusFa: String = "",
    val code: String = "",
    val guests: Int = 0,
    val connected: Boolean = false,
    val trackTitle: String = "",
)

/**
 * «شنیدن دسته‌جمعی» — free local Wi-Fi listening. The host shares a code/QR;
 * guests on the same network connect directly (no server, no internet).
 * Host controls playback; guests sync within ~300 ms and auto-reconnect.
 * Locked (private) songs are never shared.
 */
object ListenSession {
    const val PORT = 45110

    private val _state = MutableStateFlow(ListenUiState())
    val state: StateFlow<ListenUiState> = _state

    private var scope: CoroutineScope? = null
    private var server: ServerSocket? = null
    private val clients = CopyOnWriteArrayList<Socket>()
    @Volatile private var forceResync = false

    fun localIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()

    fun startHost(app: App): Boolean {
        stop()
        val ip = localIp() ?: run {
            _state.value = ListenUiState(statusFa = "به وای‌فای وصل نیستید. اول به همان شبکه مهمان‌ها وصل شوید.")
            return false
        }
        val srv = runCatching { ServerSocket(PORT) }.getOrNull() ?: run {
            _state.value = ListenUiState(statusFa = "شروع میزبانی ممکن نشد؛ دوباره تلاش کنید.")
            return false
        }
        server = srv
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        val code = ListenCode.encode(ip, PORT) ?: ""
        _state.value = ListenUiState(role = 1, code = code, statusFa = "در انتظار مهمان‌ها…", connected = true)
        // accept loop
        s.launch {
            while (isActive) {
                val socket = runCatching { srv.accept() }.getOrNull() ?: break
                launch { handleClient(app, socket) }
            }
        }
        // state broadcast loop
        s.launch {
            while (isActive) {
                val json = hostStateJson(app)
                val line = json.toString() + "\n"
                val dead = mutableListOf<Socket>()
                clients.forEach { c ->
                    runCatching {
                        synchronized(c) { c.getOutputStream().write(line.toByteArray()); c.getOutputStream().flush() }
                    }.onFailure { dead.add(c) }
                }
                dead.forEach { c -> clients.remove(c); runCatching { c.close() } }
                _state.value = _state.value.copy(
                    guests = clients.size,
                    trackTitle = json.optString("t"),
                    statusFa = if (clients.isEmpty()) "در انتظار مهمان‌ها…" else "${clients.size} مهمان متصل",
                )
                delay(500)
            }
        }
        return true
    }

    private fun lockedIds(app: App): Set<Long> {
        if (app.lockStore.unlocked.value) return emptySet()
        return app.libraryStore.playlists.value.filter { it.locked }.flatMap { it.songIds }.toSet()
    }

    private suspend fun hostStateJson(app: App): JSONObject = withContext(Dispatchers.Main) {
        val c = app.playerConnection.controller.value
        val id = c?.currentMediaItem?.mediaId?.toLongOrNull()
        val priv = id != null && id in lockedIds(app)
        JSONObject().apply {
            put("t", if (priv) "" else c?.mediaMetadata?.title?.toString() ?: "")
            put("a", if (priv) "" else c?.mediaMetadata?.artist?.toString() ?: "")
            put("d", c?.duration?.coerceAtLeast(0) ?: 0)
            put("p", c?.currentPosition?.coerceAtLeast(0) ?: 0)
            put("pl", c?.isPlaying == true && !priv)
            put("pr", if (priv) 1 else 0)
            put("ts", System.currentTimeMillis())
        }
    }

    private suspend fun handleClient(app: App, socket: Socket) {
        runCatching {
            socket.tcpNoDelay = true
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val first = reader.readLine() ?: return
            when {
                first.startsWith("GET /audio") -> serveAudio(app, socket, first, reader)
                first.startsWith("HELLO") -> {
                    clients.add(socket)
                    // keep the socket open; broadcast loop writes state. Read (and drop) anything the guest sends.
                    while (scope?.isActive == true && !socket.isClosed) {
                        if (reader.readLine() == null) break
                    }
                }
                else -> socket.close()
            }
        }
        clients.remove(socket)
        runCatching { socket.close() }
    }

    /** Minimal HTTP file server with Range support for guests without the song. */
    private suspend fun serveAudio(app: App, socket: Socket, request: String, reader: BufferedReader) {
        val (uri, id) = withContext(Dispatchers.Main) {
            val c = app.playerConnection.controller.value
            (c?.currentMediaItem?.localConfiguration?.uri) to (c?.currentMediaItem?.mediaId?.toLongOrNull())
        }
        if (uri == null) { socket.close(); return }
        if (id != null && id in lockedIds(app)) { socket.close(); return }
        var rangeStart = 0L
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (line.lowercase().startsWith("range:")) {
                rangeStart = line.substringAfter("bytes=", "").substringBefore('-').trim().toLongOrNull() ?: 0L
            }
        }
        val resolver = app.contentResolver
        val size = runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
        val out = socket.getOutputStream()
        resolver.openInputStream(uri)?.use { input ->
            var skipped = 0L
            while (skipped < rangeStart) {
                val n = input.skip(rangeStart - skipped)
                if (n <= 0) break
                skipped += n
            }
            val header = buildString {
                if (rangeStart > 0 && size > 0) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Range: bytes $rangeStart-${size - 1}/$size\r\n")
                    append("Content-Length: ${size - rangeStart}\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                    if (size > 0) append("Content-Length: $size\r\n")
                }
                append("Content-Type: audio/mpeg\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n")
            }
            out.write(header.toByteArray())
            val buf = ByteArray(64 * 1024)
            while (scope?.isActive == true) {
                val n = runCatching { input.read(buf) }.getOrDefault(-1)
                if (n <= 0) break
                val ok = runCatching { out.write(buf, 0, n); out.flush() }.isSuccess
                if (!ok) break
            }
        }
        runCatching { socket.close() }
    }

    fun join(app: App, code: String, songsProvider: () -> List<Song>): Boolean {
        val target = ListenCode.decode(code) ?: run {
            _state.value = ListenUiState(role = 2, statusFa = "کد معتبر نیست؛ کد را از گوشی میزبان بگیرید.")
            return false
        }
        stop()
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        _state.value = ListenUiState(role = 2, code = code, statusFa = "در حال اتصال به میزبان…")
        s.launch { guestLoop(app, target.first, target.second, songsProvider) }
        return true
    }

    private suspend fun guestLoop(app: App, ip: String, port: Int, songsProvider: () -> List<Song>) {
        while (scope?.isActive == true) {
            try {
                Socket().use { socket ->
                    socket.connect(java.net.InetSocketAddress(ip, port), 5000)
                    socket.tcpNoDelay = true
                    socket.getOutputStream().write("HELLO\n".toByteArray())
                    socket.getOutputStream().flush()
                    _state.value = _state.value.copy(connected = true, statusFa = "متصل — هم‌گام با میزبان")
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    var lastTrack = ""
                    while (scope?.isActive == true) {
                        val line = reader.readLine() ?: break
                        val j = runCatching { JSONObject(line) }.getOrNull() ?: continue
                        syncGuest(app, ip, port, j, lastTrack, songsProvider)
                        val key = j.optString("t") + "|" + j.optString("a")
                        if (key != lastTrack) lastTrack = key
                    }
                }
            } catch (_: Exception) { /* fall through to reconnect */ }
            if (scope?.isActive != true) break
            _state.value = _state.value.copy(connected = false, statusFa = "اتصال قطع شد؛ تلاش دوباره…")
            delay(3000)
        }
    }

    private suspend fun syncGuest(
        app: App, ip: String, port: Int, j: JSONObject, lastTrack: String,
        songsProvider: () -> List<Song>,
    ) {
        val c = app.playerConnection.controller.value ?: return
        val title = j.optString("t")
        val artist = j.optString("a")
        val playing = j.optBoolean("pl")
        val priv = j.optInt("pr") == 1
        val pos = j.optLong("p")
        val ts = j.optLong("ts")
        val expected = (pos + if (playing) (System.currentTimeMillis() - ts).coerceIn(0, 5000) else 0)
        withContext(Dispatchers.Main) {
            if (priv) {
                c.pause()
                _state.value = _state.value.copy(trackTitle = "آهنگ خصوصی میزبان", statusFa = "آهنگ خصوصی میزبان — پخش مهمان متوقف شد")
                return@withContext
            }
            if (title.isBlank()) { c.pause(); return@withContext }
            val key = "$title|$artist"
            if (key != lastTrack || c.mediaItemCount == 0) {
                val norm = { s: String -> s.trim().lowercase() }
                val local = songsProvider().find { norm(it.title) == norm(title) && norm(it.artist) == norm(artist) }
                if (local != null) {
                    c.setMediaItem(
                        androidx.media3.common.MediaItem.Builder()
                            .setMediaId(local.id.toString()).setUri(local.contentUri)
                            .setMediaMetadata(
                                androidx.media3.common.MediaMetadata.Builder()
                                    .setTitle(local.title).setArtist(local.artist).build()
                            ).build(),
                        expected
                    )
                    _state.value = _state.value.copy(trackTitle = title, statusFa = "متصل — پخش از کتابخانه خودتان")
                } else {
                    c.setMediaItem(
                        androidx.media3.common.MediaItem.Builder()
                            .setMediaId("listen:$key").setUri("http://$ip:$port/audio")
                            .setMediaMetadata(
                                androidx.media3.common.MediaMetadata.Builder()
                                    .setTitle(title).setArtist(artist).build()
                            ).build(),
                        expected
                    )
                    _state.value = _state.value.copy(trackTitle = title, statusFa = "متصل — پخش زنده از میزبان")
                }
                c.prepare()
                if (playing) c.play() else c.pause()
            } else {
                val drift = kotlin.math.abs(c.currentPosition - expected)
                if (drift > 300 || forceResync) {
                    c.seekTo(expected.coerceAtLeast(0))
                    forceResync = false
                }
                if (playing && !c.isPlaying) c.play()
                if (!playing && c.isPlaying) c.pause()
            }
        }
    }

    fun resync() { forceResync = true }

    fun stop() {
        scope?.cancel()
        scope = null
        runCatching { server?.close() }
        server = null
        clients.forEach { runCatching { it.close() } }
        clients.clear()
        forceResync = false
        _state.value = ListenUiState()
    }
}

/** QR bitmap for the join link (scanned by any QR app opens Pezhvak). */
object QrGen {
    fun bitmap(content: String, sizePx: Int): android.graphics.Bitmap? = runCatching {
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
            content, com.google.zxing.BarcodeFormat.QR_CODE, sizePx, sizePx,
            mapOf(com.google.zxing.EncodeHintType.MARGIN to 1),
        )
        val bmp = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) for (y in 0 until sizePx) {
            bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
        bmp
    }.getOrNull()
}
