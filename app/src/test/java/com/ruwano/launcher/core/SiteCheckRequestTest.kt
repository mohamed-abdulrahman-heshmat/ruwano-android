package com.ruwano.launcher.core

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SiteCheckRequestTest {
    @Test fun theOnlineCheckSendsAFixedUserAgentAndNothingAboutThePhone() {
        val seen = HashMap<String, String>()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val serving = thread {
            server.accept().use { socket ->
                val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                reader.readLine()
                while (true) {
                    val line = reader.readLine()
                    if (line.isNullOrEmpty()) break
                    seen[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':').trim()
                }
                socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            }
        }
        try {
            val c = URL("http://127.0.0.1:${server.localPort}/api/checkHost?hostnames[]=example.com").openConnection() as HttpURLConnection
            SiteCheckRequest.HEADERS.forEach { (name, value) -> c.setRequestProperty(name, value) }
            assertEquals(200, c.responseCode)
            c.disconnect()
            serving.join(5000)
        } finally {
            server.close()
        }
        assertEquals("Ruwano", seen["user-agent"])
        assertEquals("application/json", seen["accept"])
        // Only what every HTTP request carries, plus the two fixed headers.
        assertEquals(setOf("user-agent", "accept", "host", "connection"), seen.keys)
        assertFalse(seen.values.any { it.contains("Android", ignoreCase = true) || it.contains("Java", ignoreCase = true) })
    }
}
