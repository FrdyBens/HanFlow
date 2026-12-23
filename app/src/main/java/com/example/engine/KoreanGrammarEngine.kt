package com.example.engine

/**
 * Pure-Kotlin deterministic Korean conjugation, Batchim particle selector,
 * and syllable-level diff engine — 100% offline.
 */
object KoreanGrammarEngine {
    private const val HANGUL_BASE = 0xAC00
    private const val HANGUL_END = 0xD7A3
    private const val FINAL_COUNT = 28
    private const val MEDIAL_COUNT = 21

    data class ConjugationSet(
        val dictionary: String,
        val stem: String,
        val casual: String,
        val polite: String,
        val formal: String,
        val pastPolite: String,
        val imperativeCasual: String,
        val imperativePolite: String,
        val imperativeFormal: String
    )

    data class SyllableDiff(
        val char: Char,
        val matched: Boolean
    )

    private val IRREGULARS: Map<String, ConjugationSet> = mapOf(
        "가다" to ConjugationSet("가다", "가", "가", "가요", "갑니다", "갔어요", "가", "가세요", "가십시오"),
        "오다" to ConjugationSet("오다", "오", "와", "와요", "옵니다", "왔어요", "와", "오세요", "오십시오"),
        "먹다" to ConjugationSet("먹다", "먹", "먹어", "먹어요", "먹습니다", "먹었어요", "먹어", "드세요", "드십시오"),
        "마시다" to ConjugationSet("마시다", "마시", "마셔", "마셔요", "마십니다", "마셨어요", "마셔", "마시세요", "마시십시오"),
        "보다" to ConjugationSet("보다", "보", "봐", "봐요", "봅니다", "봤어요", "봐", "보세요", "보십시오"),
        "주다" to ConjugationSet("주다", "주", "줘", "줘요", "줍니다", "줬어요", "줘", "주세요", "주십시오"),
        "듣다" to ConjugationSet("듣다", "듣", "들어", "들어요", "듣습니다", "들었어요", "들어", "들으세요", "들으십시오"),
        "쓰다" to ConjugationSet("쓰다", "쓰", "써", "써요", "씁니다", "썼어요", "써", "쓰세요", "쓰십시오"),
        "읽다" to ConjugationSet("읽다", "읽", "읽어", "읽어요", "읽습니다", "읽었어요", "읽어", "읽으세요", "읽으십시오"),
        "닫다" to ConjugationSet("닫다", "닫", "닫아", "닫아요", "닫습니다", "닫았어요", "닫아", "닫으세요", "닫으십시오"),
        "열다" to ConjugationSet("열다", "열", "열어", "열어요", "엽니다", "열었어요", "열어", "여세요", "여십시오"),
        "앉다" to ConjugationSet("앉다", "앉", "앉아", "앉아요", "앉습니다", "앉았어요", "앉아", "앉으세요", "앉으십시오"),
        "서다" to ConjugationSet("서다", "서", "서", "서요", "섭니다", "섰어요", "서", "서세요", "서십시오"),
        "기다리다" to ConjugationSet("기다리다", "기다리", "기다려", "기다려요", "기다립니다", "기다렸어요", "기다려", "기다리세요", "기다리십시오"),
        "돕다" to ConjugationSet("돕다", "돕", "도와", "도와요", "돕습니다", "도왔어요", "도와", "도와주세요", "도와주십시오"),
        "하다" to ConjugationSet("하다", "하", "해", "해요", "합니다", "했어요", "해", "하세요", "하십시오"),
        "되다" to ConjugationSet("되다", "되", "돼", "돼요", "됩니다", "됐어요", "돼", "되세요", "되십시오"),
        "모르다" to ConjugationSet("모르다", "모르", "몰라", "몰라요", "모릅니다", "몰랐어요", "몰라", "모르세요", "모르십시오"),
        "부르다" to ConjugationSet("부르다", "부르", "불러", "불러요", "부릅니다", "불렀어요", "불러", "부르세요", "부르십시오"),
        "살다" to ConjugationSet("살다", "살", "살아", "살아요", "삽니다", "살았어요", "살아", "사세요", "사십시오"),
        "만들다" to ConjugationSet("만들다", "만들", "만들어", "만들어요", "만듭니다", "만들었어요", "만들어", "만드세요", "만드십시오"),
        "알다" to ConjugationSet("알다", "알", "알아", "알아요", "압니다", "알았어요", "알아", "아세요", "아십시오"),
        "걷다" to ConjugationSet("걷다", "걷", "걸어", "걸어요", "걷습니다", "걸었어요", "걸어", "걸으세요", "걸으십시오"),
        "자다" to ConjugationSet("자다", "자", "자", "자요", "잡니다", "잤어요", "자", "주무세요", "주무십시오")
    )

    fun lastHangul(word: String): Char? = word.trim().lastOrNull { it.code in HANGUL_BASE..HANGUL_END }

    fun batchimIndex(word: String): Int {
        val last = lastHangul(word) ?: return 0
        return (last.code - HANGUL_BASE) % FINAL_COUNT
    }

    fun hasBatchim(word: String): Boolean = batchimIndex(word) != 0

    fun hasRieulBatchim(word: String): Boolean = batchimIndex(word) == 8 // ㄹ

    // Batchim-aware particle attachment
    fun topicParticle(noun: String): String = if (hasBatchim(noun)) "은" else "는"
    fun subjectParticle(noun: String): String = if (hasBatchim(noun)) "이" else "가"
    fun objectParticle(noun: String): String = if (hasBatchim(noun)) "을" else "를"
    fun andParticle(noun: String): String = if (hasBatchim(noun)) "과" else "와"
    fun directionParticle(noun: String): String =
        if (!hasBatchim(noun) || hasRieulBatchim(noun)) "로" else "으로"

    fun attachTopic(noun: String): String = noun.trim() + topicParticle(noun)
    fun attachSubject(noun: String): String = noun.trim() + subjectParticle(noun)
    fun attachObject(noun: String): String = noun.trim() + objectParticle(noun)
    fun attachAnd(noun: String): String = noun.trim() + andParticle(noun)
    fun attachDirection(noun: String): String = noun.trim() + directionParticle(noun)

    private fun vowelIndex(c: Char): Int {
        if (c.code !in HANGUL_BASE..HANGUL_END) return -1
        return ((c.code - HANGUL_BASE) / FINAL_COUNT) % MEDIAL_COUNT
    }

    private fun initialIndex(c: Char): Int {
        if (c.code !in HANGUL_BASE..HANGUL_END) return -1
        return (c.code - HANGUL_BASE) / (MEDIAL_COUNT * FINAL_COUNT)
    }

    private fun compose(l: Int, v: Int, t: Int): Char =
        (HANGUL_BASE + (l * MEDIAL_COUNT + v) * FINAL_COUNT + t).toChar()

    /** Checks if last vowel in stem is bright (ㅏ=0, ㅗ=8) for vowel harmony. */
    private fun isBrightVowel(stem: String): Boolean {
        val last = lastHangul(stem) ?: return false
        val v = vowelIndex(last)
        return v == 0 || v == 2 || v == 8 || v == 12 // ㅏ, ㅑ, ㅗ, ㅛ
    }

    fun conjugate(dictionaryForm: String): ConjugationSet {
        val clean = dictionaryForm.trim()
        IRREGULARS[clean]?.let { return it }

        val stem = if (clean.endsWith("다") && clean.length >= 2) clean.dropLast(1) else clean
        if (stem.isEmpty()) {
            return ConjugationSet(clean, stem, clean, clean, clean, clean, clean, clean, clean)
        }

        // -하다 verbs
        if (stem.endsWith("하")) {
            val base = stem.dropLast(1)
            return ConjugationSet(
                dictionary = clean,
                stem = stem,
                casual = "${base}해",
                polite = "${base}해요",
                formal = "${base}합니다",
                pastPolite = "${base}했어요",
                imperativeCasual = "${base}해",
                imperativePolite = "${base}하세요",
                imperativeFormal = "${base}하십시오"
            )
        }

        val last = lastHangul(stem) ?: return ConjugationSet(clean, stem, stem, "${stem}요", "${stem}습니다", "${stem}었어요", stem, "${stem}세요", "${stem}십시오")
        val hasB = hasBatchim(stem)
        val isRieul = hasRieulBatchim(stem)
        val vIdx = vowelIndex(last)
        val lIdx = initialIndex(last)
        val prefix = stem.dropLast(1)

        // Regular present causal/polite/past
        val casual: String
        val pastStem: String
        when {
            !hasB && vIdx == 0 -> { // ㅏ
                casual = stem
                pastStem = prefix + compose(lIdx, 0, 20) // 았 -> ㅆ
            }
            !hasB && vIdx == 4 -> { // ㅓ
                casual = stem
                pastStem = prefix + compose(lIdx, 4, 20)
            }
            !hasB && vIdx == 1 -> { // ㅐ
                casual = stem
                pastStem = prefix + compose(lIdx, 1, 20)
            }
            !hasB && vIdx == 8 -> { // ㅗ -> ㅘ
                casual = prefix + compose(lIdx, 9, 0)
                pastStem = prefix + compose(lIdx, 9, 20)
            }
            !hasB && vIdx == 13 -> { // ㅜ -> ㅝ
                casual = prefix + compose(lIdx, 14, 0)
                pastStem = prefix + compose(lIdx, 14, 20)
            }
            !hasB && vIdx == 20 -> { // ㅣ -> ㅕ
                casual = prefix + compose(lIdx, 6, 0)
                pastStem = prefix + compose(lIdx, 6, 20)
            }
            !hasB && vIdx == 18 -> { // ㅡ -> ㅓ
                casual = prefix + compose(lIdx, 4, 0)
                pastStem = prefix + compose(lIdx, 4, 20)
            }
            isBrightVowel(stem) -> {
                casual = "${stem}아"
                pastStem = "${stem}았"
            }
            else -> {
                casual = "${stem}어"
                pastStem = "${stem}었"
            }
        }

        val polite = "${casual}요"
        val formal = when {
            isRieul -> prefix + compose(lIdx, vIdx, 17) + "니다" // ㄹ drop + ㅂ니다
            hasB -> "${stem}습니다"
            else -> prefix + compose(lIdx, vIdx, 17) + "니다" // ㅂ니다
        }
        val impPolite = when {
            isRieul -> prefix + "세요"
            hasB -> "${stem}으세요"
            else -> "${stem}세요"
        }
        val impFormal = when {
            isRieul -> prefix + "십시오"
            hasB -> "${stem}으십시오"
            else -> "${stem}십시오"
        }

        return ConjugationSet(
            dictionary = clean,
            stem = stem,
            casual = casual,
            polite = polite,
            formal = formal,
            pastPolite = "${pastStem}어요",
            imperativeCasual = casual,
            imperativePolite = impPolite,
            imperativeFormal = impFormal
        )
    }

    /** Produces per-syllable match feedback ignoring spaces and punctuation. */
    fun diffSyllables(target: String, actual: String): List<SyllableDiff> {
        val cleanTarget = target.replace(Regex("[^\\p{IsHangul}]"), "")
        val cleanActual = actual.replace(Regex("[^\\p{IsHangul}]"), "")
        if (cleanTarget.isEmpty()) return emptyList()
        return cleanTarget.mapIndexed { idx, ch ->
            val direct = idx < cleanActual.length && cleanActual[idx] == ch
            val near = !direct && cleanActual.contains(ch)
            SyllableDiff(ch, matched = direct || (near && cleanActual.length >= cleanTarget.length - 1))
        }
    }

    /** Simple stem lookup for tap-to-gloss dictionary matching. */
    fun guessStemCandidates(word: String): List<String> {
        val clean = word.replace(Regex("[^\\p{IsHangul}]"), "")
        if (clean.isEmpty()) return emptyList()
        val out = mutableListOf(clean)
        listOf("은", "는", "이", "가", "을", "를", "에", "에서", "와", "과", "로", "으로", "도", "만").forEach { p ->
            if (clean.endsWith(p) && clean.length > p.length) {
                out.add(clean.removeSuffix(p))
            }
        }
        listOf("세요", "십시오", "아요", "어요", "해요", "했어요", "았어요", "었어요", "습니다", "ㅂ니다", "고").forEach { e ->
            if (clean.endsWith(e) && clean.length > e.length) {
                val base = clean.removeSuffix(e)
                out.add("${base}다")
                if (e == "해요" || e == "했어요") out.add("${base}하다")
            }
        }
        return out.distinct()
    }

    enum class SpeechLevelTag(val label: String, val endingHint: String) {
        FORMAL("Formal", "-습니다 / -ㅂ니다"),
        POLITE("Polite", "-아요 / -어요 / -세요"),
        BANMAL("Banmal (Casual)", "-아 / -어 / -야 / -지"),
        PLAIN("Plain / Lyric", "Dictionary / poetic form"),
        NEUTRAL("Phrase / Fragment", "No final verb ending")
    }

    /** Detects politeness/tone tag deterministically for drama cues and lyrics. */
    fun detectSpeechLevel(line: String): SpeechLevelTag {
        val clean = line.replace(Regex("[^\\p{IsHangul}\\s]"), "").trim()
        if (clean.isEmpty()) return SpeechLevelTag.NEUTRAL
        val lastToken = clean.split(Regex("\\s+")).lastOrNull().orEmpty()
        return when {
            lastToken.endsWith("습니다") || lastToken.endsWith("ㅂ니다") ||
                lastToken.endsWith("습니까") || lastToken.endsWith("ㅂ니까") ||
                lastToken.endsWith("십시오") || lastToken.endsWith("합니다") ||
                lastToken.endsWith("입니다") || lastToken.endsWith("겁니다") -> SpeechLevelTag.FORMAL

            lastToken.endsWith("요") || lastToken.endsWith("세요") ||
                lastToken.endsWith("죠") || lastToken.endsWith("네요") ||
                lastToken.endsWith("군요") || lastToken.endsWith("까요") -> SpeechLevelTag.POLITE

            lastToken.endsWith("잖아") || lastToken.endsWith("거든") ||
                lastToken.endsWith("야") || lastToken.endsWith("냐") ||
                lastToken.endsWith("니") || lastToken.endsWith("래") ||
                lastToken.endsWith("어") || lastToken.endsWith("아") ||
                lastToken.endsWith("여") || lastToken.endsWith("려") ||
                lastToken.endsWith("쳐") || lastToken.endsWith("져") ||
                lastToken.endsWith("셔") || lastToken.endsWith("써") ||
                lastToken.endsWith("꺼") || lastToken.endsWith("해") ||
                lastToken.endsWith("돼") || lastToken.endsWith("지") ||
                lastToken.endsWith("자") || lastToken.endsWith("줘") ||
                lastToken.endsWith("봐") || lastToken.endsWith("와") ||
                lastToken.endsWith("마") -> SpeechLevelTag.BANMAL

            lastToken.endsWith("다") || lastToken.endsWith("네") ||
                lastToken.endsWith("나") -> SpeechLevelTag.PLAIN

            else -> SpeechLevelTag.NEUTRAL
        }
    }

    /** Splits a Korean line into tappable Hangul tokens while preserving display text. */
    fun tokenizeKoreanWords(line: String): List<String> =
        line.trim()
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * Best-effort offline conversion of a short poetic/casual lyric line into polite (-아요/어요) speech.
     */
    fun convertEndingToPoliteOffline(line: String): Pair<String, String> {
        val trimmed = line.trim().trimEnd('.', '!', '?', '~', ',', '…')
        if (trimmed.isEmpty()) return "" to "Empty line"
        val tokens = trimmed.split(Regex("\\s+")).toMutableList()
        val last = tokens.last()
        val cleanLast = last.replace(Regex("[^\\p{IsHangul}]"), "")
        if (cleanLast.isEmpty()) return trimmed to "No Korean verb ending detected."

        if (cleanLast.endsWith("요") || cleanLast.endsWith("세요")) {
            return trimmed to "Already in polite (-요) speech."
        }
        val candidates = guessStemCandidates(cleanLast)
        val dictMatch = candidates.firstOrNull { it.endsWith("다") && it.length >= 2 }
        if (dictMatch != null && (cleanLast.endsWith("다") || cleanLast.endsWith("고"))) {
            val conj = conjugate(dictMatch)
            tokens[tokens.lastIndex] = last.replace(cleanLast, conj.polite)
            return tokens.joinToString(" ") to "Converted poetic/plain '$cleanLast' → polite '${conj.polite}'."
        }
        return when {
            cleanLast.endsWith("습니다") || cleanLast.endsWith("합니다") -> {
                val polite = if (cleanLast.endsWith("합니다")) cleanLast.removeSuffix("합니다") + "해요"
                else cleanLast.removeSuffix("습니다") + "어요"
                tokens[tokens.lastIndex] = last.replace(cleanLast, polite)
                tokens.joinToString(" ") to "Softened formal ending into polite (-요) conversation style."
            }
            cleanLast.endsWith("아") || cleanLast.endsWith("어") || cleanLast.endsWith("해") ||
                cleanLast.endsWith("줘") || cleanLast.endsWith("봐") || cleanLast.endsWith("와") ||
                cleanLast.endsWith("돼") || cleanLast.endsWith("지") -> {
                tokens[tokens.lastIndex] = last.replace(cleanLast, "${cleanLast}요")
                tokens.joinToString(" ") to "Added polite softener -요 to casual ending '$cleanLast'."
            }
            cleanLast.endsWith("야") -> {
                val base = cleanLast.removeSuffix("야")
                val copula = if (hasBatchim(base)) "이에요" else "예요"
                tokens[tokens.lastIndex] = last.replace(cleanLast, "$base$copula")
                tokens.joinToString(" ") to "Replaced casual copula '-야' with polite '$copula' using Batchim check."
            }
            cleanLast.endsWith("다") -> {
                val conj = conjugate(cleanLast)
                tokens[tokens.lastIndex] = last.replace(cleanLast, conj.polite)
                tokens.joinToString(" ") to "Conjugated plain/lyric ending '$cleanLast' → '${conj.polite}'."
            }
            else -> "$trimmed (해요/이에요)" to "Fragment or poetic noun ending — try ending with polite -이에요/-예요 or add a verb."
        }
    }
}

