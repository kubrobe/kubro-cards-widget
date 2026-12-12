package com.kubrobe.kubrocards.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class SrsTest {
    // 2026-12-12 10:00 in Tashkent
    private val now = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, Srs.ZONE).toInstant().toEpochMilli()
    private val today = "2026-12-12"
    private fun card(ko: String, deck: String = "tracker") = Card(deck = deck, ko = ko, en = "en-$ko")

    private fun base() = AppState(
        cards = listOf(card("가"), card("나"), card("다"), card("라"), card("마"), card("바", "survival")),
        progress = mapOf(
            "tracker|나" to Progress(box = 2, due = "2026-12-10"),
            "tracker|다" to Progress(box = 3, due = "2026-12-20"),
        ),
    )

    @Test fun queueHasDueThenNew() {
        val s = Srs.normalized(base(), today)
        assertEquals(listOf("tracker|나", "tracker|가", "tracker|라", "tracker|마", "survival|바"), s.queue)
        assertEquals(today, s.queueDay)
    }

    @Test fun deckFilter() {
        val s = Srs.normalized(base().copy(deck = "survival"), today)
        assertEquals(listOf("survival|바"), s.queue)
    }

    @Test fun knewMovesUpABox() {
        var s = Srs.flip(base(), now)
        assertTrue(s.flipped)
        s = Srs.grade(s, knew = true, now = now + 5000)
        assertEquals(Progress(box = 3, due = "2026-12-19", reviews = 1, knew = 1), s.progress["tracker|나"])
        assertEquals("tracker|가", s.queue.first())
        assertFalse(s.flipped)
        assertEquals(1, s.pendingReviews.size)
        assertEquals(Review("tracker", "나", true, 3, "2026-12-19", today), s.pendingReviews[0])
    }

    @Test fun missedCardComesBackAfterThree() {
        var s = Srs.normalized(base(), today)
        s = Srs.grade(Srs.flip(s, now), knew = false, now = now + 3000)
        assertEquals(Progress(box = 0, due = today, reviews = 1, missed = 1), s.progress["tracker|나"])
        assertEquals(listOf("tracker|가", "tracker|라", "tracker|마", "tracker|나", "survival|바"), s.queue)
        // it stays in the queue after normalizing, because it is due today
        assertEquals(s.queue, Srs.normalized(s, today).queue)
    }

    @Test fun studyTimeIsCappedAndCountedFromFlip() {
        // card shown long ago, flipped now, graded 20 s later: 30 s before flip + 20 s = 50 s
        var s = base().copy(shownAt = now - 3_600_000)
        s = Srs.flip(Srs.normalized(s, today), now)
        s = Srs.grade(s, true, now + 20_000)
        assertEquals(50.0 / 60.0, s.pendingStudy.single().minutes, 1e-9)
        // next card: graded after 10 minutes -> capped at 90 s, merged into the same day
        s = Srs.flip(s, now + 20_000 + 590_000)
        s = Srs.grade(s, false, now + 20_000 + 600_000)
        assertEquals((50.0 + 40.0) / 60.0, s.pendingStudy.single().minutes, 1e-9)
    }

    @Test fun newDayRebuildsQueue() {
        var s = Srs.normalized(base(), today)
        s = Srs.grade(Srs.flip(s, now), true, now + 1000) // 나 -> due 12-19
        val tomorrow = Srs.normalized(s, "2026-12-13")
        assertEquals("2026-12-13", tomorrow.queueDay)
        assertFalse("tracker|나" in tomorrow.queue)
    }

    @Test fun streakCountsBackFromTodayOrYesterday() {
        val s = base().copy(activeDays = listOf("2026-12-10", "2026-12-11"))
        assertEquals(2 to false, Srs.streak(s, today))
        val s2 = s.copy(pendingReviews = listOf(Review("tracker", "가", true, 1, "2026-12-13", today)))
        assertEquals(3 to true, Srs.streak(s2, today))
    }

    @Test fun countdownAndMinutes() {
        val s = base().copy(minutes = mapOf(today to 10.0), pendingStudy = listOf(StudyItem(today, minutes = 2.5)))
        assertEquals(70, Srs.daysToIncheon(s, today))
        assertEquals(12.5, Srs.minutesToday(s, today), 1e-9)
    }

    @Test fun serverCopyKeepsUnsentReviews() {
        var s = Srs.normalized(base(), today)
        s = Srs.grade(Srs.flip(s, now), true, now + 1000)
        val server = ServerData(cards = base().cards, progress = mapOf("tracker|나" to Progress(box = 2, due = "2026-12-10", reviews = 4)), days = emptyList())
        val merged = Srs.applyServer(s, server, ServerSummary(arrival = "2027-02-21", goal = 30), now + 2000)
        assertEquals(Progress(box = 3, due = "2026-12-19", reviews = 5, knew = 1), merged.progress["tracker|나"])
        assertEquals(listOf(today), merged.reviewDays)
        assertEquals("2027-02-21", merged.arrival)
        assertEquals(30, merged.goal)
        assertNull(merged.lastError)
    }

    @Test fun reviewAheadWhenDone() {
        val s = AppState(cards = listOf(card("다")), progress = mapOf("tracker|다" to Progress(box = 3, due = "2026-12-20")))
        val n = Srs.normalized(s, today)
        assertNull(Srs.current(n))
        val a = Srs.reviewAhead(n, now)
        assertEquals("다", Srs.current(a)?.ko)
        assertEquals(a.queue, Srs.normalized(a, today).queue) // stays while reviewing ahead
    }

    @Test fun studyRounding() {
        val out = Srs.studyToSend(listOf(StudyItem(today, minutes = 0.04), StudyItem("2026-12-13", minutes = 1.26)))
        assertEquals(listOf(StudyItem("2026-12-13", minutes = 1.3)), out)
    }
}
