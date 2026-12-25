package com.ruwano.launcher.data

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.ruwano.launcher.core.AiSites
import com.ruwano.launcher.core.DnsAddress
import com.ruwano.launcher.core.DnsDecision
import com.ruwano.launcher.core.DnsPacket
import com.ruwano.launcher.core.DnsQuestion
import com.ruwano.launcher.core.DnsRules
import com.ruwano.launcher.core.DohClient
import com.ruwano.launcher.core.DohConnection
import com.ruwano.launcher.core.DohDialer
import com.ruwano.launcher.core.IpUdp
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ResolverRetry
import com.ruwano.launcher.core.SharingApps
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ExecutorService
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * The DNS-VPN (brief 8.1). It works in the browsers and the chosen apps only ([FilterScope]); for every other app it
 * is not there. It routes only one fake DNS address through the tunnel, so every other packet
 * leaves the phone untouched. Each name lookup is checked against [DnsRules] and then asked of the disclosed
 * filtering resolver. Nothing is logged or stored: a query is read, answered and forgotten.
 */
class RuwanoVpnService : VpnService() {
    // Latin digits in every language (see LatinDigits). Only the resources: the base context stays Android's.
    private val latinDigits = com.ruwano.launcher.data.LatinDigitsContext.Cache()
    override fun getResources(): android.content.res.Resources = latinDigits.of(baseContext, super.getResources())

    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null

    /** Set on the main thread, read by the tunnel's reader and Android's network callbacks: always the current one. */
    @Volatile private var pool: ExecutorService? = null
    private val writeLock = Any()
    private var out: FileOutputStream? = null

    @Volatile private var running = false

    @Volatile private var revoked = false

    /** Which run of the tunnel is current: a reader of an earlier run ends even when a new run set [running] again. */
    @Volatile private var generation = 0

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** Reads the filter's apps, one read at a time. */
    private val scopeReader = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ruwano-filter-apps").apply { isDaemon = true } }

    /** The first tunnel waits for the list of its apps. Main thread only. */
    private var opening = false

    /** Counts every stop: a list of apps read for a filter that was stopped meanwhile is not used. */
    @Volatile private var stops = 0

    /** The apps the open tunnel works in; null when it works in every app. Main thread only. */
    private var scope: Set<String>? = null

    /** Apps installed since the last look: Android has to be given them again, also when the list reads the same. */
    private val installed = HashSet<String>()

    private val reviewScope = Runnable {
        val fresh = installed.toSet()
        installed.clear()
        readScope { next ->
            if (!running || (next == scope && (next == null || fresh.none { it in next }))) return@readScope
            val fd = establish(next)
            // Refused: the open tunnel goes on with the apps it has.
            if (fd == null) Log.w(TAG, "The filter's apps could not be changed") else swapTunnel(fd, next)
        }
    }

    override fun onCreate() {
        super.onCreate()
        live = this
    }

    /**
     * Turned off in Ruwano. Android keeps a VPN service bound while its tunnel is open, so stopService alone never
     * ended it: the filter went on filtering after it was turned off. Closing the tunnel ends the binding.
     */
    private fun stopFilter() {
        shutdown()
        FilterScope.forget(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** The tunnel ended without being turned off (Android closed it): say so, so nothing reads "running". */
    private fun endedByItself() {
        Log.w(TAG, "DNS filter tunnel ended by itself")
        shutdown()
        if (AppPrefsStore.prefs.value.dnsEnabled) FilterOffAlert.show(this)
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Started with startForegroundService: Android requires startForeground promptly, and a foreground
        // service is what keeps the filter alive once the launcher is in the background.
        starting = false
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == STOP_ACTION) {
            stopFilter()
            return START_NOT_STICKY
        }
        startTunnel()
        return START_STICKY
    }

    private fun goForeground(): Boolean {
        // The notice names the service only; whether filtering works is shown by the status ring, which
        // checks it (brief 7.5: never show Active without a real check).
        val ok = startForegroundNotice(this)
        if (!ok) VpnStatus.stopped()
        return ok
    }

    private fun startTunnel() {
        if (running || opening) return
        AppPrefsStore.init(this)
        // The list of the last time opens it at once, and what changed since is read right after. Read first, with every app's
        // name, it left the sites open for that long after a restart of the phone (council review, 2026-12-23).
        val last = FilterScope.atStart(this)
        if (last != null) {
            openTunnel(last)
            if (running) reviewScope.run()
            return
        }
        opening = true
        readScope { next ->
            opening = false
            if (!running) openTunnel(next)
        }
    }

    /** Reads the filter's apps off the main thread, then runs [then] on it, unless the filter was stopped meanwhile. */
    private fun readScope(then: (Set<String>?) -> Unit) {
        val asked = stops
        val app = applicationContext
        try {
            scopeReader.execute {
                // Not readable: every app is filtered, never fewer than the person chose.
                val next = runCatching { FilterScope.now(app) }
                    .onFailure { Log.w(TAG, "The filter's apps could not be read: " + it.javaClass.simpleName) }
                    .getOrNull()
                main.post { if (asked == stops) then(next) }
            }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            Log.d(TAG, "Filter ended; its apps are not read", e)
        }
    }

    /** Limits the tunnel to [apps]. An app that is not on the phone is passed over. */
    private fun Builder.onlyFor(apps: Set<String>?): Builder = apply {
        apps?.forEach { pkg ->
            try {
                addAllowedApplication(pkg)
            } catch (expected: android.content.pm.PackageManager.NameNotFoundException) {
                // Removed since it was chosen; it joins again when it is installed ([appsChanged]).
            }
        }
    }

    private fun establish(apps: Set<String>?): ParcelFileDescriptor? =
        try {
            Builder()
                .onlyFor(apps)
                .setSession("Ruwano")
                .addAddress(CLIENT_IP, 32)
                .addDnsServer(DNS_IP)
                .addRoute(DNS_IP, 32)
                // A browser set to an encrypted resolver by its address went around the filter, and the check that
                // lookups reach the filter could not see it. Those addresses now lead here too.
                .apply { DnsRules.PUBLIC_RESOLVERS_V4.forEach { runCatching { addRoute(it, 32) } } }
                .apply {
                    // IPv6 needs an address of its own on the tunnel; what arrives for these is dropped.
                    if (runCatching { addAddress(CLIENT_IP_V6, 128) }.isSuccess) {
                        DnsRules.PUBLIC_RESOLVERS_V6.forEach { runCatching { addRoute(it, 128) } }
                    }
                }
                // Since Android 10 a VPN counts as metered unless it says otherwise, and then the whole phone looked
                // metered even on Wi-Fi: no Wi-Fi-only updates or backups (council review of 0.6.12). This one only
                // answers name lookups, so it takes the meteredness of the network under it.
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setMetered(false) }
                .setBlocking(true)
                .establish()
        } catch (e: RuntimeException) {
            Log.e(TAG, "DNS filter tunnel could not be created", e)
            null
        }

    /**
     * The chosen apps changed: [fd] takes over from the open tunnel, which Android retires when the new one is
     * established. The filter never stops in between, and nothing reads "not running".
     */
    private fun swapTunnel(fd: ParcelFileDescriptor, apps: Set<String>?) {
        val old = tun
        val run = ++generation
        tun = fd
        scope = apps
        FilterScope.remember(this, apps)
        VpnStatus.appsChanged(FilterScope.hasApps(this, apps))
        synchronized(writeLock) {
            runCatching { out?.close() }
            out = FileOutputStream(fd.fileDescriptor)
        }
        runCatching { old?.close() }.onFailure { Log.w(TAG, "Closing the earlier tunnel failed", it) }
        reader = Thread({ readLoop(FileInputStream(fd.fileDescriptor), run) }, "ruwano-dns").also { it.start() }
        checkLookupsSoon()
    }

    private fun openTunnel(apps: Set<String>?) {
        doh.reopen()
        val fd = establish(apps)
        if (fd == null) {
            VpnStatus.stopped()
            // Consent taken back, or another VPN took the slot: said now, not at the next check up to 15 minutes later.
            if (AppPrefsStore.prefs.value.dnsEnabled) FilterOffAlert.show(this)
            stopSelf()
            return
        }
        tun = fd
        scope = apps
        FilterScope.remember(this, apps)
        out = FileOutputStream(fd.fileDescriptor)
        // Lookups wait on the network, not the processor. A page asks for dozens of names at once; with four
        // threads the last ones waited for the first. Not more threads than the connections the resolver
        // client keeps open (8): with 16, every burst opened encrypted connections that were closed again.
        // A bounded queue: a flood of lookups drops the oldest ones (apps ask again) instead of filling memory.
        // Threads idle for IDLE_THREAD_SECONDS end and come back with the next burst: the eight of them stayed all night.
        pool = java.util.concurrent.ThreadPoolExecutor(
            LOOKUP_THREADS,
            LOOKUP_THREADS,
            IDLE_THREAD_SECONDS,
            java.util.concurrent.TimeUnit.SECONDS,
            java.util.concurrent.ArrayBlockingQueue(LOOKUP_QUEUE),
            java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy(),
        ).apply { allowCoreThreadTimeOut(true) }
        running = true
        revoked = false
        val run = ++generation
        VpnStatus.started(FilterScope.hasApps(this, apps))
        resolverRetry.reset()
        FilterOffAlert.clear(this)
        ActivityStore.filterUp(this)
        // Again, now that the filter runs: the notice was built before the tunnel was up.
        startForegroundNotice(this)
        reader = Thread({ readLoop(FileInputStream(fd.fileDescriptor), run) }, "ruwano-dns").also { it.start() }
        pool?.execute { probeResolver() }
        watchNetwork()
        // The application only: a lambda that read applicationContext kept this service (and its resolver client) in a
        // static field after the service ended.
        val app = applicationContext
        VpnStatus.onLookupsChanged = { relabelProtectionNotice(app) }
        checkLookupsSoon()
    }

    /**
     * Once the tunnel is the phone's network: whether lookups reach the filter, so the notice and the gate do not wait
     * for the next 15-minute check. A short wait first: right away a lookup can still take the old network.
     */
    private fun checkLookupsSoon() {
        val app = applicationContext
        Thread({
            runCatching {
                Thread.sleep(FIRST_CHECK_DELAY_MS)
                if (running) VpnStatus.lookupsChecked(FilterCheck.lookupsReachFilter(app))
            }
        }, "ruwano-filter-check").apply { isDaemon = true }.start()
    }

    private fun readLoop(input: FileInputStream, run: Int) {
        val buf = ByteArray(32767)
        try {
            // Waits at most POLL_MS for a packet, so the loop sees `running` go false and ends: a read blocked
            // in the kernel was not always woken by closing the tunnel, which left one thread per restart.
            val waitFor = android.system.StructPollfd().apply {
                fd = input.fd
                events = android.system.OsConstants.POLLIN.toShort()
            }
            // A stop and a new start within one wait left the old reader polling the closed tunnel forever.
            while (running && run == generation) {
                val ready = try {
                    android.system.Os.poll(arrayOf(waitFor), POLL_MS)
                } catch (e: android.system.ErrnoException) {
                    if (e.errno == android.system.OsConstants.EINTR) continue
                    throw IOException(e)
                }
                if (ready <= 0 || !current(run)) continue
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val packet = buf.copyOf(n)
                try {
                    pool?.execute { handle(packet, n) }
                } catch (e: java.util.concurrent.RejectedExecutionException) {
                    // The pool shut down while stopping: this last packet is dropped on purpose.
                    Log.d(TAG, "Dropped a lookup while stopping", e)
                }
            }
        } catch (e: IOException) {
            // Expected when the tunnel is closed; anything else means the filter stopped on its own.
            if (current(run)) Log.w(TAG, "DNS filter read failed", e)
        }
        // Still meant to run, yet the loop ended: the tunnel is gone. The guard and the watcher start it again. A
        // reader of an earlier run ends quietly: the new run's tunnel is fine.
        if (current(run)) android.os.Handler(android.os.Looper.getMainLooper()).post { if (current(run)) endedByItself() }
    }

    private fun current(run: Int) = running && run == generation

    /** Runs on a pool thread: an exception escaping here would end the whole process, so none does. */
    private fun handle(packet: ByteArray, length: Int) {
        try {
            answer(packet, length)
        } catch (e: RuntimeException) {
            // Never log the name that was looked up (privacy); the error type is enough.
            Log.w(TAG, "Packet dropped: ${e.javaClass.simpleName}")
        }
    }

    private fun answer(packet: ByteArray, length: Int) {
        val udp = IpUdp.parse(packet, length) ?: return
        if (udp.dstPort != 53) return
        val query = packet.copyOfRange(udp.payloadOffset, udp.payloadOffset + udp.payloadLength)
        val q = DnsPacket.parseQuestion(query) ?: return
        val mode = LockEngineProvider.get(applicationContext).mode ?: Mode.Test
        val response = try {
            respond(query, q, mode)
        } catch (e: RuntimeException) {
            // Never log the name that was looked up (privacy); the error type is enough.
            Log.w(TAG, "Lookup failed: ${e.javaClass.simpleName}")
            DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
        }
        // An IPv4 packet holds at most 65,535 bytes; a longer answer (the resolver may send up to 64 KB) would
        // wrap the length fields. Such an answer is refused instead.
        val fits = if (response.size <= MAX_UDP_PAYLOAD) response else DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
        val reply = IpUdp.reply(udp, fits)
        synchronized(writeLock) {
            try {
                out?.write(reply)
            } catch (e: IOException) {
                if (running) Log.w(TAG, "Could not write a DNS reply", e)
            }
        }
    }

    private fun respond(query: ByteArray, q: DnsQuestion, mode: Mode): ByteArray = when (val d = DnsRules.decide(q.name, mode)) {
        DnsDecision.Closed -> {
            DnsPacket.refuse(query, q, DnsPacket.RCODE_NXDOMAIN)
        }
        DnsDecision.Allow ->
            if (closedByChoice(q.name)) {
                DnsPacket.refuse(query, q, DnsPacket.RCODE_NXDOMAIN)
            } else {
                forward(query, if (closedSomewhere(q.name)) LINK_TTL_SECONDS else MAX_TTL_SECONDS)
                    ?: DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
            }
        is DnsDecision.Rewrite -> rewrite(query, q, d.target)
        DnsDecision.Canary -> DnsPacket.answer(
            query,
            q,
            if (q.type == DnsPacket.TYPE_A) {
                listOf(DnsAddress(DnsPacket.TYPE_A, 0, DnsRules.canaryAddress(q.name, CanarySecret.get(applicationContext))))
            } else {
                emptyList()
            },
        )
    }

    /**
     * The sites of [SharingApps] (on by default) and of [AiSites] (opt-in), while the person keeps them closed, and of
     * [com.ruwano.launcher.core.LinkSites] while an app whose links are closed is in front.
     */
    private fun closedByChoice(name: String): Boolean {
        AppPrefsStore.init(applicationContext)
        val p = AppPrefsStore.prefs.value
        return (p.closeSharing && SharingApps.closes(name)) || (p.closeAi && AiSites.closes(name)) ||
            com.ruwano.launcher.core.LinkSites.closes(name, GuardState.linksClosedInFront) && inUse()
    }

    /**
     * Someone is looking at the app in front. With the phone locked the app stays the one in front, and the social apps lost
     * their sites, with their messages, until it was unlocked.
     */
    private fun inUse(): Boolean = getSystemService(android.os.PowerManager::class.java)?.isInteractive != false &&
        getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked != true

    /** [name] is closed in some app, though not in the one that asks now: that app must not get the answer from Android's memory. */
    private fun closedSomewhere(name: String): Boolean =
        AppPrefsStore.prefs.value.linksClosedIn.isNotEmpty() && com.ruwano.launcher.core.LinkSites.has(name)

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

    /**
     * Opens an encrypted connection to the resolver. The socket is protected, so it leaves by the phone's
     * own network and never loops back into this tunnel. The address is an IP address: reaching the resolver
     * needs no lookup. The certificate must be valid for the resolver's name.
     */
    private val dialer = DohDialer { address, timeoutMs ->
        val plain = Socket()
        try {
            plain.bind(null)
            if (!protect(plain)) throw IOException("socket could not be protected")
            plain.tcpNoDelay = true
            plain.connect(InetSocketAddress(InetAddress.getByName(address), HTTPS_PORT), timeoutMs)
            plain.soTimeout = timeoutMs
            val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, DnsRules.RESOLVER_HOST, HTTPS_PORT, true) as SSLSocket
            tls.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(DnsRules.RESOLVER_HOST, tls.session)) {
                throw IOException("certificate is not the resolver's")
            }
            TlsConnection(tls)
        } catch (e: IOException) {
            closeQuietly(plain)
            throw e
        } catch (e: RuntimeException) {
            closeQuietly(plain)
            throw IOException(e)
        }
    }

    private class TlsConnection(private val socket: SSLSocket) : DohConnection {
        override val input: java.io.InputStream = socket.inputStream
        override val output: java.io.OutputStream = socket.outputStream

        override fun readTimeout(ms: Int) {
            socket.soTimeout = ms
        }

        /**
         * Closing a TLS socket sends a last message to the resolver, and turning the filter off closes them on the main
         * thread: Android ended the whole app there with NetworkOnMainThreadException (owner, 2026-12-17). The close
         * moves to a short thread of its own, and no failure of it reaches the caller.
         */
        override fun close() {
            if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return closeNow()
            Thread(::closeNow, "doh-close").apply { isDaemon = true }.start()
        }

        private fun closeNow() {
            try {
                socket.close()
            } catch (expected: Exception) {
                // Nothing to do: it is being thrown away.
            }
        }
    }

    private fun closeQuietly(socket: Socket) {
        try {
            socket.close()
        } catch (expected: IOException) {
            // Nothing to do: it is being thrown away.
        }
    }

    private val resolverRetry = ResolverRetry { android.os.SystemClock.elapsedRealtime() }

    // A clock that keeps running while the phone sleeps: with System.nanoTime, cached answers outlived their time
    // by the hours of a night, and the first lookup in the morning used a dead connection (council review of 0.6.12).
    private val doh = DohClient(dialer, DnsRules.RESOLVER_ADDRESSES, DnsRules.RESOLVER_HOST, ::resolverAnswered) {
        android.os.SystemClock.elapsedRealtime()
    }

    /**
     * Asks the filtering resolver, encrypted (DNS over HTTPS). There is no plain fallback: when the resolver
     * cannot be reached the caller answers SERVFAIL.
     */
    private fun forward(query: ByteArray, ttlSeconds: Long = MAX_TTL_SECONDS, fresh: Boolean = false): ByteArray? =
        try {
            doh.resolve(query, fresh)?.let { DnsPacket.capTtl(it, ttlSeconds) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Lookup failed: ${e.javaClass.simpleName}")
            resolverAnswered(false)
            null
        }

    /** Told by the resolver's client after it really asked, never for a remembered answer. */
    private fun resolverAnswered(reached: Boolean) {
        // Logged once when the resolver becomes unreachable, not for every lookup while offline.
        if (!reached && VpnStatus.resolverReachable.value != false) Log.w(TAG, "Filtering resolver unreachable")
        VpnStatus.resolver(reached)
        if (reached) resolverRetry.reset()
    }

    private var networkWatch: android.net.ConnectivityManager.NetworkCallback? = null

    /**
     * A new network: the resolver's open connections are dropped at once (they waited out their time, and every lookup
     * failed for up to 15 seconds). Private DNS switched on or changed: the check that lookups reach the filter runs
     * now, not at the next 15-minute check. The resolver is asked again at once, so "cannot reach its service" does not
     * outlive the network it was true for.
     */
    private fun watchNetwork() {
        val cm = getSystemService(android.net.ConnectivityManager::class.java) ?: return
        // The networks under the tunnel (not the tunnel itself): Wi-Fi, mobile data.
        val request = android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            private var seen = false
            private var primary: android.net.Network? = null
            private var privateDns: String? = null

            /** The networks Android has found to reach the internet: one behind a sign-in page joins only after it. */
            private val validated = HashSet<android.net.Network>()

            /** Every network up now: a spare one takes over when the one in use goes, or its own loss went unseen. */
            private val up = LinkedHashSet<android.net.Network>()

            // Several networks can be up at once (mobile data kept beside Wi-Fi): only the one in use counts. A second
            // network coming up, or a spare one going away, kept dropping every open connection.
            override fun onAvailable(network: android.net.Network) {
                up += network
                if (primary != null) {
                    // A spare one can be the way out when the one in use does not reach the resolver.
                    askAgainIfUnreachable()
                    return
                }
                // The first call is the network already there when the filter started; any later one is a change.
                if (seen) moved() else askAgainIfUnreachable()
                seen = true
                primary = network
            }

            override fun onLost(network: android.net.Network) {
                up -= network
                validated -= network
                if (network != primary) return
                primary = up.firstOrNull()
                // Also when none is left: the check then says at once that the resolver is not reached.
                moved()
            }

            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                if (!caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    validated -= network
                } else if (validated.add(network)) {
                    askAgainIfUnreachable()
                }
            }

            private fun moved() {
                doh.networkChanged()
                resolverRetry.reset()
                onPool { probeResolver() }
            }

            private fun askAgainIfUnreachable() {
                if (VpnStatus.resolverReachable.value == false) onPool { probeResolver() }
            }

            override fun onLinkPropertiesChanged(network: android.net.Network, lp: android.net.LinkProperties) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
                val now = if (lp.isPrivateDnsActive) lp.privateDnsServerName ?: "on" else null
                if (now != privateDns) {
                    privateDns = now
                    onPool {
                        runCatching { VpnStatus.lookupsChecked(com.ruwano.launcher.data.FilterCheck.lookupsReachFilter(applicationContext)) }
                    }
                }
            }
        }
        runCatching { cm.registerNetworkCallback(request, cb) }.onSuccess { networkWatch = cb }
    }

    private fun unwatchNetwork() {
        val cb = networkWatch ?: return
        networkWatch = null
        runCatching { getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
    }

    /**
     * From a thread that is not the filter's own, such as Android's callbacks: a pool shut down by a stop at this moment
     * refuses the task, and an exception escaping there would end the whole app. The check is then simply not needed.
     */
    private fun onPool(check: () -> Unit) {
        try {
            pool?.execute(check)
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            Log.d(TAG, "Filter stopping; check skipped", e)
        }
    }

    private fun probeResolver() {
        forward(DnsPacket.query(0x5257, "cloudflare.com", DnsPacket.TYPE_A), fresh = true)
    }

    override fun onRevoke() {
        // Android calls this on a thread of its own, and tunnels are opened and changed on the main one. Stopped in the middle
        // of a change of its apps, the filter read "stopped" while the new tunnel stayed open with nobody answering in it:
        // those apps opened no site (code review, 2026-12-23).
        main.post {
            revoked = true
            shutdown()
            // Disconnected or forgotten in Android's VPN screens, or another VPN took over. Android lets every
            // person do that and no app can stop it. If the filter should be on, say that it is off; the guard
            // and the watcher bring it back within seconds when Android still allows it.
            if (AppPrefsStore.prefs.value.dnsEnabled) FilterOffAlert.show(this)
            super.onRevoke()
        }
    }

    override fun onDestroy() {
        if (live === this) live = null
        shutdown()
        main.removeCallbacks(reviewScope)
        scopeReader.shutdownNow()
        super.onDestroy()
    }

    /** From the service's thread and the tunnel's reader at once: one at a time (audit R18). */
    @Synchronized
    private fun shutdown() {
        running = false
        stops++
        opening = false
        unwatchNetwork()
        // Under the write lock: no reply is written while the stream closes.
        synchronized(writeLock) {
            try {
                out?.close()
            } catch (e: IOException) {
                Log.w(TAG, "Closing the output stream failed", e)
            }
            out = null
        }
        try {
            tun?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Closing the tunnel failed", e)
        }
        tun = null
        pool?.shutdownNow()
        pool = null
        doh.close()
        VpnStatus.stopped()
        refreshProtectionNotice(this)
    }

    internal companion object {
        /** The running service, in this process, for [stopRunning]. */
        @Volatile private var live: RuwanoVpnService? = null

        /** A start was asked and has not reached [onStartCommand] yet. */
        @Volatile var starting = false

        /** Asks the resolver again when it did not answer last, or was not asked yet, and the last try is long enough ago. */
        fun askResolverAgain() {
            val s = live ?: return
            if (s.running && VpnStatus.resolverReachable.value != true && s.resolverRetry.due()) s.onPool { s.probeResolver() }
        }

        /** Ends the filter's tunnel and the service. */
        fun stopRunning() {
            live?.stopFilter()
        }

        /**
         * The apps on the phone or the chosen ones changed: the filter looks again which apps it works in, and changes
         * only when that is different. [added] is an app that was just installed. A burst of changes is one look.
         */
        fun appsChanged(added: String? = null) {
            val s = live ?: return
            s.main.post {
                if (added != null) s.installed += added
                s.main.removeCallbacks(s.reviewScope)
                s.main.postDelayed(s.reviewScope, SCOPE_SETTLE_MS)
            }
        }

        private const val SCOPE_SETTLE_MS = 500L

        // Only how soon an idle loop notices it should stop; a packet wakes it at once. Fewer wake-ups when idle.
        private const val POLL_MS = 2_000

        /** How long after the tunnel starts the first check of where lookups go runs. */
        private const val FIRST_CHECK_DELAY_MS = 5_000L
        private const val CLIENT_IP = "10.111.222.1"

        /** Answers are kept by the phone at most this long, so a change of rules takes effect within minutes. */
        private const val MAX_TTL_SECONDS = 120L

        /** The same for a site that is closed in some apps and open in others: long enough for one page to load. */
        private const val LINK_TTL_SECONDS = 5L

        /** A private (ULA) address, only so IPv6 routes can be added to the tunnel. */
        private const val CLIENT_IP_V6 = "fd72:7577:616e::1"
        private const val DNS_IP = "10.111.222.2"
        private const val HTTPS_PORT = 443
        private const val LOOKUP_THREADS = 8
        private const val LOOKUP_QUEUE = 64

        /** How long a lookup thread with nothing to do waits for the next lookup before it ends. */
        private const val IDLE_THREAD_SECONDS = 30L

        /** 65,535 bytes of IPv4 packet less its 20-byte IP and 8-byte UDP headers. */
        private const val MAX_UDP_PAYLOAD = 65_535 - 28
    }
}
