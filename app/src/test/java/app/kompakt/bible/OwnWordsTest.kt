package app.kompakt.bible

import app.kompakt.bible.data.BookInfo
import app.kompakt.bible.data.Ref
import app.kompakt.bible.ui.COMMON_TOPICS
import app.kompakt.bible.ui.referenceInOwnWords
import app.kompakt.bible.ui.topicInOwnWords
import app.kompakt.bible.ui.topicName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Searching in the reader's own language: topics by the names the app gives them there, references by a Bible's own book names. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class OwnWordsTest {
    private val languages = listOf("pl", "de", "fr", "es", "it", "pt", "nl", "cs")

    /**
     * The index of topics is English. In every other language, typing a topic's name as the Topics screen shows it must
     * find that topic and no other: so no two topics may share a name in any language.
     */
    @Test fun everyTopicsNameFindsItsOwnTopicInEveryLanguage() {
        for (language in languages) {
            RuntimeEnvironment.setQualifiers("+$language")
            Words.resources = RuntimeEnvironment.getApplication().resources
            for ((english, label) in COMMON_TOPICS) {
                val name = Words.of(label)
                assertEquals("$language: \"$name\" should find $english", english.lowercase(), topicInOwnWords(name))
                assertEquals(english.lowercase(), topicInOwnWords("  ${name.uppercase()} "))
                assertEquals(name.lowercase(), topicName(english.lowercase()))
            }
            assertNull(topicInOwnWords("zzz"))
        }
    }

    @Test fun inEnglishATopicIsItsOwnName() {
        RuntimeEnvironment.setQualifiers("+en")
        Words.resources = RuntimeEnvironment.getApplication().resources
        assertEquals("worry", topicInOwnWords("Worry"))
        assertEquals("worry", topicName("worry"))
        assertEquals("the trinity", topicName("the trinity"))
    }

    @Test fun aReferenceByABiblesOwnBookNames() {
        fun book(code: String, name: String, long: String = name) = BookInfo(code, name, long, 50, "")
        val books = listOf(book("JHN", "John"), book("JOS", "Joshua"), book("1JN", "1 John"), book("PSA", "Psalms"),
            book("JHN", "Jana", "Ewangelia według św. Jana"), book("JOS", "Jozuego"), book("1JN", "1 Jana"), book("MAT", "Mateusza"), book("PSA", "Psalmów"),
            book("JHN", "Johannes"), book("GEN", "1. Mose"))
        assertEquals(Ref("JHN", 3, 16, 16), referenceInOwnWords("Jana 3,16", books))
        assertEquals(Ref("JHN", 3, 16, 18), referenceInOwnWords("jana 3:16-18", books))
        assertEquals(Ref("JHN", 3, 0, 0), referenceInOwnWords("Johannes 3", books))
        assertEquals(Ref("1JN", 2, 1, 1), referenceInOwnWords("1 Jana 2,1", books))
        assertEquals(Ref("MAT", 5, 0, 0), referenceInOwnWords("Mat 5", books))
        assertEquals(Ref("GEN", 1, 1, 1), referenceInOwnWords("1. Mose 1,1", books))
        assertEquals(Ref("JHN", 1, 0, 0), referenceInOwnWords("Ewangelia według św. Jana 1", books))
        // "Jo" begins John, Joshua, Johannes and Jozuego: more than one book, so it's nobody's.
        assertNull(referenceInOwnWords("Jo 3", books))
        assertNull(referenceInOwnWords("love 3", books))
        assertNull(referenceInOwnWords("Jana", books))
    }
}
