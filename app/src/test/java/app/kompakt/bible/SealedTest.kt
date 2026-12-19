package app.kompakt.bible

import app.kompakt.bible.data.Sealed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Security check-up 2026-11-12, SYNC-12: codes are sealed on the phone, and nothing breaks where they can't be. */
class SealedTest {
    @Test fun plainValuesSavedBeforeStillRead() {
        assertEquals("abc123", Sealed.open("abc123"))
        assertEquals("", Sealed.open(null))
        assertEquals("", Sealed.seal(""))
    }

    @Test fun aSealedValueThatCantBeOpenedReadsAsNoCode() {
        assertEquals("", Sealed.open("s1:bm90:bm90"))
    }

    @Test fun withNoKeystoreNothingIsLostOrChanged() {
        assertEquals("abc123", Sealed.seal("abc123"))
        assertFalse(Sealed.isSealed(Sealed.seal("abc123")))
        assertNull(Sealed.migrate("abc123"))
    }
}
