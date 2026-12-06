package id.my.cbtteladan

import java.net.URI

/**
 * Aturan murni untuk "Unduh & Pasang" (diuji di JVM): alamat rilis yang tetap,
 * host yang dipercaya, dan pembacaan SHA256SUMS.txt. Pengunduhan dan pemasangan
 * ada di [ApkInstaller].
 */
object SelfUpdate {
    const val REPO = "setiawansopan/cbtteladan-android"

    private val trustedHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    /** Hanya versi tiga angka ("5.2.0"); tidak ada awalan/akhiran yang bisa menyelundupkan path. */
    fun isStrictVersion(version: String?): Boolean =
        version != null && Regex("""\d+\.\d+\.\d+""").matches(version)

    fun assetName(version: String): String? =
        if (isStrictVersion(version)) "CBT-Teladan-$version.apk" else null

    fun assetUrl(version: String, name: String): String =
        "https://github.com/$REPO/releases/download/v$version/$name"

    fun sumsUrl(version: String): String = assetUrl(version, "SHA256SUMS.txt")

    fun isTrustedUrl(url: String?): Boolean {
        if (url == null) return false
        return try {
            val uri = URI(url)
            uri.scheme == "https" && uri.userInfo == null && uri.host in trustedHosts
        } catch (e: Exception) {
            false
        }
    }

    /** Baca format `sha256sum`: "<64 hex>  <nama>" atau "<64 hex> *<nama>". */
    fun parseSums(text: String): Map<String, String> {
        val result = HashMap<String, String>()
        val line = Regex("""^([0-9a-fA-F]{64})\s+\*?(.+?)\s*$""")
        for (raw in text.lineSequence()) {
            val m = line.find(raw) ?: continue
            result[m.groupValues[2]] = m.groupValues[1].lowercase()
        }
        return result
    }

    /** Pembaruan hanya boleh ke versi yang valid, lebih baru dari yang terpasang. */
    fun canInstall(current: String, version: String?): Boolean =
        isStrictVersion(version) && (UpdateCheck.compare(version, current) ?: 0) > 0
}
