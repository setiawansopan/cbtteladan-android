package id.my.cbtteladan

import android.webkit.CookieManager
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Balasan server; [status] 0 berarti tidak ada koneksi. */
data class ApiResponse(val status: Int, val body: String)

/**
 * Panggilan JSON sederhana ke server ujian (kunci keluar dan laporan temuan kamera) dengan
 * identitas aplikasi dan sesi login yang sama dengan WebView: header X-CBT-*, User-Agent,
 * cookie sesi, dan token XSRF. Hanya ke origin server ujian (HTTPS). Callback dipanggil
 * di thread latar belakang.
 */
class ExamApi {

    private val executor = Executors.newSingleThreadExecutor()

    fun get(path: String, callback: (ApiResponse) -> Unit) {
        executor.execute { callback(request("GET", path, null)) }
    }

    fun postJson(path: String, json: String, callback: (ApiResponse) -> Unit) {
        executor.execute { callback(request("POST", path, json)) }
    }

    private fun request(method: String, path: String, json: String?): ApiResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(ExamClient.examOrigin + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", ExamClient.userAgent(System.getProperty("http.agent") ?: "Android"))
                ExamClient.headers().forEach { (name, value) -> setRequestProperty(name, value) }

                val cookies = CookieManager.getInstance().getCookie(ExamClient.examOrigin)
                if (!cookies.isNullOrEmpty()) setRequestProperty("Cookie", cookies)

                if (json != null) {
                    ExamPaths.xsrfFromCookies(cookies)?.let { setRequestProperty("X-XSRF-TOKEN", it) }
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            ApiResponse(status, body)
        } catch (e: IOException) {
            ApiResponse(0, "")
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000
    }
}
