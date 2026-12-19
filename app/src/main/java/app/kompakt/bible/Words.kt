package app.kompakt.bible

import android.content.res.Resources
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app's words, in the phone's language. Every sentence a reader sees is in res/values/strings_*.xml (English)
 * and beside it in each language the Kompakt itself comes in (values-pl, -de, -fr, -es, -it, -pt, -nl, -cs); none is
 * written in the Kotlin. Screens and the data layer alike ask here: `Words.of(R.string.x, …)`, or `Words.many` for a
 * sentence that changes with a number ("1 verse", "2 verses"; Polish and Czech have more forms than two).
 *
 * The phone's language is the app's: when it changes Android starts the screen again, and [resources], which are
 * the app's own, have already changed with it.
 */
object Words {
    /** Set when the app starts. Without it (a test that runs with no Android), the English files are read as they are. */
    @Volatile var resources: Resources? = null

    fun of(id: Int, vararg args: Any?): String {
        val r = resources ?: return English.of(id, args)
        return if (args.isEmpty()) r.getString(id) else r.getString(id, *args)
    }

    /** The form of the sentence that goes with [count], which isn't passed on to it: name it among [args] if it's shown. */
    fun many(id: Int, count: Int, vararg args: Any?): String {
        val r = resources ?: return English.many(id, count, args)
        return if (args.isEmpty()) r.getQuantityString(id, count) else r.getQuantityString(id, count, *args)
    }

    /**
     * For tests that run with no Android at all: the English words, read straight from the project's res/values. Never
     * reached on a phone, where [resources] is always set.
     */
    private object English {
        private val strings = HashMap<String, String>()
        private val plurals = HashMap<String, Map<String, String>>()
        private val names by lazy {
            val dir = File("src/main/res/values")
            val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            for (f in dir.listFiles { f -> f.name.endsWith(".xml") } ?: emptyArray()) {
                val root = builder.parse(f).documentElement
                val nodes = root.childNodes
                for (i in 0 until nodes.length) {
                    val e = nodes.item(i) as? org.w3c.dom.Element ?: continue
                    when (e.tagName) {
                        "string" -> strings[e.getAttribute("name")] = plain(e.textContent)
                        "plurals" -> plurals[e.getAttribute("name")] = (0 until e.childNodes.length).mapNotNull { e.childNodes.item(it) as? org.w3c.dom.Element }
                            .associate { it.getAttribute("quantity") to plain(it.textContent) }
                    }
                }
            }
            HashMap<Int, String>().also { ids ->
                for (kind in listOf("string", "plurals")) runCatching {
                    for (field in Class.forName("app.kompakt.bible.R\$$kind").fields) ids[field.getInt(null)] = field.name
                }
            }
        }

        /** Android's own escapes in a resource, undone: \' \" \n, and quotes round the whole. */
        private fun plain(s: String): String {
            val t = s.trim().let { if (it.length >= 2 && it.startsWith('"') && it.endsWith('"')) it.substring(1, it.length - 1) else it }
            val sb = StringBuilder(t.length)
            var i = 0
            while (i < t.length) {
                val c = t[i]
                if (c == '\\' && i + 1 < t.length) { sb.append(when (val n = t[i + 1]) { 'n' -> '\n'; 't' -> '\t'; else -> n }); i += 2 } else { sb.append(c); i++ }
            }
            return sb.toString()
        }

        private fun format(s: String, args: Array<out Any?>) = if (args.isEmpty()) s else String.format(s, *args)

        fun of(id: Int, args: Array<out Any?>): String = format(strings[names[id]] ?: "", args)

        fun many(id: Int, count: Int, args: Array<out Any?>): String =
            format(plurals[names[id]]?.let { it[if (count == 1) "one" else "other"] ?: it["other"] } ?: "", args)
    }
}
