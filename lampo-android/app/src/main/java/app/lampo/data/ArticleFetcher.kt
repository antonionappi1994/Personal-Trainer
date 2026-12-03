package app.lampo.data

import app.lampo.parser.BookParseException
import app.lampo.parser.ParseError
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

/** Scarica la pagina di un articolo condiviso dall'utente. Nessun altro accesso a Internet. */
object ArticleFetcher {
    private const val MAX_BYTES = 6 * 1024 * 1024
    private val urlRegex = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)

    fun findUrl(text: String): String? = urlRegex.find(text)?.value?.trimEnd('.', ',', ')', ']', '»', '"')

    class Page(val html: String, val url: String)

    fun fetch(url: String): Page {
        var current = url
        repeat(6) {
            val conn = try {
                (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36",
                    )
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5")
                }
            } catch (e: Exception) {
                throw BookParseException(ParseError.NETWORK, cause = e)
            }
            try {
                val code = try {
                    conn.responseCode
                } catch (e: Exception) {
                    throw BookParseException(ParseError.NETWORK, cause = e)
                }
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: throw BookParseException(ParseError.NETWORK)
                    current = URL(URL(current), location).toString()
                    return@repeat
                }
                if (code !in 200..299) throw BookParseException(ParseError.NETWORK, "HTTP $code")
                val bytes = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw BookParseException(ParseError.TOO_LARGE)
                    }
                    out.toByteArray()
                }
                return Page(decode(bytes, conn.contentType), current)
            } finally {
                conn.disconnect()
            }
        }
        throw BookParseException(ParseError.NETWORK, "too many redirects")
    }

    private fun decode(bytes: ByteArray, contentType: String?): String {
        val fromHeader = contentType?.substringAfter("charset=", "")?.substringBefore(';')?.trim()?.trim('"')
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        val fromMeta = Regex("charset=[\"']?([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)
        val name = fromHeader?.takeIf { it.isNotEmpty() } ?: fromMeta ?: "UTF-8"
        val charset = runCatching { Charset.forName(name) }.getOrDefault(Charsets.UTF_8)
        return String(bytes, charset)
    }
}
