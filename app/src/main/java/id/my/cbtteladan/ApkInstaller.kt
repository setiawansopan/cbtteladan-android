package id.my.cbtteladan

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File

/**
 * Unduh APK dari rilis GitHub di dalam aplikasi, periksa SHA-256 terhadap
 * SHA256SUMS.txt rilis yang sama, lalu serahkan ke PackageInstaller. Android
 * tetap meminta persetujuan siswa dan hanya menerima APK bertanda tangan sama.
 */
class ApkInstaller(private val context: Context) {

    class UpdateException(val code: String, message: String? = null) : Exception(message ?: code)

    /** Blocking: panggil dari thread latar. Mengembalikan APK yang sudah terverifikasi. */
    fun download(version: String, onProgress: (Int) -> Unit): File {
        try {
            return ReleaseDownloader().download(version, File(context.cacheDir, "updates"), onProgress)
        } catch (e: ReleaseDownloader.DownloadException) {
            throw UpdateException(e.code, e.message)
        }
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
