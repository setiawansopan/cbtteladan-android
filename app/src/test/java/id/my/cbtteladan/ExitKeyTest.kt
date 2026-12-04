package id.my.cbtteladan

import org.junit.Assert.assertEquals
import org.junit.Test

class ExitKeyTest {

    @Test
    fun `kunci wajib bila server menjawab required true`() {
        assertEquals(ExitKeyRequirement.REQUIRED, ExitKeyApi.parseRequired(200, """{"required":true}"""))
        assertEquals(ExitKeyRequirement.NOT_REQUIRED, ExitKeyApi.parseRequired(200, """{"required":false}"""))
    }

    @Test
    fun `belum login atau bukan siswa tidak perlu kunci`() {
        for (status in listOf(401, 403, 419)) {
            assertEquals(ExitKeyRequirement.NOT_REQUIRED, ExitKeyApi.parseRequired(status, "{}"))
        }
    }

    @Test
    fun `tanpa koneksi atau galat server tidak boleh dianggap tidak wajib`() {
        assertEquals(ExitKeyRequirement.ERROR, ExitKeyApi.parseRequired(0, ""))
        assertEquals(ExitKeyRequirement.ERROR, ExitKeyApi.parseRequired(500, ""))
        assertEquals(ExitKeyRequirement.ERROR, ExitKeyApi.parseRequired(200, "<html>bukan json</html>"))
    }

    @Test
    fun `kunci benar`() {
        assertEquals(ExitKeyResult.Ok, ExitKeyApi.parseVerify(200, """{"ok":true}"""))
    }

    @Test
    fun `kunci salah membawa sisa percobaan`() {
        assertEquals(
            ExitKeyResult.Wrong(4),
            ExitKeyApi.parseVerify(422, """{"ok":false,"remaining_attempts":4}"""),
        )
    }

    @Test
    fun `terlalu banyak percobaan mengunci beberapa detik`() {
        assertEquals(ExitKeyResult.Locked(45), ExitKeyApi.parseVerify(429, """{"ok":false,"locked_seconds":45}"""))
        assertEquals(ExitKeyResult.Locked(60), ExitKeyApi.parseVerify(429, "{}"))
    }

    @Test
    fun `sesi habis dan galat lain`() {
        assertEquals(ExitKeyResult.SessionExpired, ExitKeyApi.parseVerify(419, ""))
        assertEquals(ExitKeyResult.Failed, ExitKeyApi.parseVerify(500, ""))
        assertEquals(ExitKeyResult.Failed, ExitKeyApi.parseVerify(0, ""))
        assertEquals(ExitKeyResult.Failed, ExitKeyApi.parseVerify(200, """{"ok":false}"""))
    }
}
