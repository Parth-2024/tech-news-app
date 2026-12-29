package com.parth.technews.data

import java.text.Normalizer
import java.util.Locale

/** A story that matches. [snippet] is the sentence with the word, when the headline doesn't have it. */
data class Hit(val story: Story, val snippet: String?)

/** Matches from one edition. A null [date] holds saved stories whose edition is no longer on the phone. */
data class HitDay(val date: String?, val hits: List<Hit>)

private val Word = Regex("[\\p{L}\\p{N}]+")
private val Accents = Regex("\\p{M}+")
private val SentenceEnd = Regex("(?<=[.!?])\\s+|\\n+")

/** The words of [text] without accents, with their capitals. */
fun words(text: String): List<String> =
    Word.findAll(Normalizer.normalize(text, Normalizer.Form.NFD).replace(Accents, "")).map { it.value }.toList()

fun searchWords(text: String): List<String> = words(text.lowercase(Locale.ROOT))

/** Short words must match exactly, or "AI" would find "aim". Longer ones match how a word starts. */
private fun List<String>.has(wanted: String) = any { if (wanted.length < 3) it == wanted else it.startsWith(wanted) }

/** Finds stories that have every word of [query]. Newest day first, headline matches first within a day. */
fun search(query: String, editions: List<Edition>, saved: List<Story>): List<HitDay> {
    val wanted = searchWords(query)
    if (wanted.isEmpty()) return emptyList()
    fun hits(stories: List<Story>) = stories.mapNotNull { story ->
        val headline = searchWords(story.headline)
        if (wanted.all(headline::has)) return@mapNotNull Hit(story, null)
        val all = headline + searchWords("${story.summary} ${story.why} ${story.topic} ${story.links.joinToString(" ") { it.name }}")
        if (!wanted.all(all::has)) return@mapNotNull null
        val missing = wanted.filterNot(headline::has)
        Hit(story, (story.summary.split(SentenceEnd) + story.why).firstOrNull { sentence -> searchWords(sentence).let { words -> missing.any(words::has) } })
    }.sortedBy { it.snippet != null || !wanted.all(searchWords(it.story.headline)::has) }

    val inEditions = editions.flatMapTo(HashSet()) { edition -> edition.stories.map { it.id } }
    return (editions.map { HitDay(it.edition, hits(it.stories)) } + HitDay(null, hits(saved.filter { it.id !in inEditions }))).filter { it.hits.isNotEmpty() }
}
