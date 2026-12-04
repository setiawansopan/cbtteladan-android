package id.my.cbtteladan

import kotlin.math.abs
import kotlin.math.floor

/**
 * Satu wajah dari detektor, sudah berupa angka murni (tanpa tipe Android) supaya
 * aturan di bawah bisa diuji di JVM.
 */
data class FaceInfo(
    val widthPx: Int,
    /** Peluang mata kiri terbuka (0..1); null bila detektor tidak tahu. */
    val leftEyeOpen: Float?,
    val rightEyeOpen: Float?,
    /** Putaran kepala kiri-kanan dalam derajat; 0 = menghadap lurus. */
    val yawDegrees: Float,
)

/** Ringkasan satu gambar. */
data class FrameResult(val faceCount: Int, val eyesClosed: Boolean, val turned: Boolean)

/**
 * Aturan analisis kamera, sama dengan aplikasi desktop (camera-analysis.js).
 * Gambar tidak pernah disimpan atau dikirim; hanya satu temuan (atau tidak ada)
 * yang dilaporkan, dan hanya bila gambar berturut-turut sepakat.
 */
object CameraAnalysis {

    /** Jenis temuan; nilainya sama dengan jenis pelanggaran di server. */
    const val SLEEP = "cam_sleep"
    const val NOT_FOCUSED = "cam_not_focused"
    const val MULTIPLE_FACES = "cam_multiple_faces"
    const val NO_FACE = "cam_no_face"

    /** Lebar wajah minimal (rasio terhadap lebar gambar) agar dihitung sebagai peserta. */
    const val MIN_FACE_RATIO = 0.12f

    /** Kedua mata di bawah peluang ini dianggap tertutup. */
    const val EYE_CLOSED_PROBABILITY = 0.3f

    /** Putaran kepala di atas ini (derajat) dianggap tidak menghadap layar. */
    const val TURN_DEGREES = 35f

    /** Jeda antar pengecekan: acak 1 sampai 5 menit. */
    const val MIN_DELAY_MS = 60_000L
    const val MAX_DELAY_MS = 300_000L

    /** Batas waktu analisis per gambar (ms) untuk perangkat lambat. */
    const val SLOW_FRAME_MS = 1_200L
    const val TOO_SLOW_FRAME_MS = 3_000L

    fun classify(imageWidth: Int, faces: List<FaceInfo>): FrameResult {
        val minWidth = imageWidth * MIN_FACE_RATIO
        val counted = faces.filter { it.widthPx >= minWidth }
        if (counted.isEmpty()) return FrameResult(0, eyesClosed = false, turned = false)

        val main = counted.maxByOrNull { it.widthPx }!!
        val left = main.leftEyeOpen
        val right = main.rightEyeOpen
        val closed = left != null && right != null &&
            left < EYE_CLOSED_PROBABILITY && right < EYE_CLOSED_PROBABILITY
        return FrameResult(counted.size, eyesClosed = closed, turned = abs(main.yawDegrees) > TURN_DEGREES)
    }

    /**
     * Putuskan temuan dari beberapa gambar berturut-turut. Satu gambar tidak pernah
     * cukup (kedipan, kepala menunduk sebentar): minimal 2 gambar sepakat.
     */
    fun decide(frames: List<FrameResult>): String? {
        val n = frames.size
        if (n < 2) return null
        val need = if (n == 2) 2 else Math.ceil(n * 2 / 3.0).toInt()

        fun count(predicate: (FrameResult) -> Boolean) = frames.count(predicate)

        return when {
            count { it.faceCount >= 2 } >= need -> MULTIPLE_FACES
            count { it.faceCount == 0 } >= need -> NO_FACE
            count { it.faceCount >= 1 && it.eyesClosed } >= need -> SLEEP
            count { it.faceCount >= 1 && it.turned } >= need -> NOT_FOCUSED
            else -> null
        }
    }

    /** Jeda acak sampai pengecekan berikutnya; [random] di rentang [0, 1). */
    fun nextDelayMs(random: Double): Long =
        MIN_DELAY_MS + floor(random * (MAX_DELAY_MS - MIN_DELAY_MS + 1)).toLong()

    /**
     * Jumlah gambar per pengecekan menurut kecepatan perangkat: 3 normal, 2 bila lambat,
     * 0 (nonaktif) bila terlalu lambat sehingga ujian tidak terganggu.
     */
    fun framesForSpeed(msPerFrame: Long?): Int = when {
        msPerFrame == null -> 3
        msPerFrame >= TOO_SLOW_FRAME_MS -> 0
        msPerFrame >= SLOW_FRAME_MS -> 2
        else -> 3
    }
}
