package app.lampo

import androidx.test.core.app.ApplicationProvider
import app.lampo.data.BookImporter
import app.lampo.data.ImportSource
import app.lampo.data.LibraryFullException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImportRulesTest {
    @Test
    fun freeLibraryLimit() {
        val app = ApplicationProvider.getApplicationContext<LampoApplication>()
        repeat(3) { i ->
            BookImporter.import(app, ImportSource.Text("Libro numero $i con alcune parole di prova da leggere.", "Libro $i"), false, {}, {})
        }
        assertEquals(3, app.books.books.value.size)
        try {
            BookImporter.import(app, ImportSource.Text("Un quarto libro che non entra.", "Quarto"), false, {}, {})
            org.junit.Assert.fail("expected LibraryFullException")
        } catch (e: LibraryFullException) {
            // atteso
        }
        // Con Pro il limite non c'è.
        BookImporter.import(app, ImportSource.Text("Un quarto libro che ora entra.", "Quarto"), true, {}, {})
        assertEquals(4, app.books.books.value.size)
    }

    @Test
    fun sharedTextIsRecognised() {
        assertEquals(Incoming.Url("https://example.com/a"), Incoming.fromSharedText("Guarda https://example.com/a", null))
        assertEquals(Incoming.Text("Solo testo", "T"), Incoming.fromSharedText("Solo testo", "T"))
        assertEquals(null, Incoming.fromSharedText("   ", null))
    }
}
