package id.my.cbtteladan

import java.net.URI
import java.net.URLDecoder

/** Bantuan murni (tanpa tipe Android) untuk membaca alamat dan cookie halaman ujian. */
object ExamPaths {

    private val take = Regex("^/siswa/exams/(\\d+)/take/?$")

    /** ID ujian bila [url] adalah halaman mengerjakan ujian (/siswa/exams/{id}/take), selain itu null. */
    fun examIdFromTakeUrl(url: String?): Int? {
        if (url.isNullOrBlank()) return null
        val path = try {
            URI(url).path
        } catch (e: Exception) {
            return null
        } ?: return null
        return take.matchEntire(path)?.groupValues?.get(1)?.toIntOrNull()
    }

    /** Nilai cookie XSRF-TOKEN (sudah di-decode) dari header Cookie, untuk header X-XSRF-TOKEN. */
    fun xsrfFromCookies(cookieHeader: String?): String? {
        if (cookieHeader.isNullOrBlank()) return null
        val value = cookieHeader.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("XSRF-TOKEN=") }
            ?.substringAfter('=')
            ?: return null
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (e: Exception) {
            null
        }
    }
}
