package app.lampo.parser

/**
 * Un capitolo. [title] vuoto = sezione senza nome (l'interfaccia mostra "Sezione N");
 * un titolo che inizia con [PAGE_TITLE_PREFIX] seguito da un numero è una pagina PDF
 * (l'interfaccia mostra "Pagina N" nella lingua dell'utente).
 */
class ParsedChapter(val title: String, val paragraphs: List<String>)

const val PAGE_TITLE_PREFIX = "\u0002"

fun pageTitle(page: Int): String = PAGE_TITLE_PREFIX + page

/**
 * Un'immagine dentro il testo è un paragrafo che contiene solo [imageMarker] (indice in
 * [ParsedBook.images]). Il lettore la mostra per qualche secondo al posto delle parole.
 */
const val IMAGE_PREFIX = "\u0003"

fun imageMarker(index: Int): String = IMAGE_PREFIX + index

/** Indice dell'immagine se [token] è un segnaposto di immagine, altrimenti null. */
fun imageIndex(token: String): Int? =
    if (token.length > 1 && token[0] == IMAGE_PREFIX[0]) token.substring(1).toIntOrNull() else null

class ParsedBook(
    val title: String?,
    val author: String?,
    val chapters: List<ParsedChapter>,
    /** Immagine di copertina (JPEG/PNG/...) se il formato la contiene. */
    val coverImage: ByteArray? = null,
    /** Immagini nel testo, codificate (JPEG/PNG/GIF/...), nell'ordine dei segnaposto. */
    val images: List<ByteArray> = emptyList(),
)

/** Motivo dell'errore: l'interfaccia lo traduce in un messaggio localizzato. */
enum class ParseError {
    CORRUPT,
    DRM_PROTECTED,
    PASSWORD_PROTECTED,
    NO_TEXT,
    SCANNED_PDF,
    UNSUPPORTED_FORMAT,
    READ_FAILED,
    NETWORK,
    TOO_LARGE,
}

class BookParseException(
    val reason: ParseError,
    message: String = reason.name,
    cause: Throwable? = null,
) : Exception(message, cause)

internal object TextClean {
    private val spaces = Regex("[\\s\\u00A0\\u2000-\\u200A\\u202F\\u205F\\u3000]+")
    private val invisible = Regex("[\\u00AD\\u200B-\\u200D\\u2060\\uFEFF]")

    fun normalize(s: String): String = s.replace(invisible, "").replace(spaces, " ").trim()
}
