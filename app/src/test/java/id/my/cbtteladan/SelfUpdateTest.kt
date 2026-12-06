package id.my.cbtteladan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfUpdateTest {

    @Test
    fun `hanya versi tiga angka yang diterima`() {
        assertTrue(SelfUpdate.isStrictVersion("5.2.0"))
        for (bad in listOf("5.2", "5.2.0.1", "v5.2.0", "5.2.0-rc1", "", "../5.2.0", "5.2.0/../x", null)) {
            assertFalse(bad.toString(), SelfUpdate.isStrictVersion(bad))
        }
    }

    @Test
    fun `nama dan alamat berkas mengikuti rilis tetap`() {
        assertEquals("CBT-Teladan-5.2.0.apk", SelfUpdate.assetName("5.2.0"))
        assertNull(SelfUpdate.assetName("../x"))
        assertEquals(
            "https://github.com/setiawansopan/cbtteladan-android/releases/download/v5.2.0/CBT-Teladan-5.2.0.apk",
            SelfUpdate.assetUrl("5.2.0", "CBT-Teladan-5.2.0.apk"),
        )
        assertEquals(
            "https://github.com/setiawansopan/cbtteladan-android/releases/download/v5.2.0/SHA256SUMS.txt",
            SelfUpdate.sumsUrl("5.2.0"),
        )
    }

    @Test
    fun `hanya host GitHub lewat https yang dipercaya`() {
        assertTrue(SelfUpdate.isTrustedUrl("https://github.com/x/y"))
        assertTrue(SelfUpdate.isTrustedUrl("https://release-assets.githubusercontent.com/a?b=c"))
        assertTrue(SelfUpdate.isTrustedUrl("https://objects.githubusercontent.com/a"))
        for (bad in listOf(
            "http://github.com/x", "https://github.com.evil.example/x", "https://evilgithub.com/x",
            "https://example.com/x", "ftp://github.com/x", "file:///etc/passwd", "bukan url",
            "https://user@github.com/x", "https://evil.example/@github.com", null,
        )) {
            assertFalse(bad.toString(), SelfUpdate.isTrustedUrl(bad))
        }
    }

    @Test
    fun `membaca SHA256SUMS`() {
        val a = "a".repeat(64)
        val b = "B".repeat(64)
        val sums = SelfUpdate.parseSums("$a  CBT-Teladan-5.2.0.apk\n$b *lain.apk\nsampah\n\n")
        assertEquals(a, sums["CBT-Teladan-5.2.0.apk"])
        assertEquals("b".repeat(64), sums["lain.apk"])
        assertEquals(2, sums.size)
    }

    @Test
    fun `hanya versi yang lebih baru boleh dipasang`() {
        assertTrue(SelfUpdate.canInstall("5.1.0", "5.2.0"))
        assertFalse(SelfUpdate.canInstall("5.1.0", "5.1.0"))
        assertFalse(SelfUpdate.canInstall("5.1.0", "5.0.9"))
        assertFalse(SelfUpdate.canInstall("5.1.0", "5.2"))
        assertFalse(SelfUpdate.canInstall("5.1.0", null))
    }
}
