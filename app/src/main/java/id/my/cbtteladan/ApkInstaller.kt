package id.my.cbtteladan

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Unduh APK dari rilis GitHub di dalam aplikasi, periksa SHA-256 terhadap
 * SHA256SUMS.txt rilis yang sama, lalu serahkan ke PackageInstaller. Android
 * tetap meminta persetujuan siswa dan hanya menerima APK bertanda tangan sama.
 */
class ApkInstaller(private val context: Context) {

    class UpdateException(val code: String, message: String? = null) : Exception(message ?: code)

    private val maxApkBytes = 200L * 1024 * 1024
    private val maxRedirects = 5

    /** Blocking: panggil dari thread latar. Mengembalikan APK yang sudah terverifikasi. */
    fun download(version: String, onProgress: (Int) -> Unit): File {
        val name = SelfUpdate.assetName(version) ?: throw UpdateException("bad-version")

        val sums = SelfUpdate.parseSums(
            String(open(SelfUpdate.sumsUrl(version)) { it.readBytes(64 * 1024) }, Charsets.UTF_8),
        )
        val expected = sums[name] ?: throw UpdateException("not-in-sums")

        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, name)
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            open(SelfUpdate.assetUrl(version, name)) { conn ->
                val total = conn.contentLengthLong
                if (total > maxApkBytes) throw UpdateException("too-large")
                var received = 0L
                var lastPercent = -1
                file.outputStream().use { out ->
                    conn.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            received += n
                            if (received > maxApkBytes) throw UpdateException("too-large")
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
                if (total > 0 && received != total) throw UpdateException("download-failed", "Unduhan tidak lengkap")
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != expected) throw UpdateException("checksum-mismatch")
            return file
        } catch (e: Exception) {
            file.delete()
            throw if (e is UpdateException) e else UpdateException("download-failed", e.message)
        }
    }

    /** Buka koneksi ke alamat tepercaya; setiap alihan diperiksa ulang. */
    private fun <T> open(url: String, block: (HttpURLConnection) -> T): T {
        var current = url
        repeat(maxRedirects + 1) {
            if (!SelfUpdate.isTrustedUrl(current)) throw UpdateException("untrusted")
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            try {
                val status = conn.responseCode
                if (status in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw UpdateException("download-failed", "Alihan tanpa tujuan")
                    current = URL(URL(current), location).toString()
                    return@repeat
                }
                if (status != 200) throw UpdateException("download-failed", "HTTP $status")
                return block(conn)
            } finally {
                conn.disconnect()
            }
        }
        throw UpdateException("download-failed", "Terlalu banyak alihan")
    }

    private fun HttpURLConnection.readBytes(limit: Int): ByteArray {
        val bytes = inputStream.use { it.readBytes() }
        if (bytes.size > limit) throw UpdateException("sums-failed")
        return bytes
    }

    /**
     * Serahkan APK ke PackageInstaller. Layar konfirmasi sistem muncul lewat
     * [onNeedConfirm]; [onFailure] dipanggil bila pemasangan ditolak/gagal.
     */
    fun install(file: File, onNeedConfirm: (Intent) -> Unit, onFailure: (String) -> Unit) {
        val action = "${context.packageName}.INSTALL_RESULT"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val confirm = if (Build.VERSION.SDK_INT >= 33) {
                            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                        } else {
                            intent.getParcelableExtra(Intent.EXTRA_INTENT)
                        }
                        if (confirm != null) onNeedConfirm(confirm)
                    }
                    PackageInstaller.STATUS_SUCCESS -> unregister()
                    else -> {
                        unregister()
                        onFailure(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "install-failed")
                    }
                }
            }

            fun unregister() {
                try {
                    context.unregisterReceiver(this)
                } catch (e: IllegalArgumentException) {
                    // sudah dilepas
                }
            }
        }
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }

        try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("update.apk", 0, file.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(
                    context, id, Intent(action).setPackage(context.packageName), flags,
                )
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            try {
                context.unregisterReceiver(receiver)
            } catch (ignored: IllegalArgumentException) {
            }
            onFailure(e.message ?: "install-failed")
        }
    }
}
