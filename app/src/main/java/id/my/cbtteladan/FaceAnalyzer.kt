package id.my.cbtteladan

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/**
 * Deteksi wajah di perangkat dengan ML Kit (model sudah ada di dalam aplikasi, tanpa
 * mengunduh dan tanpa mengirim apa pun). Gambar hanya diproses di memori lalu dibuang.
 *
 * Orientasi gambar dari preview tidak dijamin tegak di semua perangkat. Bila tidak ada
 * wajah pada rotasi yang dipakai, dicoba rotasi lain dan rotasi yang berhasil diingat,
 * supaya gambar miring tidak salah dibaca sebagai "wajah tidak ada".
 */
class FaceAnalyzer {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build(),
    )

    /** Rotasi (derajat) yang terakhir menemukan wajah. */
    private var goodRotation = 0

    /**
     * Analisis satu gambar. [onResult] dipanggil di thread utama; null bila detektor gagal
     * (tidak ada data), sehingga tidak dilaporkan sebagai temuan.
     */
    fun analyze(bitmap: Bitmap, onResult: (FrameResult?) -> Unit) {
        val rotations = listOf(goodRotation) + ROTATIONS.filter { it != goodRotation }
        tryRotation(bitmap, rotations, 0, anyFailure = false, onResult = onResult)
    }

    private fun tryRotation(
        bitmap: Bitmap,
        rotations: List<Int>,
        index: Int,
        anyFailure: Boolean,
        onResult: (FrameResult?) -> Unit,
    ) {
        if (index >= rotations.size) {
            // Tidak ada wajah di rotasi mana pun: wajah memang tidak ada, kecuali detektor gagal
            onResult(if (anyFailure) null else FrameResult(0, eyesClosed = false, turned = false))
            return
        }
        val rotation = rotations[index]
        detector.process(InputImage.fromBitmap(bitmap, rotation))
            .addOnSuccessListener { faces ->
                if (faces.isEmpty()) {
                    tryRotation(bitmap, rotations, index + 1, anyFailure, onResult)
                } else {
                    goodRotation = rotation
                    val uprightWidth = if (rotation % 180 == 0) bitmap.width else bitmap.height
                    onResult(
                        CameraAnalysis.classify(
                            uprightWidth,
                            faces.map { face ->
                                FaceInfo(
                                    widthPx = face.boundingBox.width(),
                                    leftEyeOpen = face.leftEyeOpenProbability,
                                    rightEyeOpen = face.rightEyeOpenProbability,
                                    yawDegrees = face.headEulerAngleY,
                                )
                            },
                        ),
                    )
                }
            }
            .addOnFailureListener {
                tryRotation(bitmap, rotations, index + 1, anyFailure = true, onResult = onResult)
            }
    }

    fun close() {
        detector.close()
    }

    private companion object {
        val ROTATIONS = listOf(0, 90, 180, 270)
    }
}
