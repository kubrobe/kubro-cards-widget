package com.kubrobe.kubrocards.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected values come from the Kubro Cards web app, so both show the same spelling. */
class RomanizerTest {
    private val cases = mapOf(
        "안녕하세요" to "annyeonghaseyo", "합니다" to "hamnida", "같이" to "gachi", "좋다" to "jota",
        "등록" to "deungnok", "한국어 공부" to "hangugeo gongbu", "신라" to "silla", "굳이" to "guji",
        "읽어요" to "ilgeoyo", "감사합니다!" to "gamsahamnida!", "물 주세요" to "mul juseyo",
        "없어요" to "eobseoyo", "학교" to "hakgyo",
    )

    @Test fun matchesWebApp() = cases.forEach { (ko, rom) -> assertEquals(ko, rom, Romanizer.romanize(ko)) }
}
