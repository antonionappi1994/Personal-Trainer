package app.lampo

import app.lampo.reader.Rsvp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RsvpTest {
    @Test
    fun orpIndexIgnoresPunctuation() {
        assertEquals(0, Rsvp.orpIndex("a"))
        assertEquals(1, Rsvp.orpIndex("casa"))
        assertEquals(2, Rsvp.orpIndex("lettura"))
        assertEquals(2, Rsvp.orpIndex("«casa"))
        assertEquals(1, Rsvp.orpIndex("casa,"))
        assertEquals(4, Rsvp.orpIndex("straordinariamente"))
        assertEquals(0, Rsvp.orpIndex("—"))
    }

    @Test
    fun sentenceEnd() {
        assertTrue(Rsvp.isSentenceEnd("fine."))
        assertTrue(Rsvp.isSentenceEnd("davvero?»"))
        assertTrue(Rsvp.isSentenceEnd("così…"))
        assertFalse(Rsvp.isSentenceEnd("virgola,"))
        assertFalse(Rsvp.isSentenceEnd("parola"))
    }

    @Test
    fun delays() {
        assertEquals(200L, Rsvp.durationMs("ciao", false, 300, true, lengthWeighting = false))
        assertEquals(400L, Rsvp.durationMs("ciao.", false, 300, true, lengthWeighting = false))
        assertEquals(280L, Rsvp.durationMs("ciao,", false, 300, true, lengthWeighting = false))
        assertEquals(480L, Rsvp.durationMs("ciao", true, 300, true, lengthWeighting = false))
        assertEquals(200L, Rsvp.durationMs("ciao.", true, 300, false, lengthWeighting = false))
        // Avvio graduale: la prima parola dura il doppio.
        assertEquals(400L, Rsvp.durationMs("ciao", false, 300, false, rampStep = 0, lengthWeighting = false))
        assertEquals(200L, Rsvp.durationMs("ciao", false, 300, false, rampStep = Rsvp.RAMP_WORDS, lengthWeighting = false))
    }

    @Test
    fun lengthWeighting() {
        // Una parola di 5 lettere (lunghezza media) mantiene la velocità base.
        assertEquals(200L, Rsvp.durationMs("libro", false, 300, false))
        val short = Rsvp.durationMs("e", false, 300, false)
        val long = Rsvp.durationMs("straordinariamente", false, 300, false)
        assertTrue(short < 200L)
        assertTrue(long > 200L)
        // Limiti: mai sotto l'80% né sopra il 160% della durata base.
        assertEquals(160L, short)
        assertEquals(320L, long)
        // Senza ponderazione le parole brevi non accelerano.
        assertEquals(200L, Rsvp.durationMs("e", false, 300, false, lengthWeighting = false))
    }

    @Test
    fun imagesStayThreeSeconds() {
        val marker = app.lampo.parser.imageMarker(3)
        assertEquals(3, app.lampo.parser.imageIndex(marker))
        assertEquals(null, app.lampo.parser.imageIndex("parola"))
        assertEquals(3_000L, Rsvp.durationMs(marker, true, 300, true))
        assertEquals(3_000L, Rsvp.durationMs(marker, true, 1000, true, rampStep = 0))
    }
}
