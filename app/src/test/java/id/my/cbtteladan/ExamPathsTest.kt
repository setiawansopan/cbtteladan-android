package id.my.cbtteladan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExamPathsTest {

    @Test
    fun `mengenali halaman mengerjakan ujian dan mengambil id`() {
        assertEquals(5, ExamPaths.examIdFromTakeUrl("https://cbtteladan.com/siswa/exams/5/take"))
        assertEquals(123, ExamPaths.examIdFromTakeUrl("https://cbtteladan.com/siswa/exams/123/take/?x=1#a"))
    }

    @Test
    fun `halaman lain bukan halaman ujian`() {
        assertNull(ExamPaths.examIdFromTakeUrl("https://cbtteladan.com/siswa/exams/5"))
        assertNull(ExamPaths.examIdFromTakeUrl("https://cbtteladan.com/siswa/exams"))
        assertNull(ExamPaths.examIdFromTakeUrl("https://cbtteladan.com/siswa/exams/5/result"))
        assertNull(ExamPaths.examIdFromTakeUrl("https://cbtteladan.com/guru/exams/5/take"))
        assertNull(ExamPaths.examIdFromTakeUrl(""))
        assertNull(ExamPaths.examIdFromTakeUrl(null))
        assertNull(ExamPaths.examIdFromTakeUrl("bukan url ::"))
    }

    @Test
    fun `membaca token XSRF dari cookie dan men-decode-nya`() {
        assertEquals("abc=123", ExamPaths.xsrfFromCookies("laravel_session=zzz; XSRF-TOKEN=abc%3D123; other=1"))
        assertEquals("tok", ExamPaths.xsrfFromCookies("XSRF-TOKEN=tok"))
    }

    @Test
    fun `tanpa cookie XSRF hasilnya null`() {
        assertNull(ExamPaths.xsrfFromCookies("laravel_session=zzz"))
        assertNull(ExamPaths.xsrfFromCookies(""))
        assertNull(ExamPaths.xsrfFromCookies(null))
    }
}
