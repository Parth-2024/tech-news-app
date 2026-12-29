package com.parth.technews.data

/** A story that mentions names the reader follows. */
data class Mention(val story: Story, val names: List<String>)

const val MAX_FOLLOWED = 20

/** Offered in the Follow sheet. */
val SuggestedNames = listOf("Nvidia", "Apple", "Google", "Microsoft", "OpenAI", "Android", "iPhone", "Samsung", "Meta", "Tesla", "Amazon", "WhatsApp")

/** What to keep of a typed name, or null if there is nothing to look for. */
fun cleanName(typed: String): String? = typed.trim().replace(Regex("\\s+"), " ").take(40).takeIf { words(it).isNotEmpty() }

/**
 * The [followed] names in this story's headline or summary, as whole words. In the story, a name must have a capital or a
 * digit, as names do, so "Arm" doesn't find "arm". How the reader typed it doesn't matter.
 */
fun Story.mentions(followed: Collection<String>): List<String> {
    if (followed.isEmpty()) return emptyList()
    val written = words(headline) + "" + words(summary)
    val plain = written.map { it.lowercase() }
    return followed.filter { name ->
        val wanted = words(name).map { it.lowercase() }
        wanted.isNotEmpty() && (0..plain.size - wanted.size).any { at ->
            wanted.indices.all { plain[at + it] == wanted[it] || it == wanted.lastIndex && plain[at + it] == wanted[it] + "s" } &&
                wanted.indices.any { i -> written[at + i].any { !it.isLowerCase() } }
        }
    }.sortedBy { it.lowercase() }
}

/** Where a story goes in the list. */
enum class Place { Followed, Topic, Rest }

fun Story.place(favourites: Set<String>, followed: Set<String>): Place = when {
    mentions(followed).isNotEmpty() -> Place.Followed
    topic in favourites -> Place.Topic
    else -> Place.Rest
}

/** Stories on followed names first, then favourite topics. Otherwise the order stays. */
fun yoursFirst(stories: List<Story>, favourites: Set<String>, followed: Set<String>): List<Story> = stories.sortedBy { it.place(favourites, followed) }
