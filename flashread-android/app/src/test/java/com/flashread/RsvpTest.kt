package com.flashread

import com.flashread.reader.Rsvp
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
        assertEquals(200L, Rsvp.durationMs("ciao", false, 300, true))
        assertEquals(400L, Rsvp.durationMs("ciao.", false, 300, true))
        assertEquals(280L, Rsvp.durationMs("ciao,", false, 300, true))
        assertEquals(480L, Rsvp.durationMs("ciao", true, 300, true))
        assertEquals(200L, Rsvp.durationMs("ciao.", true, 300, false))
        // Avvio graduale: la prima parola dura il doppio.
        assertEquals(400L, Rsvp.durationMs("ciao", false, 300, false, rampStep = 0))
        assertEquals(200L, Rsvp.durationMs("ciao", false, 300, false, rampStep = Rsvp.RAMP_WORDS))
    }
}
