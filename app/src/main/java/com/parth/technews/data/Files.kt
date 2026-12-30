package com.parth.technews.data

import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The files the nightly job publishes. Unknown fields are ignored so the job can add some later. */
val FileJson = Json { ignoreUnknownKeys = true }

@Serializable
data class Edition(
    val schema: Int,
    val edition: String,
    val stories: List<Story>,
    /** A recording of only the headlines being read aloud. */
    @SerialName("headlines_audio") val headlinesAudio: String? = null,
    /** Big news added in the evening. Empty on most days. */
    val evening: List<Story> = emptyList(),
) {
    /** The evening update first, because it is newer, then the morning's stories. */
    val all: List<Story> get() = evening + stories

    /** Names the headlines recording in the player. */
    val headlinesId: String get() = "headlines-$edition"
}

/** The dates of the editions that can still be downloaded. */
@Serializable
data class EditionIndex(
    val schema: Int,
    val editions: List<String>,
    /** Those with an evening update. */
    val evenings: List<String> = emptyList(),
)

@Serializable
data class Story(
    val id: String,
    val headline: String,
    val summary: String,
    val why: String,
    val topic: String,
    val source: String,
    val url: String,
    @SerialName("published_at") val publishedAt: String,
    /** The publisher's photo, at the publisher's address. */
    val image: String? = null,
    val sources: List<Source> = emptyList(),
    /** A recording of the story being read aloud, made by an AI voice. */
    val audio: String? = null,
    @SerialName("audio_seconds") val audioSeconds: Int? = null,
    /** Technical words in this story and what they mean, in the order they appear. */
    val terms: List<Term> = emptyList(),
    /** The stories that this one continues, oldest first. */
    val earlier: List<Telling> = emptyList(),
) {
    /** Every article behind this story. Older files name only one. */
    val links: List<Source> get() = sources.ifEmpty { listOf(Source(source, url)) }
}

@Serializable
data class Term(val term: String, val meaning: String)

/** One story in a timeline. [day] is the edition it was in, like 2026-12-29. */
@Serializable
data class Telling(val id: String, val day: String, val headline: String)

/**
 * Every story about the same affair as [story], oldest first, itself included. Empty when there is only this one.
 * [editions] are those the reader can see, so an old or saved story also shows what came after it.
 */
fun timelineOf(story: Story, editions: List<Edition>): List<Telling> {
    val told = editions.flatMap { edition -> edition.all.map { edition.edition to it } }
    val (day, here) = told.find { it.second.id == story.id } ?: (story.publishedAt.take(10) to story)
    val later = told.filter { (_, other) -> other.earlier.any { it.id == story.id } }
    val all = here.earlier.ifEmpty { story.earlier } + Telling(story.id, day, story.headline) +
        later.flatMap { (its, other) -> other.earlier + Telling(other.id, its, other.headline) }
    return all.distinctBy { it.id }.sortedBy { it.day }.takeIf { it.size > 1 }.orEmpty()
}

@Serializable
data class Source(val name: String, val url: String)

@Serializable
data class ModelGuide(
    val schema: Int,
    @SerialName("checked_at") val checkedAt: String,
    val credit: Credit,
    val fields: List<ModelField>,
    /** Every model shown in [fields], once. Empty in a guide saved by an older version. */
    val compare: List<RankedModel> = emptyList(),
)

@Serializable
data class Credit(val name: String, val license: String, val url: String)

@Serializable
data class ModelField(
    val id: String,
    val name: String,
    val about: String,
    @SerialName("ranking_date") val rankingDate: String,
    @SerialName("source_url") val sourceUrl: String,
    val top: List<AiModel>,
    /** The date of the older ranking that the changes are measured from. */
    @SerialName("compared_to") val comparedTo: String? = null,
    @SerialName("best_open") val bestOpen: AiModel? = null,
    /** The best ranked models known to cost money, or sold in paid plans with free use not promised. */
    val paid: List<AiModel> = emptyList(),
    /** The best ranked models known to be in an app's free plan. */
    val free: List<AiModel> = emptyList(),
    /** Said when [free] is empty. */
    @SerialName("no_free") val noFree: String? = null,
)

@Serializable
data class AiModel(
    val name: String,
    val rank: Int,
    val license: String,
    val open: Boolean,
    val maker: String,
    val app: String? = null,
    @SerialName("app_url") val appUrl: String? = null,
    @SerialName("plans_url") val plansUrl: String? = null,
    /** Null means nobody has checked. Never show that as "paid". */
    @SerialName("free_plan") val freePlan: Boolean? = null,
    @SerialName("plans_checked") val plansChecked: String? = null,
    /** "paid" or "free". Null when that isn't confirmed. */
    val access: String? = null,
    /** What using this model costs, such as "ChatGPT Plus, ₹1,999 a month". Null when nobody has checked. */
    val cost: String? = null,
    @SerialName("cost_note") val costNote: String? = null,
    /** When the job last read the price in [cost] on the maker's page. */
    @SerialName("price_checked") val priceChecked: String? = null,
    /** The price before the change on [priceChanged], for a month after it. */
    @SerialName("price_was") val priceWas: String? = null,
    @SerialName("price_changed") val priceChanged: String? = null,
    /** The page shows something else, or couldn't be read for two weeks. */
    @SerialName("price_unsure") val priceUnsure: Boolean = false,
    /** Places gained since [ModelField.comparedTo], or lost if negative. Null when unknown. */
    val change: Int? = null,
    /** Not in the ranking of [ModelField.comparedTo]. */
    @SerialName("new") val isNew: Boolean = false,
)

/** [ranks] is by [ModelField.id]. A field that's missing doesn't have the model in its first 100 places. */
@Serializable
data class RankedModel(val model: AiModel, val ranks: Map<String, Int>)

/** The model called [name] in the list to compare. */
fun ModelGuide.ranked(name: String?): RankedModel? = compare.find { it.model.name == name }

/** The fields where [it] has its best rank, with that rank. Null when it isn't ranked anywhere. */
fun ModelGuide.bestAt(it: RankedModel): Pair<List<ModelField>, Int>? {
    val best = it.ranks.values.minOrNull() ?: return null
    return fields.filter { field -> it.ranks[field.id] == best } to best
}

/** Two models to start a comparison with: [first], or the field's best, next to the best of the others in [field]. */
fun ModelGuide.startPair(field: ModelField, first: String? = null): Pair<String, String>? {
    val inOrder = compare.filter { field.id in it.ranks }.sortedBy { it.ranks[field.id] } + compare.filter { field.id !in it.ranks }
    val left = ranked(first) ?: inOrder.firstOrNull() ?: return null
    val right = inOrder.firstOrNull { it != left } ?: return null
    return left.model.name to right.model.name
}

/** The paid list. A guide saved by an older version has none, so its top three fill in until the next download. */
val ModelField.paidModels: List<AiModel>
    get() = paid.ifEmpty { top.filter { it.access == "paid" } }

/** Models in the top three that nobody could confirm as paid or free, so the best ranked ones never vanish. */
val ModelField.unconfirmed: List<AiModel>
    get() = top.filter { it.access == null }

/** The biggest stories from Monday to the Sunday [week], in order. */
@Serializable
data class WeekRecap(val schema: Int, val week: String, val stories: List<WeekStory>) {
    val monday: String get() = LocalDate.parse(week).minusDays(6).toString()
}

@Serializable
data class WeekStory(val day: String, val recap: String, val story: Story)

/** The best ranked model in the top 10 that moved in each field, from the ranking a week or more earlier. */
fun ModelGuide.moves(): List<Pair<ModelField, AiModel>> = fields.mapNotNull { field ->
    (field.top + field.paid + field.free).filter { it.rank <= 10 && (it.isNew || (it.change ?: 0) != 0) }.minByOrNull { it.rank }?.let { field to it }
}

/** The newest version of this app. [url] is where to download it. */
@Serializable
data class AppUpdate(
    val schema: Int,
    @SerialName("version_code") val versionCode: Int,
    @SerialName("version_name") val versionName: String,
    val url: String,
    val notes: String = "",
)

/** Every topic the nightly job uses, for picking favourites. */
val AllTopics = listOf("AI", "Security", "Gadgets", "Software", "Business", "Policy", "Science", "Energy", "Other")

/** The topics these stories cover, in the order they first appear, with "Other" last. */
fun topicsOf(stories: List<Story>): List<String> = stories.map { it.topic }.distinct().sortedBy { it == "Other" }
