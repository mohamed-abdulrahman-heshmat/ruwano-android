package com.ruwano.launcher.data

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.ruwano.launcher.core.DnsAddress
import com.ruwano.launcher.core.DnsDecision
import com.ruwano.launcher.core.DnsPacket
import com.ruwano.launcher.core.DnsQuestion
import com.ruwano.launcher.core.DnsRules
import com.ruwano.launcher.core.IpUdp
import com.ruwano.launcher.core.Mode
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The DNS-VPN (brief 8.1). It routes only one fake DNS address through the tunnel, so every other packet
 * leaves the phone untouched. Each name lookup is checked against [DnsRules] and then asked of the disclosed
 * filtering resolver. Nothing is logged or stored: a query is read, answered and forgotten.
 */
class RuwanoVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var pool: ExecutorService? = null
    private var out: FileOutputStream? = null

    @Volatile private var running = false
    @Volatile private var revoked = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startTunnel()
        return START_STICKY
    }

    private fun startTunnel() {
        if (running) return
        val fd = try {
            Builder()
                .setSession("Ruwano")
                .addAddress(CLIENT_IP, 32)
                .addDnsServer(DNS_IP)
                .addRoute(DNS_IP, 32)
                .setBlocking(true)
                .establish()
        } catch (e: Exception) {
            null
        }
        if (fd == null) {
            VpnStatus.stopped(revoked = false)
            stopSelf()
            return
        }
        tun = fd
        out = FileOutputStream(fd.fileDescriptor)
        pool = Executors.newFixedThreadPool(4)
        running = true
        VpnStatus.started()
        reader = Thread({ readLoop(FileInputStream(fd.fileDescriptor)) }, "ruwano-dns").also { it.start() }
        pool?.execute { probeResolver() }
    }

    private fun readLoop(input: FileInputStream) {
        val buf = ByteArray(32767)
        try {
            while (running) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val packet = buf.copyOf(n)
                try {
                    pool?.execute { handle(packet, n) }
                } catch (e: Exception) {
                    // Pool shut down while stopping.
                }
            }
        } catch (e: IOException) {
            // The tunnel was closed.
        }
    }

    private fun handle(packet: ByteArray, length: Int) {
        val udp = IpUdp.parse(packet, length) ?: return
        if (udp.dstPort != 53) return
        val query = packet.copyOfRange(udp.payloadOffset, udp.payloadOffset + udp.payloadLength)
        val q = DnsPacket.parseQuestion(query) ?: return
        val mode = LockEngineProvider.get(applicationContext).mode ?: Mode.SelfLock
        val response = try {
            respond(query, q, mode)
        } catch (e: Exception) {
            DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
        }
        val reply = IpUdp.reply(udp, response)
        synchronized(this) {
            try {
                out?.write(reply)
            } catch (e: IOException) {
                // Tunnel closed.
            }
        }
    }

    private fun respond(query: ByteArray, q: DnsQuestion, mode: Mode): ByteArray = when (val d = DnsRules.decide(q.name, mode)) {
        DnsDecision.Closed -> DnsPacket.refuse(query, q, DnsPacket.RCODE_NXDOMAIN)
        DnsDecision.Allow -> forward(query) ?: DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
        is DnsDecision.Rewrite -> rewrite(query, q, d.target)
    }

    private fun rewrite(query: ByteArray, q: DnsQuestion, target: String): ByteArray {
        // Only address lookups are rewritten; other types (for example HTTPS records) get an empty answer.
        if (q.type != DnsPacket.TYPE_A && q.type != DnsPacket.TYPE_AAAA) return DnsPacket.answer(query, q, emptyList())
        val upstream = forward(DnsPacket.query(DnsPacket.id(query), target, q.type))
            ?: return DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
        val addresses: List<DnsAddress> = DnsPacket.addresses(upstream).filter { it.type == q.type }
        return if (addresses.isEmpty() && q.type == DnsPacket.TYPE_A) {
            DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
        } else {
            DnsPacket.answer(query, q, addresses)
        }
    }

    /** Ask the filtering resolver. The socket is protected so it bypasses this tunnel. */
    private fun forward(query: ByteArray): ByteArray? {
        for (server in listOf(DnsRules.RESOLVER_PRIMARY, DnsRules.RESOLVER_SECONDARY)) {
            try {
                DatagramSocket().use { socket ->
                    if (!protect(socket)) return@use
                    socket.soTimeout = 3000
                    socket.connect(InetAddress.getByName(server), 53)
                    socket.send(DatagramPacket(query, query.size))
                    val buf = ByteArray(4096)
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    VpnStatus.resolver(true)
                    return buf.copyOf(resp.length)
                }
            } catch (e: IOException) {
                // Try the next resolver.
            }
        }
        VpnStatus.resolver(false)
        return null
    }

    private fun probeResolver() {
        forward(DnsPacket.query(0x5257, "cloudflare.com", DnsPacket.TYPE_A))
    }

    override fun onRevoke() {
        revoked = true
        shutdown()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        running = false
        try {
            tun?.close()
        } catch (e: IOException) {
            // Already closed.
        }
        tun = null
        pool?.shutdownNow()
        pool = null
        VpnStatus.stopped(revoked)
    }

    private companion object {
        const val CLIENT_IP = "10.111.222.1"
        const val DNS_IP = "10.111.222.2"
    }
}
