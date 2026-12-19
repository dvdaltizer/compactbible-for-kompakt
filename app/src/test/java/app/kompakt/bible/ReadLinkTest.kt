package app.kompakt.bible

import app.kompakt.bible.data.Ref
import app.kompakt.bible.read.ReadLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** compactbible://read/<BOOK>/<chapter>[/<verse>][?version=<short name>], as a reading-plan app sends them. */
class ReadLinkTest {
    @Test fun theLinksColeWrites() {
        assertEquals(ReadLink.Link(Ref("MAT", 1), "ESV"), ReadLink.parse("compactbible://read/MAT/1?version=ESV"))
        assertEquals(ReadLink.Link(Ref("JHN", 3, 16), null), ReadLink.parse("compactbible://read/JHN/3/16"))
        assertEquals(ReadLink.Link(Ref("TOB", 1), "NRSV"), ReadLink.parse("compactbible://read/TOB/1?version=NRSV"))
    }

    @Test fun anyCaseATrailingSlashAndOtherQueryWords() {
        assertEquals(ReadLink.Link(Ref("JHN", 3, 16), "kjva"), ReadLink.parse("CompactBible://READ/jhn/3/16/?from=plan&Version=kjva#top"))
        assertEquals(ReadLink.Link(Ref("1CO", 13), "WEB-C"), ReadLink.parse("compactbible://read/1co/13?version=WEB%2DC"))
        assertEquals(ReadLink.Link(Ref("PSA", 23), null), ReadLink.parse("compactbible://read/PSA/23?version="))
    }

    /** A link that can't be read is no link at all: the app does nothing with it. */
    @Test fun linksThatCantBeReadAreNone() {
        for (bad in listOf(null, "", "compactbible://read/", "compactbible://read/MAT", "compactbible://read/MAT/0", "compactbible://read/MAT/29",
            "compactbible://read/XYZ/1", "compactbible://read/MAT/1/0", "compactbible://read/MAT/1/2/3", "compactbible://read/MAT/one",
            "compactbible://open/MAT/1", "https://read/MAT/1", "compactbible://read/MAT/1/" + "9".repeat(400)))
            assertNull(bad, ReadLink.parse(bad))
    }

    private val added = listOf("engbsb" to "BSB", "eng-kjv" to "KJVA", "esv" to "ESV")
    private fun has(id: String, book: String) = id != "engbsb" || book != "TOB"

    /**
     * The translation asked for when it's added and has the book; otherwise the reader's own (the one they chose last),
     * and why; with none chosen, the BSB.
     */
    @Test fun whichTranslationAVisitIsReadIn() {
        fun visit(link: String, own: String = "engbsb") = ReadLink.resolve(ReadLink.parse(link)!!, added, own, "engbsb", ::has)
        assertEquals(ReadLink.Visit(null, null), visit("compactbible://read/MAT/1"))
        assertEquals(ReadLink.Visit("esv", null), visit("compactbible://read/MAT/1?version=esv"))
        assertEquals(ReadLink.Visit("eng-kjv", null), visit("compactbible://read/TOB/1?version=KJVA"))
        // Asked for the reader's own: nothing to change.
        assertEquals(ReadLink.Visit(null, null), visit("compactbible://read/MAT/1?version=BSB"))
        // Not added: the reader's own, with the name as the link gave it.
        assertEquals(ReadLink.Visit(null, ReadLink.Missing.NotAdded("NRSV")), visit("compactbible://read/TOB/1?version=NRSV"))
        // Added, but hasn't the book.
        assertEquals(ReadLink.Visit(null, ReadLink.Missing.NoBook("BSB")), visit("compactbible://read/TOB/1?version=BSB", own = "esv"))
        // An id works too, after the short names.
        assertEquals(ReadLink.Visit("eng-kjv", null), visit("compactbible://read/TOB/1?version=eng-kjv"))
        // A reader whose own Bible is the ESV: a missing translation is read in the ESV, their own.
        assertEquals(ReadLink.Visit(null, ReadLink.Missing.NotAdded("NRSV")), visit("compactbible://read/MAT/1?version=NRSV", own = "esv"))
        assertEquals(ReadLink.Visit(null, ReadLink.Missing.NotAdded("NRSV")), visit("compactbible://read/TOB/1?version=NRSV", own = "eng-kjv"))
        // No translation chosen (the one chosen was removed): the BSB for the visit; for Tobit, which it hasn't, whatever's at hand.
        assertEquals(ReadLink.Visit("engbsb", ReadLink.Missing.NotAdded("NRSV")), visit("compactbible://read/MAT/1?version=NRSV", own = ""))
        assertEquals(ReadLink.Visit(null, ReadLink.Missing.NotAdded("NRSV")), visit("compactbible://read/TOB/1?version=NRSV", own = ""))
        // No translation named: their own, as always.
        assertEquals(ReadLink.Visit(null, null), visit("compactbible://read/MAT/1", own = "esv"))
    }
}
