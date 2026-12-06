package id.my.cbtteladan

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest

class ReleaseDownloaderTest {
    private lateinit var server: HttpServer
    private lateinit var base: String
    private lateinit var dir: File
    private val apk = ByteArray(300_000) { (it * 31).toByte() }
    private var sums = ""

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        base = "http://127.0.0.1:${server.address.port}"
        // Seperti GitHub: alamat rilis mengalihkan ke CDN
        server.createContext("/rel/CBT-Teladan-5.2.1.apk") { ex ->
            ex.responseHeaders.add("Location", "/cdn/apk"); ex.sendResponseHeaders(302, -1); ex.close()
        }
        server.createContext("/cdn/apk") { ex ->
            ex.sendResponseHeaders(200, apk.size.toLong()); ex.responseBody.use { it.write(apk) }
        }
        server.createContext("/rel/SHA256SUMS.txt") { ex ->
            ex.responseHeaders.add("Location", "/cdn/sums"); ex.sendResponseHeaders(302, -1); ex.close()
        }
        server.createContext("/cdn/sums") { ex ->
            val b = sums.toByteArray(); ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.createContext("/evil/SHA256SUMS.txt") { ex ->
            ex.responseHeaders.add("Location", "http://localhost:1/x"); ex.sendResponseHeaders(302, -1); ex.close()
        }
        server.start()
        dir = Files.createTempDirectory("rd").toFile()
        sums = "${sha(apk)}  CBT-Teladan-5.2.1.apk\n"
    }

    @After
    fun stop() { server.stop(0); dir.deleteRecursively() }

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
