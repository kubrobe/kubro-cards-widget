package com.kubrobe.kubrocards.core

import kotlinx.serialization.Serializable

/** One flashcard, exactly as Kubro Cards (the Apps Script web app) sends it. */
@Serializable
data class Card(
    val deck: String,            // "tracker" (Vocab tab) or "survival" (Survival deck tab)
    val ko: String,
    val en: String = "",
    val ex: String = "",         // example sentence in Korean
    val exEn: String = "",       // example sentence in English (survival deck only)
    val topic: String = "",
    val week: Int = 0,
    val status: String = "",
) {
    val key: String get() = "$deck|$ko"
}

/** Spaced-repetition state of one card (the "Card progress" tab). */
@Serializable
data class Progress(
    val box: Int = 0,
    val due: String = "",        // yyyy-MM-dd, Tashkent day
    val reviews: Int = 0,
    val knew: Int = 0,
    val missed: Int = 0,
)

/** A review made on the widget that hasn't reached the sheet yet. Same shape the web app sends. */
@Serializable
data class Review(
    val deck: String,
    val ko: String,
    val knew: Boolean,
    val box: Int,
    val due: String,
    val at: String,
)

/** Minutes studied, for the "Study log" tab. */
@Serializable
data class StudyItem(
    val date: String,
    val activity: String = "Flashcards",
    val minutes: Double,
    val count: Int = 0,
    val note: String = "Timed on the Kubro Cards widget",
)

/** Everything the widget and app show, cached on the phone so the widget works offline. */
@Serializable
data class AppState(
    val cards: List<Card> = emptyList(),
    val progress: Map<String, Progress> = emptyMap(),
    val reviewDays: List<String> = emptyList(),     // days with card reviews (Card log tab)
    val minutes: Map<String, Double> = emptyMap(),  // minutes per day, all sources (Study log tab)
    val activeDays: List<String> = emptyList(),     // any study at all (cards, quizzes, minutes)
    val arrival: String = "2027-02-20",             // landing in Incheon (Roadmap tab)
    val goal: Int = 25,                             // daily minutes goal (Roadmap tab)
    val pendingReviews: List<Review> = emptyList(),
    val pendingStudy: List<StudyItem> = emptyList(),
    val queue: List<String> = emptyList(),          // card keys, current card first
    val queueDay: String = "",
    val ahead: List<String> = emptyList(),          // cards pulled forward with "Review ahead"
    val flipped: Boolean = false,
    val shownAt: Long = 0,
    val flippedAt: Long = 0,
    val deck: String = "all",                       // all / tracker / survival
    val lastSyncAt: Long = 0,
    val lastError: String? = null,
) {
    fun card(key: String): Card? = cards.firstOrNull { it.key == key }
}

@Serializable
data class SyncRequest(
    val key: String,
    val action: String,
    val reviews: List<Review>,
    val study: List<StudyItem>,
)

@Serializable
data class ServerData(
    val cards: List<Card> = emptyList(),
    val progress: Map<String, Progress> = emptyMap(),
    val days: List<String> = emptyList(),
    val today: String = "",
)

@Serializable
data class ServerSummary(
    val minutes: Map<String, Double> = emptyMap(),
    val active: List<String> = emptyList(),
    val arrival: String = "",
    val goal: Int = 0,
)

@Serializable
data class SyncResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val data: ServerData? = null,
    val summary: ServerSummary? = null,
)
