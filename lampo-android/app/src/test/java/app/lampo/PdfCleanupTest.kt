package app.lampo

import app.lampo.parser.PdfCleanup
import app.lampo.parser.PdfPageLines
import app.lampo.parser.imageMarker
import app.lampo.parser.pageTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfCleanupTest {

    @Test
    fun recognizesPageNumbers() {
        for (s in listOf("12", " 12 ", "- 12 -", "— 7 —", "Page 12", "page 3 of 10", "Pag. 4", "Pagina 5", "12/300", "12 / 300", "3 di 40", "xiv", "- iv -")) {
            assertTrue(s, PdfCleanup.isPageNumber(s))
        }
        for (s in listOf("Capitolo 12", "12 uomini", "Il 1848 fu un anno", "dim", "Ciao", "")) {
            assertFalse(s, PdfCleanup.isPageNumber(s))
        }
        // Numeri romani maiuscoli in testa alla pagina sono spesso numeri di capitolo.
        assertFalse(PdfCleanup.isPageNumber("IV", atEdge = true, atBottom = false))
        assertTrue(PdfCleanup.isPageNumber("IV", atEdge = true, atBottom = true))
        assertFalse(PdfCleanup.isPageNumber("iv", atEdge = false, atBottom = false))
    }

    @Test
    fun removesRunningHeadersAndFooters() {
        val words = listOf("alba", "brezza", "cielo", "duna", "eco", "fiume")
        val pages = (1..6).map { n ->
            val w = words[n - 1]
            buildList {
                add("")
                add(if (n % 2 == 0) "Il nome del libro" else "Capitolo ${(n + 1) / 2}: un titolo")
                add("Testo unico ($w) che non si ripete.")
                add("Seconda riga di testo: $w.")
                if (n == 3) add("Il nome del libro") // stessa frase a metà pagina: resta
                add("Terza riga, $w.")
                add("Rivista di prova, vol. ${n + 10}")
                add("- $n -")
                add("  ")
            }
        }
        val cleaned = PdfCleanup.removeRunningHeadersAndFooters(pages)
        assertEquals(listOf("", "Testo unico (brezza) che non si ripete.", "Seconda riga di testo: brezza.", "Terza riga, brezza.", "  "), cleaned[1])
        // "Capitolo #: un titolo" è sulle pagine dispari (50%): viene tolto anch'esso.
        assertEquals(
            listOf("", "Testo unico (cielo) che non si ripete.", "Seconda riga di testo: cielo.", "Il nome del libro", "Terza riga, cielo.", "  "),
            cleaned[2],
        )
    }

    @Test
    fun keepsRepeatedLinesInShortDocuments() {
        val pages = (1..3).map { listOf("Intestazione", "Testo $it.", "$it") }
        assertEquals((1..3).map { listOf("Intestazione", "Testo $it.") }, PdfCleanup.removeRunningHeadersAndFooters(pages))
    }

    @Test
    fun pageLinesKeepParagraphsAndJoinHyphens() {
        val p = PdfPageLines.PARAGRAPH
        val raw = "Intestazione\n${p}Prima riga di un para-\ngrafo lungo\nche continua.\n${p}Secondo paragrafo.\n42$p"
        val page = PdfPageLines.from(raw)
        assertEquals(listOf("Intestazione", "Prima riga di un para-", "grafo lungo", "che continua.", "Secondo paragrafo.", "42"), page.lines)
        assertEquals(listOf(true, true, false, false, true, false), page.breaks)
        assertEquals(
            listOf("Prima riga di un paragrafo lungo che continua.", "Secondo paragrafo."),
            page.paragraphs(booleanArrayOf(false, true, true, true, true, false)),
        )
    }

    @Test
    fun chaptersPerPageWithoutOutline() {
        val chapters = PdfCleanup.buildChapters(listOf(listOf("a"), emptyList(), listOf("b")), emptyList())
        assertEquals(listOf(pageTitle(1), pageTitle(3)), chapters.map { it.title })
    }

    @Test
    fun chaptersFromOutlineJoinParagraphsAcrossPages() {
        val pages = listOf(
            listOf("Frontespizio"),
            listOf("Capitolo 1", "Una frase che continua nella pagina succes-"),
            listOf("siva e qui finisce.", "Un altro paragrafo che va"),
            listOf("avanti.", "Fine del capitolo uno."),
            listOf("Ultima frase del capitolo uno, ancora qui.", "Capitolo 2", "Testo del due senza punto"),
            listOf("Nuova pagina."),
        )
        val chapters = PdfCleanup.buildChapters(pages, listOf(1 to "Capitolo 1", 4 to "Capitolo 2", 4 to "Sezione 2.1"))
        assertEquals(listOf("", "Capitolo 1", "Capitolo 2"), chapters.map { it.title })
        assertEquals(listOf("Frontespizio"), chapters[0].paragraphs)
        assertEquals(
            listOf(
                "Capitolo 1",
                "Una frase che continua nella pagina successiva e qui finisce.",
                "Un altro paragrafo che va avanti.",
                "Fine del capitolo uno.",
                "Ultima frase del capitolo uno, ancora qui.",
            ),
            chapters[1].paragraphs,
        )
        assertEquals(listOf("Capitolo 2", "Testo del due senza punto Nuova pagina."), chapters[2].paragraphs)
    }

    @Test
    fun imageMarkersAreNeverJoinedRemovedOrTakenForHeadings() {
        val m0 = imageMarker(0)
        val m1 = imageMarker(1)
        val m100 = imageMarker(100)
        val pages = listOf(
            listOf("Capitolo 1", "Una frase che continua nella pagina succes-", m0),
            listOf(m1),
            listOf("siva e qui finisce."),
            // Il segnaposto "\u0003100" non è il titolo "100" del sommario.
            listOf("Coda del capitolo", m100, "Altro."),
        )
        val chapters = PdfCleanup.buildChapters(pages, listOf(0 to "Capitolo 1", 3 to "100"))
        assertEquals(listOf("Capitolo 1", "100"), chapters.map { it.title })
        assertEquals(
            listOf("Capitolo 1", "Una frase che continua nella pagina successiva e qui finisce.", m0, m1),
            chapters[0].paragraphs,
        )
        assertEquals(listOf("Coda del capitolo", m100, "Altro."), chapters[1].paragraphs)
        // Senza sommario: una pagina di sole immagini è comunque una voce.
        assertEquals(listOf(m1), PdfCleanup.buildChapters(pages, emptyList())[1].paragraphs)
        // Righe-segnaposto identiche in testa a ogni pagina non sono intestazioni ripetute.
        val words = listOf("alfa", "beta", "gamma", "delta", "epsilon")
        val lines = words.map { listOf(m0, "Testo $it della pagina.", "Altra riga, $it.") }
        assertEquals(lines, PdfCleanup.removeRunningHeadersAndFooters(lines))
    }
}
