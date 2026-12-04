package id.my.cbtteladan

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Alur kunci keluar. Bila ujian yang berlangsung mewajibkannya, siswa harus memasukkan
 * kunci dari pengawas sebelum aplikasi ditutup. Kunci diperiksa di server; tanpa koneksi
 * aplikasi tidak bisa ditutup (siswa bisa mencoba lagi setelah tersambung).
 */
class ExitKeyDialog(
    private val activity: Activity,
    private val api: ExamApi,
    private val onAllowed: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var lockCountdown: Runnable? = null

    /** Mulai dari pemeriksaan apakah kunci wajib. */
    fun begin() {
        api.get("/siswa/exit-key/required") { response ->
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                when (ExitKeyApi.parseRequired(response.status, response.body)) {
                    ExitKeyRequirement.NOT_REQUIRED -> onAllowed()
                    ExitKeyRequirement.REQUIRED -> showKeyDialog()
                    ExitKeyRequirement.ERROR -> showOfflineDialog()
                }
            }
        }
    }

    private fun showOfflineDialog() {
        AlertDialog.Builder(activity)
            .setTitle(R.string.exit_key_title)
            .setMessage(R.string.exit_key_offline)
            .setCancelable(false)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.exit_key_retry) { _, _ -> begin() }
            .show()
    }

    private fun showKeyDialog() {
        val density = activity.resources.displayMetrics.density
        val pad = (20 * density).toInt()

        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.AllCaps(), InputFilter.LengthFilter(MAX_KEY_LENGTH))
            setSingleLine()
            gravity = Gravity.CENTER
            textSize = 22f
            letterSpacing = 0.2f
            contentDescription = activity.getString(R.string.exit_key_title)
        }
        val status = TextView(activity).apply {
            gravity = Gravity.CENTER
            setTextColor(activity.getColor(R.color.danger))
            textSize = 13f
            setPadding(0, (8 * density).toInt(), 0, 0)
            visibility = View.INVISIBLE
            text = " "
        }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
            addView(status)
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.exit_key_title)
            .setMessage(R.string.exit_key_message)
            .setView(content)
            .setCancelable(false)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.exit_key_submit, null)
            .create()

        dialog.setOnDismissListener { cancelLockCountdown() }
        dialog.setOnShowListener {
            val submit = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

            fun showStatus(message: String) {
                status.text = message
                status.visibility = View.VISIBLE
            }

            fun setBusy(busy: Boolean) {
                input.isEnabled = !busy
                submit.isEnabled = !busy
            }

            fun startLock(seconds: Int) {
                cancelLockCountdown()
                setBusy(true)
                var left = seconds
                val tick = object : Runnable {
                    override fun run() {
                        if (left <= 0) {
                            status.visibility = View.INVISIBLE
                            setBusy(false)
                            input.requestFocus()
                            return
                        }
                        showStatus(activity.getString(R.string.exit_key_locked, left))
                        left -= 1
                        handler.postDelayed(this, 1000)
                    }
                }
                lockCountdown = tick
                tick.run()
            }

            submit.setOnClickListener {
                // Hanya huruf dan angka: kunci dibuat server dari karakter itu, dan ini menjaga isi JSON aman.
                val key = input.text.toString().filter { it.isLetterOrDigit() }.uppercase()
                if (key.isEmpty()) {
                    showStatus(activity.getString(R.string.exit_key_empty))
                    return@setOnClickListener
                }
                setBusy(true)
                showStatus(activity.getString(R.string.exit_key_checking))
                api.postJson("/siswa/exit-key/verify", "{\"key\":\"$key\"}") { response ->
                    activity.runOnUiThread {
                        if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        when (val result = ExitKeyApi.parseVerify(response.status, response.body)) {
                            ExitKeyResult.Ok -> {
                                dialog.dismiss()
                                onAllowed()
                            }
                            is ExitKeyResult.Wrong -> {
                                input.setText("")
                                setBusy(false)
                                showStatus(activity.getString(R.string.exit_key_wrong, result.remainingAttempts))
                            }
                            is ExitKeyResult.Locked -> {
                                input.setText("")
                                startLock(result.seconds)
                            }
                            ExitKeyResult.SessionExpired -> {
                                setBusy(false)
                                showStatus(activity.getString(R.string.exit_key_expired))
                            }
                            ExitKeyResult.Failed -> {
                                setBusy(false)
                                showStatus(
                                    activity.getString(
                                        if (response.status == 0) R.string.exit_key_no_connection else R.string.exit_key_failed,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            input.requestFocus()
        }
        dialog.show()
    }

    private fun cancelLockCountdown() {
        lockCountdown?.let { handler.removeCallbacks(it) }
        lockCountdown = null
    }

    private companion object {
        const val MAX_KEY_LENGTH = 12
    }
}
