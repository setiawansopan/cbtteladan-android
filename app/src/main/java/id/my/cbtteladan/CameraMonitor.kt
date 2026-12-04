package id.my.cbtteladan

import android.graphics.Bitmap
import android.os.Handler
import android.os.SystemClock

/**
 * Pemantau aktivitas peserta lewat kamera depan, sepenuhnya di perangkat. Tiap 1-5 menit
 * (acak) diambil 2-3 gambar kecil dari preview, dianalisis lalu langsung dibuang. Hanya
 * satu temuan (tertidur, tidak fokus, dua wajah, wajah hilang) yang dilaporkan, dan hanya
 * bila gambar berturut-turut sepakat. Gambar tidak pernah disimpan atau dikirim.
 *
 * Semua dipanggil di thread utama. Perangkat lambat otomatis memakai 2 gambar, dan yang
 * terlalu lambat berhenti diam-diam agar ujian tidak terganggu.
 */
class CameraMonitor(
    private val handler: Handler,
    private val captureFrame: () -> Bitmap?,
    private val currentExamId: () -> Int?,
    private val canSample: () -> Boolean,
    private val analyzer: () -> FaceAnalyzer,
    private val report: (examId: Int, type: String) -> Unit,
    private val random: () -> Double = { Math.random() },
) {
    private var running = false

    /** Naik tiap start/stop agar hasil analisis lama diabaikan. */
    private var generation = 0
    private var frameCount = CameraAnalysis.framesForSpeed(null)

    private val tick = Runnable { sample() }

    fun start() {
        if (running) return
        running = true
        generation++
        schedule()
    }

    fun stop() {
        running = false
        generation++
        handler.removeCallbacks(tick)
    }

    private fun schedule() {
        if (!running || frameCount < 2) return
        handler.postDelayed(tick, CameraAnalysis.nextDelayMs(random()))
    }

    private fun sample() {
        if (!running) return
        val examId = currentExamId()
        if (examId == null || !canSample()) {
            schedule()
            return
        }
        val myGeneration = generation
        val results = mutableListOf<FrameResult>()
        var totalMs = 0L

        fun finish() {
            if (myGeneration != generation) return
            if (results.size >= 2) {
                frameCount = CameraAnalysis.framesForSpeed(totalMs / results.size)
                CameraAnalysis.decide(results)?.let { report(examId, it) }
            }
            schedule()
        }

        fun next(index: Int) {
            if (myGeneration != generation) return
            if (index >= frameCount) return finish()
            val bitmap = if (canSample()) captureFrame() else null
            if (bitmap == null) return finish()
            val started = SystemClock.elapsedRealtime()
            analyzer().analyze(bitmap) { result ->
                bitmap.recycle()
                if (myGeneration != generation) return@analyze
                totalMs += SystemClock.elapsedRealtime() - started
                if (result != null) results.add(result)
                if (index + 1 < frameCount) {
                    handler.postDelayed({ next(index + 1) }, FRAME_GAP_MS)
                } else {
                    finish()
                }
            }
        }
        next(0)
    }

    private companion object {
        const val FRAME_GAP_MS = 1_500L
    }
}
