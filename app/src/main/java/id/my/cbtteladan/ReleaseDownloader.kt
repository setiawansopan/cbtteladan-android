package id.my.cbtteladan

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Unduh APK + SHA256SUMS.txt dari rilis GitHub dan periksa SHA-256 (murni JVM,
 * tanpa kelas Android, supaya bisa diuji). Alihan diikuti manual agar tiap
 * lompatan diperiksa terhadap [isTrusted].
 */
class ReleaseDownloader(
    private val isTrusted: (String) -> Boolean = SelfUpdate::isTrustedUrl,
    private val assetUrl: (String, String) -> String = SelfUpdate::assetUrl,
    private val sumsUrl: (String) -> String = SelfUpdate::sumsUrl,
    private val maxApkBytes: Long = 200L * 1024 * 1024,
) {
    class DownloadException(val code: String, message: String? = null) : Exception(message ?: code)

    private val maxRedirects = 5

    fun download(version: String, dir: File, onProgress: (Int) -> Unit): File {
        val name = SelfUpdate.assetName(version) ?: throw DownloadException("bad-version")

        val sumsText = try {
            open(sumsUrl(version)) { conn ->
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.size > 64 * 1024) throw DownloadException("sums-failed")
                String(bytes, Charsets.UTF_8)
            }
        } catch (e: DownloadException) {
            throw if (e.code == "untrusted") e else DownloadException("sums-failed", e.message)
        } catch (e: Exception) {
            throw DownloadException("sums-failed", e.message)
        }
        val expected = SelfUpdate.parseSums(sumsText)[name] ?: throw DownloadException("not-in-sums")

        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, name)
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            open(assetUrl(version, name)) { conn ->
                val total = conn.contentLengthLong
                if (total > maxApkBytes) throw DownloadException("too-large")
                var received = 0L
                var lastPercent = -1
                file.outputStream().use { out ->
                    conn.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            received += n
                            if (received > maxApkBytes) throw DownloadException("too-large")
                            digest.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                            if (total > 0) {
                                val percent = (received * 100 / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                if (total > 0 && received != total) throw DownloadException("download-failed", "Unduhan tidak lengkap")
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != expected) throw DownloadException("checksum-mismatch")
            return file
        } catch (e: Exception) {
            file.delete()
            throw if (e is DownloadException) e else DownloadException("download-failed", e.message)
        }
    }

    /** Buka koneksi ke alamat tepercaya; setiap alihan diperiksa ulang. */
    private fun <T> open(url: String, block: (HttpURLConnection) -> T): T {
        var current = url
        for (hop in 0..maxRedirects) {
            if (!isTrusted(current)) throw DownloadException("untrusted")
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            try {
                val status = conn.responseCode
                if (status in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw DownloadException("download-failed", "Alihan tanpa tujuan")
                    current = URL(URL(current), location).toString()
                    continue
                }
                if (status != 200) throw DownloadException("download-failed", "HTTP $status")
                return block(conn)
            } finally {
                conn.disconnect()
            }
        }
        throw DownloadException("download-failed", "Terlalu banyak alihan")
    }
}
