package com.kubrobe.kubrocards.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The same spaced repetition as the Kubro Cards web app, so the widget, the web app and the sheet agree.
 * Box 0 = learning. Each "Knew it" moves a card up one box; "Didn't" sends it back to box 0.
 */
object Srs {
    val INTERVALS = intArrayOf(0, 1, 3, 7, 14, 30, 60) // days until the card comes back, per box
    const val REQUEUE_GAP = 3        // a missed card comes back after this many other cards
    const val MAX_SECONDS = 90.0     // idle time past this doesn't count as study
    const val THINK_SECONDS = 30L    // time counted before a flip
    const val AHEAD_COUNT = 10

    val ZONE: ZoneId = ZoneId.of("Asia/Tashkent")

    fun today(nowMillis: Long = System.currentTimeMillis()): String =
        Instant.ofEpochMilli(nowMillis).atZone(ZONE).toLocalDate().toString()

    fun addDays(ymd: String, n: Int): String = LocalDate.parse(ymd).plusDays(n.toLong()).toString()

    fun daysBetween(from: String, to: String): Int =
        (LocalDate.parse(to).toEpochDay() - LocalDate.parse(from).toEpochDay()).toInt()

    fun inDeck(card: Card, deck: String) = deck == "all" || card.deck == deck

    fun isDue(state: AppState, key: String, today: String): Boolean {
        val p = state.progress[key] ?: return true // new card
        return p.due.isEmpty() || p.due <= today
    }

    /** Due cards (oldest first), then new cards in sheet order — like the web app's session. */
    fun buildQueue(state: AppState, today: String): List<String> {
        val due = mutableListOf<Card>()
        val fresh = mutableListOf<Card>()
        for (c in state.cards) {
            if (!inDeck(c, state.deck)) continue
            val p = state.progress[c.key]
            if (p == null) fresh += c else if (p.due <= today) due += c
        }
        due.sortBy { state.progress[it.key]?.due ?: "" }
        return (due + fresh).map { it.key }.distinct()
    }

    /**
     * Keeps the queue in step with today's date and with changes from the sheet
     * (for example cards you reviewed in the web app), without losing missed cards that came back.
     */
    fun normalized(state: AppState, today: String): AppState {
        if (state.queueDay != today) {
            return state.copy(queue = buildQueue(state, today), queueDay = today, ahead = emptyList(), flipped = false)
        }
        val keys = state.cards.filter { inDeck(it, state.deck) }.map { it.key }.toSet()
        val kept = state.queue.filter { it in keys && (isDue(state, it, today) || it in state.ahead) }
        val extra = buildQueue(state, today).filter { it !in kept }
        val q = (kept + extra).distinct()
        val flipped = state.flipped && q.firstOrNull() == state.queue.firstOrNull()
        return state.copy(queue = q, flipped = flipped)
    }

    fun current(state: AppState): Card? = state.queue.firstNotNullOfOrNull { state.card(it) }

    fun flip(state: AppState, now: Long): AppState {
        val s = normalized(state, today(now))
        if (current(s) == null) return s
        return if (s.flipped) s.copy(flipped = false)
        else s.copy(flipped = true, flippedAt = now, shownAt = if (s.shownAt == 0L) now else s.shownAt)
    }

    /** Days until the card comes back if you tap "Knew it" now. */
    fun nextInterval(state: AppState, card: Card): Int {
        val box = min((state.progress[card.key]?.box ?: 0) + 1, INTERVALS.size - 1)
        return INTERVALS[box]
    }

    fun grade(state: AppState, knew: Boolean, now: Long): AppState {
        val t = today(now)
        val s = normalized(state, t)
        val card = current(s) ?: return s
        val key = card.key
        val p = s.progress[key] ?: Progress()
        val box = if (knew) min(p.box + 1, INTERVALS.size - 1) else 0
        val due = addDays(t, INTERVALS[box])
        val np = Progress(box, due, p.reviews + 1, p.knew + if (knew) 1 else 0, p.missed + if (knew) 0 else 1)

        // queue: drop this card; a missed card comes back after a few others
        val q = s.queue.dropWhile { it != key }.drop(1).toMutableList()
        if (!knew) q.add(min(REQUEUE_GAP, q.size), key)

        // study time: from when the card came up, but at most 30 s before the flip and 90 s in all
        val start = if (s.flippedAt > 0) max(s.shownAt, s.flippedAt - THINK_SECONDS * 1000) else s.shownAt
        val seconds = if (start > 0) ((now - start) / 1000.0).coerceIn(0.0, MAX_SECONDS) else 0.0

        return s.copy(
            progress = s.progress + (key to np),
            pendingReviews = s.pendingReviews + Review(card.deck, card.ko, knew, box, due, t),
            pendingStudy = addStudy(s.pendingStudy, t, seconds / 60.0),
            reviewDays = if (t in s.reviewDays) s.reviewDays else s.reviewDays + t,
            queue = q,
            flipped = false,
            shownAt = now,
            flippedAt = 0,
        )
    }

    private fun addStudy(list: List<StudyItem>, day: String, minutes: Double): List<StudyItem> {
        if (minutes <= 0) return list
        val last = list.lastOrNull()
        return if (last != null && last.date == day) list.dropLast(1) + last.copy(minutes = last.minutes + minutes)
        else list + StudyItem(date = day, minutes = minutes)
    }

    /** "Review ahead": the next cards that are not due yet, soonest first. */
    fun reviewAhead(state: AppState, now: Long): AppState {
        val t = today(now)
        val s = normalized(state, t)
        val later = s.cards.filter { inDeck(it, s.deck) && !isDue(s, it.key, t) }
            .sortedBy { s.progress[it.key]?.due ?: "" }
            .take(AHEAD_COUNT).map { it.key }
        return s.copy(queue = s.queue + later, ahead = s.ahead + later, flipped = false, shownAt = now, flippedAt = 0)
    }

    /** Rounds pending minutes to one decimal for the sheet, dropping tiny bits. */
    fun studyToSend(list: List<StudyItem>): List<StudyItem> =
        list.map { it.copy(minutes = (it.minutes * 10).roundToInt() / 10.0) }.filter { it.minutes > 0 }

    // ---------- numbers on the widget ----------

    fun minutesToday(state: AppState, today: String): Double =
        (state.minutes[today] ?: 0.0) + state.pendingStudy.filter { it.date == today }.sumOf { it.minutes }

    /** Study streak like the web app's Progress tab: today counts once you study; otherwise it ends yesterday. */
    fun streak(state: AppState, today: String): Pair<Int, Boolean> {
        val active = HashSet<String>()
        active += state.activeDays
        active += state.reviewDays
        state.pendingReviews.forEach { active += it.at }
        state.minutes.forEach { (d, m) -> if (m > 0) active += d }
        state.pendingStudy.forEach { if (it.minutes > 0) active += it.date }
        var d = if (today in active) today else addDays(today, -1)
        var n = 0
        while (d in active) { n++; d = addDays(d, -1) }
        return n to (today in active)
    }

    fun daysToIncheon(state: AppState, today: String): Int =
        runCatching { daysBetween(today, state.arrival) }.getOrDefault(0)

    data class Counts(val due: Int, val fresh: Int, val tomorrow: Int)

    fun counts(state: AppState, today: String): Counts {
        var due = 0; var fresh = 0; var tomorrow = 0
        val tmr = addDays(today, 1)
        for (c in state.cards) {
            if (!inDeck(c, state.deck)) continue
            val p = state.progress[c.key]
            when {
                p == null -> fresh++
                p.due <= today -> due++
                p.due == tmr -> tomorrow++
            }
        }
        return Counts(due, fresh, tomorrow)
    }

    /** Puts a fresh copy from the sheet in place, keeping local reviews the sheet hasn't seen yet. */
    fun applyServer(state: AppState, data: ServerData, summary: ServerSummary?, now: Long): AppState {
        val progress = data.progress.toMutableMap()
        val days = data.days.toMutableList()
        for (r in state.pendingReviews) {
            val k = "${r.deck}|${r.ko}"
            val old = progress[k] ?: Progress()
            progress[k] = Progress(r.box, r.due, old.reviews + 1, old.knew + if (r.knew) 1 else 0, old.missed + if (r.knew) 0 else 1)
            if (r.at !in days) days += r.at
        }
        val merged = state.copy(
            cards = data.cards,
            progress = progress,
            reviewDays = days,
            minutes = summary?.minutes ?: state.minutes,
            activeDays = summary?.active ?: state.activeDays,
            arrival = summary?.arrival?.takeIf { it.length == 10 } ?: state.arrival,
            goal = summary?.goal?.takeIf { it > 0 } ?: state.goal,
            lastSyncAt = now,
            lastError = null,
        )
        return normalized(merged, today(now))
    }
}
