package id.my.cbtteladan

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest

class ReleaseDownloaderTest {
    private lateinit var server: MiniServer
    private lateinit var base: String
    private lateinit var dir: File
    private val apk = ByteArray(300_000) { (it * 31).toByte() }
    private var sums = ""

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** Server HTTP minimal (ServerSocket) agar tes tidak bergantung pada com.sun.net.httpserver. */
    private class MiniServer(private val routes: () -> Map<String, Pair<Int, ByteArray>>, private val redirects: Map<String, String>) {
        val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val thread = Thread {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    Thread {
                        client.use { c ->
                            val reader = c.getInputStream().bufferedReader()
                            val path = reader.readLine().split(" ")[1]
                            while (reader.readLine().orEmpty().isNotEmpty()) { /* lewati header */ }
                            val out = c.getOutputStream()
                            val location = redirects[path]
                            if (location != null) {
                                out.write("HTTP/1.1 302 Found\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            } else {
                                val body = routes()[path]?.second
                                if (body == null) {
                                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                } else {
                                    out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                                    out.write(body)
                                }
                            }
                            out.flush()
                        }
                    }.start()
                } catch (e: java.io.IOException) {
                    return@Thread
                }
            }
        }.apply { isDaemon = true; start() }
    }

    @Before
    fun start() {
        sums = "${sha(apk)}  CBT-Teladan-5.2.1.apk\n"
        server = MiniServer(
            routes = { mapOf("/cdn/apk" to (200 to apk), "/cdn/sums" to (200 to sums.toByteArray())) },
            // Seperti GitHub: alamat rilis mengalihkan ke CDN
            redirects = mapOf(
                "/rel/CBT-Teladan-5.2.1.apk" to "/cdn/apk",
                "/rel/SHA256SUMS.txt" to "/cdn/sums",
                "/evil/SHA256SUMS.txt" to "http://localhost:1/x",
            ),
        )
        base = "http://127.0.0.1:${server.socket.localPort}"
        dir = Files.createTempDirectory("rd").toFile()
    }

    @After
    fun stop() { server.socket.close(); dir.deleteRecursively() }

    private fun downloader(sumsPath: String = "/rel/SHA256SUMS.txt") = ReleaseDownloader(
        isTrusted = { it.startsWith("http://127.0.0.1") },
        assetUrl = { _, name -> "$base/rel/$name" },
        sumsUrl = { base + sumsPath },
    )

    @Test
    fun `mengikuti alihan, memeriksa checksum, dan melaporkan kemajuan`() {
        val progress = mutableListOf<Int>()
        val file = downloader().download("5.2.1", dir) { progress.add(it) }
        assertTrue(file.readBytes().contentEquals(apk))
        assertEquals(100, progress.last())
    }

    @Test
    fun `checksum salah menghapus berkas dan gagal`() {
        sums = "${"0".repeat(64)}  CBT-Teladan-5.2.1.apk\n"
        try { downloader().download("5.2.1", dir) {}; fail() } catch (e: ReleaseDownloader.DownloadException) {
            assertEquals("checksum-mismatch", e.code)
        }
        assertFalse(File(dir, "CBT-Teladan-5.2.1.apk").exists())
    }

    @Test
    fun `berkas tidak ada di daftar checksum ditolak`() {
        sums = "${sha(apk)}  lain.apk\n"
        try { downloader().download("5.2.1", dir) {}; fail() } catch (e: ReleaseDownloader.DownloadException) {
            assertEquals("not-in-sums", e.code)
        }
    }

    @Test
    fun `alihan ke host tidak tepercaya ditolak`() {
        try { downloader("/evil/SHA256SUMS.txt").download("5.2.1", dir) {}; fail() } catch (e: ReleaseDownloader.DownloadException) {
            assertEquals("untrusted", e.code)
        }
    }

    @Test
    fun `versi tidak valid ditolak`() {
        try { downloader().download("../x", dir) {}; fail() } catch (e: ReleaseDownloader.DownloadException) {
            assertEquals("bad-version", e.code)
        }
    }
}
