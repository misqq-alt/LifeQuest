package ru.afe.lifequest

import kotlinx.coroutines.flow.MutableStateFlow
import java.io.*
import java.net.*
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// Only public battle attributes cross the network. Never send the journal or plans.
internal data class PlayerCard(val id: String, val name: String, val hero: Int, val stats: List<Int>) {
    init {
        require(id.matches(Regex("[A-F0-9]{8}")))
        require(name.isNotBlank() && name.length <= 18 && name.none { it.isISOControl() })
        require(hero in heroesById && stats.size == 4 && stats.all { it in 0..10_000_000 })
    }
    val progress get() = Progress(stats.mapIndexed { i, xp -> Entry("", i, xp, 0) })
    fun write(out: DataOutputStream) {
        out.writeUTF(id)
        out.writeUTF(name)
        out.writeInt(hero)
        for (xp in stats) out.writeInt(xp)
        out.flush()
    }

    companion object {
        fun read(input: DataInputStream) =
            PlayerCard(input.readUTF(), input.readUTF(), input.readInt(), List(4) { input.readInt() })
    }
}

internal fun lanAddress(raw: String): InetAddress? {
    val parts = raw.trim().split(".")
    if (parts.size != 4 || parts.any { p -> p.length !in 1..3 || p.any { it !in '0'..'9' } || p.toInt() !in 0..255 }) return null
    return InetAddress.getByAddress(ByteArray(4) { parts[it].toInt().toByte() })
        .takeIf { it.isSiteLocalAddress }
}

internal fun lanAddresses(): List<String> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .sortedByDescending { it.name.startsWith("wlan") }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is Inet4Address && it.isSiteLocalAddress }.mapNotNull { it.hostAddress }
}.getOrDefault(emptyList())

internal data class RoomStatus(
    val addresses: List<String> = emptyList(),
    val listening: Boolean = false,
    val peer: PlayerCard? = null,
    val address: String = "",
    val error: String? = null
)

// TCP is used only while a private room is open. Latest snapshots can replace older
// ones, but controls from the guest are ordered and never merged with movement.
internal class PartyLink(
    val self: PlayerCard,
    private val address: InetAddress? = null,
    val pin: String = (100000 + SecureRandom().nextInt(900000)).toString(),
    private val expectedId: String? = null,
    private val port: Int = ROOM_PORT
) : Closeable {
    val guest = address != null
    val status = MutableStateFlow(RoomStatus())
    private val incoming = ArrayBlockingQueue<ByteArray>(if (guest) 1 else 120)
    private val outgoing = ArrayBlockingQueue<ByteArray>(if (guest) 120 else 1)
    @Volatile private var closed = false
    @Volatile private var listener: ServerSocket? = null
    @Volatile private var client: Socket? = null

    fun start() {
        thread(isDaemon = true, name = "LQ-room") {
            try {
                if (guest) {
                    Socket().use { socket ->
                        client = socket
                        if (closed) return@thread
                        socket.connect(InetSocketAddress(address, port), 5500)
                        talk(socket)
                    }
                } else ServerSocket().use { server ->
                    listener = server
                    if (closed) return@thread
                    server.reuseAddress = true
                    server.bind(InetSocketAddress("0.0.0.0", port), 2)
                    status.value = RoomStatus(lanAddresses(), true)
                    while (!closed) {
                        val socket = server.accept()
                        client = socket
                        socket.use {
                            if (closed) return@thread
                            if (it.inetAddress.isSiteLocalAddress || it.inetAddress.isLoopbackAddress) {
                                try {
                                    talk(it)
                                } catch (e: Exception) {
                                    // An incorrect code or an aborted handshake does not close the room.
                                    if (status.value.peer != null) throw e
                                    Thread.sleep(250)
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (!closed) fail(when {
                    status.value.peer != null -> "Напарник вышел или пропала связь. Пройденные этажи сохранены."
                    e is RoomError -> e.message.orEmpty()
                    guest -> "Не удалось войти. Проверь адрес, Wi-Fi и открытую комнату на другом телефоне."
                    else -> "Не удалось открыть комнату. Проверь сеть и попробуй ещё раз."
                })
            }
        }
    }

    private fun talk(socket: Socket) {
        socket.tcpNoDelay = true
        socket.soTimeout = 5000
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
        val protocol = 0x4c510117
        val peer = if (guest) {
            out.writeInt(protocol)
            out.writeUTF(pin)
            out.flush()
            if (input.readInt() != protocol) throw RoomError("Проверь код комнаты и версию игры.")
            val card = PlayerCard.read(input)
            if (expectedId != null && expectedId != card.id) throw RoomError("Здесь другая комната. Уточни адрес у друга.")
            self.write(out)
            card
        } else {
            if (input.readInt() != protocol || input.readUTF() != pin) {
                out.writeInt(0)
                out.flush()
                throw IOException()
            }
            out.writeInt(protocol)
            self.write(out)
            PlayerCard.read(input)
        }
        require(peer.id != self.id)
        listener?.close()
        if (closed) return
        status.value = RoomStatus(peer = peer, address = socket.inetAddress.hostAddress.orEmpty())
        socket.soTimeout = 10000
        val writer = thread(isDaemon = true, name = "LQ-send") {
            try {
                while (!closed) {
                    val packet = outgoing.poll(1300, TimeUnit.MILLISECONDS)
                    out.writeInt(packet?.size ?: 0)
                    if (packet != null) out.write(packet)
                    out.flush()
                }
            } catch (_: InterruptedException) {
                // Reader owns shutdown.
            } catch (_: IOException) {
                runCatching { socket.close() }
            }
        }
        try {
            while (!closed) {
                val n = input.readInt()
                require(n in 0..(if (guest) 256 * 1024 else 32))
                if (n == 0) continue
                val packet = ByteArray(n)
                input.readFully(packet)
                if (!incoming.offer(packet)) {
                    if (!guest) throw IOException()
                    incoming.poll()
                    incoming.offer(packet)
                }
            }
        } finally {
            writer.interrupt()
        }
    }

    fun receive(): ByteArray? = incoming.poll()

    fun send(bytes: ByteArray) {
        if (closed || outgoing.offer(bytes)) return
        if (guest) fail("Связь с ведущим потеряна.") else {
            outgoing.poll()
            outgoing.offer(bytes)
        }
    }

    fun fail(message: String) {
        status.value = RoomStatus(error = message)
        close()
    }

    override fun close() {
        closed = true
        runCatching { listener?.close() }
        runCatching { client?.close() }
    }

    private class RoomError(message: String) : IOException(message)
}
