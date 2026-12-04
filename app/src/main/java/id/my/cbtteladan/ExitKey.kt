package id.my.cbtteladan

/** Apakah siswa wajib memasukkan kunci untuk keluar sekarang. */
enum class ExitKeyRequirement { NOT_REQUIRED, REQUIRED, ERROR }

/** Hasil pemeriksaan kunci yang dimasukkan siswa. */
sealed class ExitKeyResult {
    object Ok : ExitKeyResult()
    data class Wrong(val remainingAttempts: Int) : ExitKeyResult()
    data class Locked(val seconds: Int) : ExitKeyResult()
    object SessionExpired : ExitKeyResult()
    object Failed : ExitKeyResult()
}

/**
 * Menerjemahkan balasan server untuk kunci keluar (GET /siswa/exit-key/required dan
 * POST /siswa/exit-key/verify). Kunci diperiksa di server; aplikasi tidak menyimpannya.
 * Status 0 berarti tidak ada koneksi.
 */
object ExitKeyApi {

    private val requiredTrue = Regex("\"required\"\\s*:\\s*true")
    private val requiredFalse = Regex("\"required\"\\s*:\\s*false")
    private val okTrue = Regex("\"ok\"\\s*:\\s*true")
    private val remaining = Regex("\"remaining_attempts\"\\s*:\\s*(\\d+)")
    private val locked = Regex("\"locked_seconds\"\\s*:\\s*(\\d+)")

    const val DEFAULT_LOCK_SECONDS = 60

    /** 401/403/419: belum login atau bukan siswa, jadi tidak ada ujian yang perlu dijaga. */
    fun parseRequired(status: Int, body: String): ExitKeyRequirement = when {
        status == 401 || status == 403 || status == 419 -> ExitKeyRequirement.NOT_REQUIRED
        status !in 200..299 -> ExitKeyRequirement.ERROR
        requiredTrue.containsMatchIn(body) -> ExitKeyRequirement.REQUIRED
        requiredFalse.containsMatchIn(body) -> ExitKeyRequirement.NOT_REQUIRED
        else -> ExitKeyRequirement.ERROR
    }

    fun parseVerify(status: Int, body: String): ExitKeyResult = when {
        status in 200..299 && okTrue.containsMatchIn(body) -> ExitKeyResult.Ok
        status == 429 -> ExitKeyResult.Locked(
            locked.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: DEFAULT_LOCK_SECONDS,
        )
        status == 422 -> ExitKeyResult.Wrong(remaining.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 0)
        status == 419 -> ExitKeyResult.SessionExpired
        else -> ExitKeyResult.Failed
    }
}
