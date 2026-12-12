package com.kubrobe.kubrocards.core

/**
 * Revised Romanization with the common sound changes (liaison, nasalization, ㄹ rules, palatalization).
 * A line-by-line port of the Kubro Cards web app, so both show the same spelling.
 */
object Romanizer {
    private val INI = arrayOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
    private val VOW = arrayOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")

    // final: [sound at end, sound carried to a following vowel, nasalized form]
    private val FIN = arrayOf(
        arrayOf("", "", ""), arrayOf("k", "g", "ng"), arrayOf("k", "kk", "ng"), arrayOf("k", "gs", "ng"),
        arrayOf("n", "n", "n"), arrayOf("n", "nj", "n"), arrayOf("n", "n", "n"), arrayOf("t", "d", "n"),
        arrayOf("l", "r", "l"), arrayOf("k", "lg", "ng"), arrayOf("m", "lm", "m"), arrayOf("l", "lb", "l"),
        arrayOf("l", "ls", "l"), arrayOf("l", "lt", "l"), arrayOf("p", "lp", "m"), arrayOf("l", "r", "l"),
        arrayOf("m", "m", "m"), arrayOf("p", "b", "m"), arrayOf("p", "bs", "m"), arrayOf("t", "s", "n"),
        arrayOf("t", "ss", "n"), arrayOf("ng", "ng", "ng"), arrayOf("t", "j", "n"), arrayOf("t", "ch", "n"),
        arrayOf("k", "k", "ng"), arrayOf("t", "t", "n"), arrayOf("p", "p", "m"), arrayOf("t", "", "n"),
    )

    private class Syl(val i: Int = 0, val v: Int = 0, val f: Int = 0, val raw: Char? = null) {
        val hangul get() = raw == null
    }

    fun romanize(text: String): String {
        val out = StringBuilder()
        // split into words, keeping the spaces (like JS split(/(\s+)/))
        val parts = Regex("(\\s+)").let { re ->
            val list = mutableListOf<String>()
            var last = 0
            re.findAll(text).forEach { m ->
                list += text.substring(last, m.range.first); list += m.value; last = m.range.last + 1
            }
            list += text.substring(last)
            list
        }
        for (word in parts) out.append(romanizeWord(word))
        return out.toString()
    }

    private fun romanizeWord(word: String): String {
        val syl = word.map { ch ->
            val c = ch.code - 0xAC00
            if (c in 0 until 11172) Syl(c / 588, (c % 588) / 28, c % 28) else Syl(raw = ch)
        }
        val out = StringBuilder()
        for (j in syl.indices) {
            val s = syl[j]
            val n = syl.getOrNull(j + 1)
            val prev = syl.getOrNull(j - 1)
            if (!s.hangul) { out.append(s.raw); continue }
            var ini = INI[s.i]
            if (prev != null && prev.hangul && prev.f != 0) {
                if (s.i == 11) ini = "" // carried over below
                else if (s.i == 5 && (prev.f == 8 || prev.f == 4)) ini = "l" // ㄹㄹ, ㄴㄹ
                else if (s.i == 5) ini = "n" // 등록 → deungnok
                else if (prev.f == 27 && (s.i == 0 || s.i == 3 || s.i == 12)) ini = when (s.i) { 0 -> "k"; 3 -> "t"; else -> "ch" } // 좋다 → jota
            }
            if (prev != null && prev.hangul && prev.f != 0 && s.i == 11) {
                ini = FIN[prev.f][1]
                if (s.v == 20 && prev.f == 25) ini = "ch" // 같이 → gachi
                if (s.v == 20 && prev.f == 7) ini = "j"   // 굳이 → guji
            }
            out.append(ini).append(VOW[s.v])
            if (s.f != 0) {
                if (n != null && n.hangul && n.i == 11) continue // moved to the next syllable
                if (n != null && n.hangul && s.f == 27) continue // silent ㅎ
                if (n != null && n.hangul && (n.i == 2 || n.i == 6 || (n.i == 5 && s.f != 8 && s.f != 4))) out.append(FIN[s.f][2]) // 합니다 → hamnida
                else if (n != null && n.hangul && n.i == 5 && (s.f == 8 || s.f == 4)) out.append("l")
                else out.append(FIN[s.f][0])
            }
        }
        return out.toString()
    }
}
