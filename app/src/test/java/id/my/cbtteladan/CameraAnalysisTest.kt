package id.my.cbtteladan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraAnalysisTest {

    private fun face(width: Int = 120, left: Float? = 0.9f, right: Float? = 0.9f, yaw: Float = 0f) =
        FaceInfo(width, left, right, yaw)

    private val ok = FrameResult(1, eyesClosed = false, turned = false)
    private val none = FrameResult(0, eyesClosed = false, turned = false)
    private val two = FrameResult(2, eyesClosed = false, turned = false)
    private val closed = FrameResult(1, eyesClosed = true, turned = false)
    private val turned = FrameResult(1, eyesClosed = false, turned = true)

    @Test
    fun `wajah menghadap depan dengan mata terbuka bukan temuan`() {
        assertEquals(FrameResult(1, false, false), CameraAnalysis.classify(320, listOf(face())))
    }

    @Test
    fun `kedua mata tertutup dikenali tetapi satu mata saja tidak`() {
        assertTrue(CameraAnalysis.classify(320, listOf(face(left = 0.05f, right = 0.1f))).eyesClosed)
        assertEquals(false, CameraAnalysis.classify(320, listOf(face(left = 0.05f, right = 0.9f))).eyesClosed)
    }

    @Test
    fun `peluang mata tidak diketahui tidak dianggap tertutup`() {
        assertEquals(false, CameraAnalysis.classify(320, listOf(face(left = null, right = null))).eyesClosed)
    }

    @Test
    fun `kepala menoleh ke kiri atau kanan melewati ambang`() {
        assertTrue(CameraAnalysis.classify(320, listOf(face(yaw = 40f))).turned)
        assertTrue(CameraAnalysis.classify(320, listOf(face(yaw = -40f))).turned)
        assertEquals(false, CameraAnalysis.classify(320, listOf(face(yaw = 20f))).turned)
    }

    @Test
    fun `wajah terlalu kecil tidak dihitung`() {
        assertEquals(1, CameraAnalysis.classify(320, listOf(face(width = 120), face(width = 20))).faceCount)
        assertEquals(0, CameraAnalysis.classify(320, listOf(face(width = 20))).faceCount)
        assertEquals(0, CameraAnalysis.classify(320, emptyList()).faceCount)
    }

    @Test
    fun `dua wajah besar dihitung dua dan wajah utama adalah yang terbesar`() {
        val r = CameraAnalysis.classify(
            320,
            listOf(face(width = 60, left = 0.0f, right = 0.0f), face(width = 140)),
        )
        assertEquals(2, r.faceCount)
        assertEquals(false, r.eyesClosed)
    }

    @Test
    fun `butuh minimal dua gambar`() {
        assertNull(CameraAnalysis.decide(emptyList()))
        assertNull(CameraAnalysis.decide(listOf(none)))
    }

    @Test
    fun `dua dari tiga gambar sepakat baru dilaporkan`() {
        assertEquals(CameraAnalysis.NO_FACE, CameraAnalysis.decide(listOf(none, none, ok)))
        assertNull(CameraAnalysis.decide(listOf(none, ok, ok)))
        assertEquals(CameraAnalysis.MULTIPLE_FACES, CameraAnalysis.decide(listOf(two, two, ok)))
        assertEquals(CameraAnalysis.SLEEP, CameraAnalysis.decide(listOf(closed, closed, ok)))
        assertNull(CameraAnalysis.decide(listOf(closed, ok, ok)))
        assertEquals(CameraAnalysis.NOT_FOCUSED, CameraAnalysis.decide(listOf(turned, turned, ok)))
    }

    @Test
    fun `dengan dua gambar keduanya harus sepakat`() {
        assertEquals(CameraAnalysis.SLEEP, CameraAnalysis.decide(listOf(closed, closed)))
        assertNull(CameraAnalysis.decide(listOf(closed, ok)))
    }

    @Test
    fun `prioritas dua wajah, wajah hilang, tertidur, lalu tidak fokus`() {
        assertEquals(CameraAnalysis.MULTIPLE_FACES, CameraAnalysis.decide(listOf(two, two, none)))
        assertEquals(CameraAnalysis.NO_FACE, CameraAnalysis.decide(listOf(none, none, closed)))
        val sleepyAndTurned = FrameResult(1, eyesClosed = true, turned = true)
        assertEquals(CameraAnalysis.SLEEP, CameraAnalysis.decide(listOf(sleepyAndTurned, sleepyAndTurned, ok)))
    }

    @Test
    fun `jeda acak antara satu dan lima menit`() {
        assertEquals(60_000L, CameraAnalysis.nextDelayMs(0.0))
        assertEquals(300_000L, CameraAnalysis.nextDelayMs(0.9999999999))
        for (i in 0..200) {
            val ms = CameraAnalysis.nextDelayMs(i / 201.0)
            assertTrue(ms in 60_000L..300_000L)
        }
    }

    @Test
    fun `perangkat lambat memakai lebih sedikit gambar dan yang terlalu lambat berhenti`() {
        assertEquals(3, CameraAnalysis.framesForSpeed(null))
        assertEquals(3, CameraAnalysis.framesForSpeed(200))
        assertEquals(2, CameraAnalysis.framesForSpeed(1500))
        assertEquals(0, CameraAnalysis.framesForSpeed(3500))
    }
}
