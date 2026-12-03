package app.lampo

import app.lampo.parser.ArticleExtractor
import app.lampo.parser.BookParseException
import app.lampo.parser.ParseError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ArticleExtractorTest {
    private val body1 = "Il sole sorgeva lentamente sulla città, illuminando i tetti, le strade e le piazze ancora deserte del centro storico."
    private val body2 = "Nel pomeriggio, mentre il mercato si riempiva di voci, il sindaco annunciò un piano per rinnovare i giardini pubblici."
    private val body3 = "La sera, infine, tutti si ritrovarono sul lungofiume per festeggiare, con musica, luci e racconti fino a tarda notte."

    private fun page(article: String, head: String = "<title>Una giornata in città | Il Giornale</title>") = """
        <!DOCTYPE html><html><head>$head
        <meta name="author" content="Anna Verdi"><script>var x = "non è testo";</script><style>p{color:red}</style></head>
        <body class="has-sidebar">
          <header><a href="/">Il Giornale</a><nav><ul><li><a href="/a">Politica</a></li><li><a href="/b">Sport</a></li></ul></nav></header>
          <div id="cookie-banner"><p>Usiamo i cookie per migliorare la tua esperienza di navigazione su questo sito web, accetta per continuare.</p></div>
          <div class="layout">
            $article
            <div class="sidebar"><h3>Più letti</h3><p>Un altro articolo molto interessante che parla di tutt'altro argomento rispetto a questo.</p></div>
          </div>
          <section id="comments"><h3>Commenti</h3><p>Che bell'articolo, complimenti all'autrice, lo condivido subito con tutti i miei amici e parenti!</p></section>
          <div class="share-buttons"><a href="#">Facebook</a> <a href="#">Twitter</a></div>
          <div class="ad-slot"><p>Pubblicità: compra subito il nostro prodotto fantastico a un prezzo davvero incredibile, solo oggi!</p></div>
          <footer><p>© 2025 Il Giornale. Tutti i diritti riservati. Via Roma 1, Milano, partita IVA 0123456789.</p></footer>
        </body></html>
    """

    @Test
    fun extractsArticleElement() {
        val html = page(
            """<article><h1>Una giornata in città</h1><p>$body1</p><figure><img src="x.jpg"><figcaption>Didascalia</figcaption></figure>
               <p>$body2</p><div class="related-posts"><a href="/1">Leggi anche questo</a></div><p>$body3</p></article>""",
        )
        val book = ArticleExtractor.extract(html, "https://example.com/articolo")
        assertEquals("Una giornata in città", book.title)
        assertEquals("Anna Verdi", book.author)
        val chapter = book.chapters.single()
        assertEquals("", chapter.title)
        assertEquals(listOf("Una giornata in città", body1, body2, body3), chapter.paragraphs)
    }

    @Test
    fun scoresContainersWithoutSemanticMarkup() {
        val html = page(
            """<div class="story-wrapper"><div class="text"><h2>Titolo interno</h2><p>$body1</p><p>$body2</p><p>$body3</p></div></div>""",
            head = """<meta property="og:title" content="Titolo OG"><title>Altro - Sito</title>""",
        )
        val book = ArticleExtractor.extract(html, "https://example.com/")
        assertEquals("Titolo OG", book.title)
        val text = book.chapters.single().paragraphs
        assertEquals(listOf(body1, body2, body3), text.filter { it.length > 50 })
        assertFalse(text.any { "cookie" in it || "articolo" in it || "Pubblicità" in it || "Politica" in it })
    }

    @Test
    fun titleFallbacks() {
        assertEquals("Titolo dell'articolo", ArticleExtractor.stripSiteName("Titolo dell'articolo | Il Sito"))
        assertEquals("Titolo - con trattino", ArticleExtractor.stripSiteName("Titolo - con trattino - Sito"))
        assertEquals("Breve | Sito", ArticleExtractor.stripSiteName("Breve | Sito"))
        val html = "<html><body><article><h1>Solo H1</h1><p>${body1} ${body2}</p></article></body></html>"
        assertEquals("Solo H1", ArticleExtractor.extract(html, "").title)
    }

    @Test
    fun tooShortIsNoText() {
        try {
            ArticleExtractor.extract("<html><body><nav>Menu</nav><p>Poche parole qui.</p></body></html>", "")
            fail()
        } catch (e: BookParseException) {
            assertEquals(ParseError.NO_TEXT, e.reason)
        }
    }

    @Test
    fun plainText() {
        val book = ArticleExtractor.fromPlainText("Prima riga\nSeconda riga\n", "Condiviso")
        assertEquals("Condiviso", book.title)
        assertEquals(listOf("Prima riga", "Seconda riga"), book.chapters.single().paragraphs)
        val blocks = ArticleExtractor.fromPlainText("Uno a\ncapo.\n\nDue.\n\nTre.", null)
        assertEquals(null, blocks.title)
        assertEquals(listOf("Uno a capo.", "Due.", "Tre."), blocks.chapters.single().paragraphs)
        assertTrue(blocks.chapters.single().title.isEmpty())
    }
}
