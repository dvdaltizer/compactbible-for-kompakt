package app.kompakt.bible.data

import android.content.Context
import app.kompakt.bible.R
import app.kompakt.bible.Words
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Chapters [from]..[to] of one book: "Genesis 1–3"; or only verses [first]..[last] of chapter [from]: "Matthew 1:1–17". */
data class Reading(val book: String, val from: Int, val to: Int, val first: Int = 0, val last: Int = 0) {
    /** "1–3", "1" or "1:1–17". */
    val numbers get() = when { first > 0 -> "$from" + verses(first, last); to > from -> "$from–$to"; else -> "$from" }
    fun label(name: String = Canon.name(book)) = (if (to > from) name else Canon.single(name, book)) + " " + numbers
}

/**
 * One chapter of a plan's day, as the reader goes through it: whole, or only its verses [first]..[last] where the plan
 * splits it. [toEnd]: the plan reads no more of the chapter after these, so they run to its end, whatever number the
 * last verse has in the translation being read (a Psalm's title is verse 1 in some, so each verse is one more).
 */
data class Passage(val book: String, val chapter: Int, val first: Int = 0, val last: Int = 0, val toEnd: Boolean = true) {
    /** Only some of the chapter. */
    val part get() = first > 0
    /** ":1–17" after the chapter's number, or nothing when it's whole. */
    val verses get() = if (part) verses(first, last) else ""
}

private fun verses(first: Int, last: Int) = if (last > first) ":$first–$last" else ":$first"

/**
 * A reading plan: [days] days of chapters, or of parts of them. Most are made from the books in order, split evenly so every plan is complete
 * and even; a few are laid out day by day (PlanDays.kt). Plans go at your own pace: the next day is the first one not
 * yet read, with no catching up to do.
 */
class Plan(val id: String, val nameId: Int, val aboutId: Int, val days: Int,
           /** Its publisher's own notice, kept in their words, where they ask for it. */
           val notice: String? = null,
           private val make: () -> List<List<Reading>>) {
    /** Its name and the line about it, in the phone's language as it is now. */
    val name: String get() = Words.of(nameId)
    val about: String get() = Words.of(aboutId)

    private val schedule: List<List<Reading>> by lazy(make)

    fun day(n: Int): List<Reading> = schedule.getOrElse(n - 1) { emptyList() }

    /** Where the plan's last reading from each chapter it splits ends: "MAT 1" to 25. */
    private val ends: Map<Pair<String, Int>, Int> by lazy {
        schedule.flatten().filter { it.first > 0 }.groupBy { it.book to it.from }.mapValues { (_, l) -> l.maxOf { it.last } }
    }

    /** Whether it splits chapters by verse (the Navigators', and those cut at headings), so that a day can't be read by whole chapters. */
    val splits: Boolean get() = ends.isNotEmpty()

    /** Day [n]'s chapters one by one, in the order they're read: the reader goes through these, and stops at the last. */
    fun passages(n: Int): List<Passage> = day(n).flatMap { r ->
        if (r.first > 0) listOf(Passage(r.book, r.from, r.first, r.last, toEnd = r.last == ends[r.book to r.from]))
        else (r.from..r.to).map { Passage(r.book, it) }
    }

    /** [passages]' books and chapters alone. */
    fun chapters(n: Int): List<Pair<String, Int>> = passages(n).map { it.book to it.chapter }

    /** Day [n] on one line, a book's chapters together: "Psalms 6, 8–10, 14", "2 Samuel 5, 1 Chronicles 11–12". */
    fun line(n: Int, name: (String) -> String = Canon::name): String = lineOf(day(n), name)

    companion object {
        private val all = Canon.protestant.map { it.code }
        private val ot = all.take(39)
        private val nt = all.drop(39)

        // Ids are kept on the phone with what's been read: never change one. ("year2" is Old and New Together.)
        val list = listOf(
            Plan("year", R.string.plans_bible_in_a_year, R.string.plans_bible_in_a_year_about, 365, make = inOrder(365, all)),
            Plan("chronological", R.string.plans_chronological, R.string.plans_chronological_about, 365, make = written(PlanDays.CHRONOLOGICAL)),
            Plan("twoyears", R.string.plans_bible_in_2_years, R.string.plans_bible_in_2_years_about, 730, make = woven(730)),
            Plan("threeyears", R.string.plans_bible_in_3_years, R.string.plans_bible_in_3_years_about, 1095, make = woven(1095)),
            Plan("year2", R.string.plans_old_and_new_together, R.string.plans_old_and_new_together_about, 365, make = inOrder(365, ot, nt)),
            Plan("mcheyne", R.string.plans_mcheyne, R.string.plans_mcheyne_about, 365, make = written(PlanDays.MCHEYNE)),
            Plan("navigators", R.string.plans_navigators, R.string.plans_navigators_about, 300, notice = NAVIGATORS_NOTICE, make = written(PlanDays.NAVIGATORS)),
            Plan("nt90", R.string.plans_new_testament_90_days, R.string.plans_new_testament_90_days_about, 90, make = inOrder(90, nt)),
            Plan("nt300", R.string.plans_new_testament_300_days, R.string.plans_new_testament_300_days_about, 300, make = written(PlanDays.NEW_TESTAMENT_300)),
            Plan("gospels", R.string.plans_gospels_30_days, R.string.plans_gospels_30_days_about, 30, make = inOrder(30, listOf("MAT", "MRK", "LUK", "JHN"))),
            Plan("psalms", R.string.plans_psalms_30_days, R.string.plans_psalms_30_days_about, 30, make = inOrder(30, listOf("PSA"))),
            Plan("proverbs", R.string.plans_proverbs_month, R.string.plans_proverbs_month_about, 31, make = inOrder(31, listOf("PRO"))),
            Plan("paul", R.string.plans_pauls_letters_30_days, R.string.plans_pauls_letters_30_days_about, 30,
                make = inOrder(30, listOf("ROM", "1CO", "2CO", "GAL", "EPH", "PHP", "COL", "1TH", "2TH", "1TI", "2TI", "TIT", "PHM"))),
        )

        /** The Navigators' terms: free to pass on for non-commercial use with this kept on it, word for word. */
        const val NAVIGATORS_NOTICE = "©2005 by The Navigators. All Rights Reserved. Adapted from The Discipleship Journal Bible Reading Plan."

        fun byId(id: String) = list.firstOrNull { it.id == id }

        private fun chaptersOf(books: List<String>) = books.flatMap { code -> (1..Canon.book(code)!!.chapters).map { code to it } }

        /** Each list of books in order, split evenly over [days]; a day has a part of each, one after the other. */
        private fun inOrder(days: Int, vararg tracks: List<String>): () -> List<List<Reading>> = {
            val perTrack = tracks.map { split(chaptersOf(it), days) }
            List(days) { d -> perTrack.flatMap { it[d] } }
        }

        /** The two Testaments woven into one, each at the pace that has them end together, then split evenly over [days]. */
        private fun woven(days: Int): () -> List<List<Reading>> = { split(weave(chaptersOf(ot), chaptersOf(nt)), days) }

        /** Laid out a line a day, as PlanDays has them. */
        private fun written(text: String): () -> List<List<Reading>> = { text.lines().filter { it.isNotBlank() }.map(::readings) }

        /** One day's line: "2SA5 1CH11-12 PSA20", "PSA6,8-10,14" or "MAT1:1-17 PSA1". Every book's code is three characters. */
        internal fun readings(line: String): List<Reading> = line.trim().split(' ').flatMap { part ->
            val book = part.take(3)
            part.drop(3).split(',').map { r ->
                val ends = r.substringAfter(':').split('-').map { it.toInt() }
                if (':' in r) r.substringBefore(':').toInt().let { Reading(book, it, it, ends.first(), ends.last()) }
                else Reading(book, ends.first(), ends.last())
            }
        }

        /**
         * Two runs of chapters as one: each chapter placed at its share of the way through its own run, so both end
         * together, [a]'s last chapter just before [b]'s (Malachi 4, then Revelation 22).
         */
        internal fun weave(a: List<Pair<String, Int>>, b: List<Pair<String, Int>>): List<Pair<String, Int>> =
            (a.mapIndexed { i, c -> (i + 1.0) / a.size to c } + b.mapIndexed { i, c -> (i + 1.0) / b.size to c })
                .sortedBy { it.first }.map { it.second }

        /** [items] into [days] even parts, each joined into readings by book. */
        internal fun split(items: List<Pair<String, Int>>, days: Int): List<List<Reading>> = List(days) { d ->
            val part = items.subList(d * items.size / days, (d + 1) * items.size / days)
            val out = mutableListOf<Reading>()
            for ((book, ch) in part) {
                val last = out.lastOrNull()
                if (last != null && last.book == book && last.to == ch - 1) out[out.lastIndex] = last.copy(to = ch) else out += Reading(book, ch, ch)
            }
            out
        }

        /** [readings] on one line, readings of the same book after each other named once: "Psalms 6, 8–10, 14". */
        fun lineOf(readings: List<Reading>, name: (String) -> String = Canon::name): String {
            val groups = mutableListOf<MutableList<Reading>>()
            for (r in readings) if (groups.lastOrNull()?.first()?.book == r.book) groups.last() += r else groups += mutableListOf(r)
            return groups.joinToString(", ") { g ->
                if (g.size == 1) g.single().label(name(g.single().book))
                else name(g.first().book) + " " + g.joinToString(", ") { it.numbers }
            }
        }
    }
}

@Serializable
data class PlanProgress(val id: String, val started: Long = System.currentTimeMillis(), val done: Set<Int> = emptySet()) {
    /** The first day not yet read, or null when the plan is finished. */
    fun next(plan: Plan): Int? = (1..plan.days).firstOrNull { it !in done }
}

/** The plans being followed, kept on the phone (files/plans.json). */
class PlanStore(context: Context) {
    private val file = File(context.filesDir, "plans.json")
    private val json = Json { ignoreUnknownKeys = true }
    val active = MutableStateFlow(runCatching { json.decodeFromString<List<PlanProgress>>(file.readText()) }.getOrDefault(emptyList()))

    private fun save(list: List<PlanProgress>) {
        active.value = list
        // To one side first, as saved.json is: a crash halfway through must not lose every plan.
        val tmp = File(file.path + ".tmp")
        runCatching {
            tmp.writeText(json.encodeToString(kotlinx.serialization.builtins.ListSerializer(PlanProgress.serializer()), list))
            tmp.renameTo(file)
        }.onFailure { tmp.delete() }
    }

    fun progress(id: String) = active.value.firstOrNull { it.id == id }
    fun start(id: String) { if (progress(id) == null) save(active.value + PlanProgress(id)) }
    fun stop(id: String) = save(active.value.filterNot { it.id == id })
    fun mark(id: String, day: Int, read: Boolean) = save(active.value.map {
        if (it.id != id) it else it.copy(done = if (read) it.done + day else it.done - day)
    })
}
