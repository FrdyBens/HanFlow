package com.example.engine

/**
 * Real Unicode Hangul Jamo composition engine using standard syllable math:
 *   syllable = 0xAC00 + (initialIndex * 21 + medialIndex) * 28 + finalIndex
 *
 * Supports:
 * - Merging initial + medial + final Jamo into syllable blocks (ㅎ + ㅏ + ㄴ -> 한)
 * - Compound vowels (ㅗ+ㅏ->ㅘ, ㅗ+ㅐ->ㅙ, ㅗ+ㅣ->ㅚ, ㅜ+ㅓ->ㅝ, ㅜ+ㅔ->ㅞ, ㅜ+ㅣ->ㅟ, ㅡ+ㅣ->ㅢ)
 * - Compound final consonants (ㄱ+ㅅ->ㄳ, ㄴ+ㅈ->ㄵ, ㄴ+ㅎ->ㄶ, ㄹ+ㄱ->ㄺ, etc.)
 * - Consonant split/shift when a vowel follows a final consonant (한 + ㅏ -> 하 나)
 * - Peeling one Jamo at a time on backspace instead of wiping the whole syllable
 */
object HangulComposer {
    private const val HANGUL_BASE = 0xAC00
    private const val HANGUL_END = 0xD7A3
    private const val MEDIAL_COUNT = 21
    private const val FINAL_COUNT = 28

    val INITIALS = charArrayOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ',
        'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    val MEDIALS = charArrayOf(
        'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ', 'ㅙ',
        'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ'
    )

    val FINALS = charArrayOf(
        '\u0000', 'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ', 'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ',
        'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    private val COMPOUND_VOWELS: Map<Pair<Char, Char>, Char> = mapOf(
        ('ㅗ' to 'ㅏ') to 'ㅘ',
        ('ㅗ' to 'ㅐ') to 'ㅙ',
        ('ㅗ' to 'ㅣ') to 'ㅚ',
        ('ㅜ' to 'ㅓ') to 'ㅝ',
        ('ㅜ' to 'ㅔ') to 'ㅞ',
        ('ㅜ' to 'ㅣ') to 'ㅟ',
        ('ㅡ' to 'ㅣ') to 'ㅢ'
    )

    private val DECOMPOSE_VOWELS: Map<Char, Pair<Char, Char>> =
        COMPOUND_VOWELS.entries.associate { (k, v) -> v to k }

    private val COMPOUND_FINALS: Map<Pair<Char, Char>, Char> = mapOf(
        ('ㄱ' to 'ㅅ') to 'ㄳ',
        ('ㄴ' to 'ㅈ') to 'ㄵ',
        ('ㄴ' to 'ㅎ') to 'ㄶ',
        ('ㄹ' to 'ㄱ') to 'ㄺ',
        ('ㄹ' to 'ㅁ') to 'ㄻ',
        ('ㄹ' to 'ㅂ') to 'ㄼ',
        ('ㄹ' to 'ㅅ') to 'ㄽ',
        ('ㄹ' to 'ㅌ') to 'ㄾ',
        ('ㄹ' to 'ㅍ') to 'ㄿ',
        ('ㄹ' to 'ㅎ') to 'ㅀ',
        ('ㅂ' to 'ㅅ') to 'ㅄ'
    )

    private val DECOMPOSE_FINALS: Map<Char, Pair<Char, Char>> =
        COMPOUND_FINALS.entries.associate { (k, v) -> v to k }

    fun isSyllable(c: Char): Boolean = c.code in HANGUL_BASE..HANGUL_END
    fun isInitial(c: Char): Boolean = INITIALS.contains(c)
    fun isMedial(c: Char): Boolean = MEDIALS.contains(c)
    fun isFinalCapable(c: Char): Boolean = c != '\u0000' && FINALS.contains(c)

    private fun composeSyllable(lIdx: Int, vIdx: Int, tIdx: Int = 0): Char {
        return (HANGUL_BASE + (lIdx * MEDIAL_COUNT + vIdx) * FINAL_COUNT + tIdx).toChar()
    }

    private fun decomposeSyllable(c: Char): Triple<Int, Int, Int>? {
        if (!isSyllable(c)) return null
        val code = c.code - HANGUL_BASE
        val tIdx = code % FINAL_COUNT
        val vIdx = (code / FINAL_COUNT) % MEDIAL_COUNT
        val lIdx = code / (MEDIAL_COUNT * FINAL_COUNT)
        return Triple(lIdx, vIdx, tIdx)
    }

    /** Append a single compatibility Jamo (consonant/vowel) or plain character to [current]. */
    fun input(current: String, ch: Char): String {
        if (current.isEmpty()) return ch.toString()
        val last = current.last()
        val prefix = current.dropLast(1)

        // Case 1: Last character is a composed Hangul syllable
        val parts = decomposeSyllable(last)
        if (parts != null) {
            val (lIdx, vIdx, tIdx) = parts
            val currentVowel = MEDIALS[vIdx]
            val currentFinal = FINALS[tIdx]

            if (isMedial(ch)) {
                return if (tIdx == 0) {
                    // Try compound vowel (e.g., 고 + ㅏ -> 과)
                    val combinedVowel = COMPOUND_VOWELS[currentVowel to ch]
                    if (combinedVowel != null) {
                        val newVIdx = MEDIALS.indexOf(combinedVowel)
                        prefix + composeSyllable(lIdx, newVIdx, 0)
                    } else {
                        current + ch
                    }
                } else {
                    // Final consonant shift to next syllable!
                    val splitFinal = DECOMPOSE_FINALS[currentFinal]
                    if (splitFinal != null) {
                        val (stay, move) = splitFinal
                        val stayIdx = FINALS.indexOf(stay)
                        val moveLIdx = INITIALS.indexOf(move)
                        val chVIdx = MEDIALS.indexOf(ch)
                        prefix + composeSyllable(lIdx, vIdx, stayIdx) + composeSyllable(moveLIdx, chVIdx, 0)
                    } else {
                        val moveLIdx = INITIALS.indexOf(currentFinal)
                        val chVIdx = MEDIALS.indexOf(ch)
                        if (moveLIdx >= 0 && chVIdx >= 0) {
                            prefix + composeSyllable(lIdx, vIdx, 0) + composeSyllable(moveLIdx, chVIdx, 0)
                        } else {
                            current + ch
                        }
                    }
                }
            }

            if (isFinalCapable(ch)) {
                return if (tIdx == 0) {
                    val newTIdx = FINALS.indexOf(ch)
                    prefix + composeSyllable(lIdx, vIdx, newTIdx)
                } else {
                    val combinedFinal = COMPOUND_FINALS[currentFinal to ch]
                    if (combinedFinal != null) {
                        val newTIdx = FINALS.indexOf(combinedFinal)
                        prefix + composeSyllable(lIdx, vIdx, newTIdx)
                    } else {
                        current + ch
                    }
                }
            }

            return current + ch
        }

        // Case 2: Last character is a standalone consonant + incoming vowel -> new syllable!
        if (isInitial(last) && isMedial(ch)) {
            val lIdx = INITIALS.indexOf(last)
            val vIdx = MEDIALS.indexOf(ch)
            return prefix + composeSyllable(lIdx, vIdx, 0)
        }

        // Case 3: Last character is standalone vowel + incoming vowel -> compound vowel if valid
        if (isMedial(last) && isMedial(ch)) {
            val combined = COMPOUND_VOWELS[last to ch]
            if (combined != null) return prefix + combined
        }

        return current + ch
    }

    /** Convenience helper for composing an entire sequence of Jamo keys. */
    fun composeAll(jamoSequence: String): String {
        var result = ""
        for (ch in jamoSequence) {
            result = input(result, ch)
        }
        return result
    }

    /** Peels one Jamo at a time from the end of [current]. */
    fun backspace(current: String): String {
        if (current.isEmpty()) return ""
        val last = current.last()
        val prefix = current.dropLast(1)

        val parts = decomposeSyllable(last)
        if (parts != null) {
            val (lIdx, vIdx, tIdx) = parts
            if (tIdx != 0) {
                val finalChar = FINALS[tIdx]
                val splitFinal = DECOMPOSE_FINALS[finalChar]
                return if (splitFinal != null) {
                    val stayIdx = FINALS.indexOf(splitFinal.first)
                    prefix + composeSyllable(lIdx, vIdx, stayIdx)
                } else {
                    prefix + composeSyllable(lIdx, vIdx, 0)
                }
            }
            val vowelChar = MEDIALS[vIdx]
            val splitVowel = DECOMPOSE_VOWELS[vowelChar]
            return if (splitVowel != null) {
                val stayVIdx = MEDIALS.indexOf(splitVowel.first)
                prefix + composeSyllable(lIdx, stayVIdx, 0)
            } else {
                // Leave standalone initial consonant
                prefix + INITIALS[lIdx]
            }
        }

        // Peel compound standalone vowel if present
        val splitVowel = DECOMPOSE_VOWELS[last]
        if (splitVowel != null) {
            return prefix + splitVowel.first
        }

        return prefix
    }

    /** Breaks any Hangul text into its flat list of constituent Jamo characters (great for lessons & grading). */
    fun decomposeToJamo(text: String): List<Char> {
        val out = mutableListOf<Char>()
        for (ch in text) {
            val parts = decomposeSyllable(ch)
            if (parts != null) {
                out.add(INITIALS[parts.first])
                val vowel = MEDIALS[parts.second]
                val sv = DECOMPOSE_VOWELS[vowel]
                if (sv != null) {
                    out.add(sv.first)
                    out.add(sv.second)
                } else {
                    out.add(vowel)
                }
                if (parts.third != 0) {
                    val fin = FINALS[parts.third]
                    val sf = DECOMPOSE_FINALS[fin]
                    if (sf != null) {
                        out.add(sf.first)
                        out.add(sf.second)
                    } else {
                        out.add(fin)
                    }
                }
            } else {
                out.add(ch)
            }
        }
        return out
    }
}
