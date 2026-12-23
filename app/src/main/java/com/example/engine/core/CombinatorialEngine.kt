package com.example.engine.core

import com.example.data.core.CoreLearningRepository
import com.example.data.core.CoreWordSeed
import com.example.data.core.FailureTag
import com.example.data.db.CoreWordEntity
import com.example.engine.KoreanGrammarEngine

/**
 * Pure-Kotlin, 100% offline batchim-aware sentence generator and attempt diagnoser.
 * Builds escalating `[Object] + [Verb]` Korean drills from the 150-word `CoreWord` table
 * and provides `synthetic_needed` fallback sentences when no local DramaClip covers a word.
 */
object CombinatorialEngine {

    enum class DrillTier(val level: Int, val patternId: String, val label: String) {
        TIER_1_LABEL(1, "tier_1_label", "Object Label"),
        TIER_2_OBJECT_VERB(2, "tier_2_object_verb", "Object + Verb"),
        TIER_3_OBJECT_LOCATION_VERB(3, "tier_3_object_loc_verb", "Object + Location + Verb"),
        TIER_4_CHAINED_COMMAND(4, "tier_4_chained_command", "Two-Step Chained Action")
    }

    data class CombinatorialPrompt(
        val primaryWordId: String,
        val involvedWordIds: List<String>,
        val tier: DrillTier,
        val patternId: String,
        val koreanTarget: String,
        val englishPrompt: String,
        val particleHint: String,
        val isSyntheticFallback: Boolean = false
    )

    data class AttemptDiagnosis(
        val isCorrect: Boolean,
        val scorePercent: Int,
        val failureTags: List<FailureTag>,
        val feedback: String,
        val expectedKorean: String
    )

    private val PLACEABLE_SURFACES = listOf(
        Triple("obj_table", "책상", "on the desk"),
        Triple("obj_chair", "의자", "on the chair"),
        Triple("obj_bed", "침대", "on the bed"),
        Triple("obj_shelf", "선반", "on the shelf"),
        Triple("obj_floor", "바닥", "on the floor")
    )

    private val CONTAINERS = listOf(
        Triple("obj_bag", "가방", "from the bag"),
        Triple("obj_box", "상자", "from the box"),
        Triple("obj_room", "방", "from the room")
    )

    /**
     * Generates a batchim-aware prompt at the requested [tier] for [targetObject] and [actionVerb].
     */
    fun compose(
        targetObject: CoreWordEntity,
        actionVerb: CoreWordEntity? = null,
        surfaceOverride: CoreWordEntity? = null,
        tier: DrillTier = DrillTier.TIER_2_OBJECT_VERB,
        isSyntheticFallback: Boolean = targetObject.syntheticNeeded
    ): CombinatorialPrompt {
        val objKo = targetObject.lemmaKo.trim()
        val objEn = targetObject.glossEn.trim()
        val objWithParticle = KoreanGrammarEngine.attachObject(objKo)
        val particleUsed = KoreanGrammarEngine.objectParticle(objKo)
        val particleHint = "'$objKo' ${if (KoreanGrammarEngine.hasBatchim(objKo)) "has batchim → use 을" else "ends in a vowel → use 를"}"

        val verbKo = actionVerb?.lemmaKo?.trim() ?: "놓다"
        val verbEn = actionVerb?.glossEn?.trim() ?: "put down"
        val conj = KoreanGrammarEngine.conjugate(verbKo)

        val defaultSurface = surfaceOverride?.let {
            Triple(it.id, it.lemmaKo.trim(), "on the ${it.glossEn.trim()}")
        } ?: PLACEABLE_SURFACES.firstOrNull { it.first != targetObject.id } ?: PLACEABLE_SURFACES.first()

        val container = CONTAINERS.firstOrNull { it.first != targetObject.id && it.first != defaultSurface.first }
            ?: CONTAINERS.first()

        return when (tier) {
            DrillTier.TIER_1_LABEL -> CombinatorialPrompt(
                primaryWordId = targetObject.id,
                involvedWordIds = listOf(targetObject.id),
                tier = tier,
                patternId = tier.patternId,
                koreanTarget = objKo,
                englishPrompt = objEn,
                particleHint = particleHint,
                isSyntheticFallback = isSyntheticFallback
            )

            DrillTier.TIER_2_OBJECT_VERB -> CombinatorialPrompt(
                primaryWordId = targetObject.id,
                involvedWordIds = listOfNotNull(targetObject.id, actionVerb?.id),
                tier = tier,
                patternId = tier.patternId,
                koreanTarget = "$objWithParticle ${conj.polite}",
                englishPrompt = "$verbEn the $objEn",
                particleHint = particleHint,
                isSyntheticFallback = isSyntheticFallback
            )

            DrillTier.TIER_3_OBJECT_LOCATION_VERB -> {
                val locPhrase = "${defaultSurface.second} 위에"
                val ko = "$locPhrase $objWithParticle ${conj.polite}"
                CombinatorialPrompt(
                    primaryWordId = targetObject.id,
                    involvedWordIds = listOfNotNull(targetObject.id, defaultSurface.first, actionVerb?.id),
                    tier = tier,
                    patternId = tier.patternId,
                    koreanTarget = ko,
                    englishPrompt = "$verbEn the $objEn ${defaultSurface.third}",
                    particleHint = "$particleHint • '${defaultSurface.second} 위에' marks the surface location",
                    isSyntheticFallback = isSyntheticFallback
                )
            }

            DrillTier.TIER_4_CHAINED_COMMAND -> {
                val chained = "${container.second}에서 $objWithParticle 꺼내고 ${defaultSurface.second} 위에 ${conj.imperativePolite}"
                CombinatorialPrompt(
                    primaryWordId = targetObject.id,
                    involvedWordIds = listOfNotNull(
                        container.first,
                        targetObject.id,
                        defaultSurface.first,
                        actionVerb?.id
                    ),
                    tier = tier,
                    patternId = tier.patternId,
                    koreanTarget = chained,
                    englishPrompt = "Take the $objEn ${container.third} and $verbEn it ${defaultSurface.third}",
                    particleHint = "'${container.second}에서' (from) • '$objKo$particleUsed' (object) • '-고' connects two actions",
                    isSyntheticFallback = isSyntheticFallback
                )
            }
        }
    }

    /**
     * Generates a safe zero-clip synthetic fallback drill for any `synthetic_needed` word.
     */
    fun generateSyntheticFallback(
        word: CoreWordEntity,
        allWords: List<CoreWordEntity>
    ): CombinatorialPrompt {
        return if (word.wordType == CoreWordSeed.TYPE_OBJECT) {
            val pairedVerb = pickNaturalVerbForObject(word, allWords)
            compose(
                targetObject = word,
                actionVerb = pairedVerb,
                tier = DrillTier.TIER_2_OBJECT_VERB,
                isSyntheticFallback = true
            )
        } else {
            val pairedObj = pickNaturalObjectForVerb(word, allWords)
            val objWithP = KoreanGrammarEngine.attachObject(pairedObj.lemmaKo)
            val conj = KoreanGrammarEngine.conjugate(word.lemmaKo)
            CombinatorialPrompt(
                primaryWordId = word.id,
                involvedWordIds = listOf(word.id, pairedObj.id),
                tier = DrillTier.TIER_2_OBJECT_VERB,
                patternId = "synthetic_verb_fallback",
                koreanTarget = "$objWithP ${conj.polite}",
                englishPrompt = "${word.glossEn} the ${pairedObj.glossEn}",
                particleHint = "Zero-clip fallback drill • '${pairedObj.lemmaKo}' takes '${KoreanGrammarEngine.objectParticle(pairedObj.lemmaKo)}'",
                isSyntheticFallback = true
            )
        }
    }

    /**
     * Builds a focused particle-repair prompt when a learner repeatedly triggers `wrong_particle`.
     */
    fun buildParticleRepairPrompt(targetObject: CoreWordEntity): CombinatorialPrompt {
        val ko = targetObject.lemmaKo.trim()
        val particle = KoreanGrammarEngine.objectParticle(ko)
        val wrong = if (particle == "을") "를" else "을"
        val hasB = KoreanGrammarEngine.hasBatchim(ko)
        return CombinatorialPrompt(
            primaryWordId = targetObject.id,
            involvedWordIds = listOf(targetObject.id),
            tier = DrillTier.TIER_2_OBJECT_VERB,
            patternId = "repair_particle_${if (hasB) "eul" else "reul"}",
            koreanTarget = "$ko$particle 놓아요",
            englishPrompt = "Pick the right particle for '${targetObject.glossEn}': $ko$particle vs $ko$wrong",
            particleHint = "'$ko' ${if (hasB) "has a final consonant (batchim) → 을" else "has no batchim → 를"}",
            isSyntheticFallback = true
        )
    }

    /**
     * Diagnoses a learner's Korean attempt against [prompt], returning structured [FailureTag]s
     * without ever needing a cloud LLM call.
     */
    fun diagnoseAttempt(
        prompt: CombinatorialPrompt,
        rawUserInput: String,
        targetNounLemma: String,
        responseMs: Long = 0L,
        backspaceCount: Int = 0
    ): AttemptDiagnosis {
        val expectedNorm = normalizeHangulKeepSpaces(prompt.koreanTarget)
        val actualNorm = normalizeHangulKeepSpaces(rawUserInput)
        val expectedCompact = expectedNorm.replace(" ", "")
        val actualCompact = actualNorm.replace(" ", "")

        val tags = linkedSetOf<FailureTag>()
        if (responseMs >= CoreLearningRepository.HESITATION_THRESHOLD_MS) {
            tags.add(FailureTag.HESITATION)
        }
        if (backspaceCount >= CoreLearningRepository.BACKSPACE_SPIKE_THRESHOLD) {
            tags.add(FailureTag.BACKSPACE_SPIKE)
        }

        if (actualCompact.isNotEmpty() && actualCompact == expectedCompact) {
            return AttemptDiagnosis(
                isCorrect = true,
                scorePercent = 100,
                failureTags = tags.toList(),
                feedback = "Exact match — batchim and word order look clean.",
                expectedKorean = prompt.koreanTarget
            )
        }

        val cleanNoun = normalizeHangulKeepSpaces(targetNounLemma).replace(" ", "")
        if (cleanNoun.isNotEmpty()) {
            val expectedObjP = KoreanGrammarEngine.objectParticle(cleanNoun)
            val wrongObjP = if (expectedObjP == "을") "를" else "을"

            when {
                actualCompact.contains("$cleanNoun$wrongObjP") -> {
                    tags.add(FailureTag.WRONG_PARTICLE)
                }
                !actualCompact.contains(cleanNoun) -> {
                    if (looksLikeVowelOrBatchimConfusion(cleanNoun, actualCompact)) {
                        tags.add(FailureTag.VOWEL_MISHEARD)
                    } else {
                        tags.add(FailureTag.WRONG_NOUN)
                    }
                }
            }
        }

        // Detect topic/subject opposite particle errors across tokens
        if (hasWrongParticleContrast(expectedNorm, actualNorm)) {
            tags.add(FailureTag.WRONG_PARTICLE)
        }

        // Detect word order swap when tokens overlap but ordering diverges
        val expectedTokens = expectedNorm.split(" ").filter { it.isNotBlank() }
        val actualTokens = actualNorm.split(" ").filter { it.isNotBlank() }
        if (expectedTokens.size >= 2 && actualTokens.size >= 2) {
            val overlap = expectedTokens.filter { it in actualTokens }
            if (overlap.size >= 2) {
                val expectedIdx = overlap.map { expectedTokens.indexOf(it) }
                val actualIdx = overlap.map { actualTokens.indexOf(it) }
                if (expectedIdx != actualIdx && actualIdx != actualIdx.sorted()) {
                    tags.add(FailureTag.WORD_ORDER)
                }
            }
        }

        val score = computeCharOverlapScore(expectedCompact, actualCompact)
        if (!tags.contains(FailureTag.WRONG_PARTICLE) &&
            !tags.contains(FailureTag.WRONG_NOUN) &&
            !tags.contains(FailureTag.WORD_ORDER) &&
            actualCompact.isNotEmpty() &&
            score in 50..99
        ) {
            tags.add(FailureTag.VOWEL_MISHEARD)
        }

        val feedback = when {
            FailureTag.WRONG_PARTICLE in tags ->
                "Good noun, check the batchim particle: ${prompt.particleHint}."
            FailureTag.WORD_ORDER in tags ->
                "Right words, try Korean order (object/location before verb)."
            FailureTag.VOWEL_MISHEARD in tags ->
                "Very close — double-check vowel shape or final batchim spelling."
            FailureTag.WRONG_NOUN in tags ->
                "Check the key object word: expected '$targetNounLemma'."
            else ->
                "Keep practicing — target is '${prompt.koreanTarget}'."
        }

        return AttemptDiagnosis(
            isCorrect = false,
            scorePercent = score,
            failureTags = tags.toList(),
            feedback = feedback,
            expectedKorean = prompt.koreanTarget
        )
    }

    private fun pickNaturalVerbForObject(obj: CoreWordEntity, allWords: List<CoreWordEntity>): CoreWordEntity? {
        val preferredVerbId = when (obj.category) {
            "food" -> if (obj.id in setOf("obj_water", "obj_coffee", "obj_tea", "obj_milk")) "verb_drink" else "verb_eat"
            "clothing" -> if (obj.id == "obj_shoes" || obj.id == "obj_socks") "verb_take_off" else "verb_wear"
            "desk" -> if (obj.id == "obj_book" || obj.id == "obj_folder") "verb_read" else "verb_put"
            "tech" -> if (obj.id == "obj_light_switch" || obj.id == "obj_tv") "verb_turn_on" else "verb_use"
            else -> "verb_put"
        }
        return allWords.firstOrNull { it.id == preferredVerbId }
            ?: allWords.firstOrNull { it.wordType == CoreWordSeed.TYPE_ACTION }
    }

    private fun pickNaturalObjectForVerb(verb: CoreWordEntity, allWords: List<CoreWordEntity>): CoreWordEntity {
        val preferredObjId = when (verb.id) {
            "verb_drink" -> "obj_water"
            "verb_eat" -> "obj_rice"
            "verb_read" -> "obj_book"
            "verb_open", "verb_close" -> "obj_door"
            "verb_wear" -> "obj_jacket"
            "verb_turn_on", "verb_turn_off" -> "obj_light_switch"
            "verb_write" -> "obj_letter"
            else -> "obj_book"
        }
        return allWords.firstOrNull { it.id == preferredObjId }
            ?: allWords.firstOrNull { it.wordType == CoreWordSeed.TYPE_OBJECT }
            ?: CoreWordSeed.words.first()
    }

    private fun hasWrongParticleContrast(expected: String, actual: String): Boolean {
        val pairs = listOf("은" to "는", "이" to "가", "을" to "를", "과" to "와")
        val expTokens = expected.split(" ").filter { it.isNotBlank() }
        val actTokens = actual.split(" ").filter { it.isNotBlank() }
        for (expTok in expTokens) {
            for ((a, b) in pairs) {
                if (expTok.length >= 2 && expTok.endsWith(a)) {
                    val stem = expTok.dropLast(1)
                    if (actTokens.any { it == "$stem$b" }) return true
                }
                if (expTok.length >= 2 && expTok.endsWith(b)) {
                    val stem = expTok.dropLast(1)
                    if (actTokens.any { it == "$stem$a" }) return true
                }
            }
        }
        return false
    }

    private fun looksLikeVowelOrBatchimConfusion(expectedNoun: String, actualCompact: String): Boolean {
        if (expectedNoun.isEmpty() || actualCompact.isEmpty()) return false
        val windowLen = expectedNoun.length
        if (actualCompact.length < windowLen) {
            return initialSignature(expectedNoun) == initialSignature(actualCompact)
        }
        for (i in 0..(actualCompact.length - windowLen)) {
            val slice = actualCompact.substring(i, i + windowLen)
            if (slice != expectedNoun && initialSignature(slice) == initialSignature(expectedNoun)) {
                return true
            }
        }
        return false
    }

    /** Extracts initial consonant (choseong) indices so vowel/batchim swaps still match skeleton. */
    private fun initialSignature(s: String): String = buildString {
        s.forEach { ch ->
            if (ch.code in 0xAC00..0xD7A3) {
                val lead = (ch.code - 0xAC00) / (21 * 28)
                append(lead).append(',')
            }
        }
    }

    private fun computeCharOverlapScore(expected: String, actual: String): Int {
        if (expected.isEmpty()) return 0
        if (actual.isEmpty()) return 0
        val maxLen = maxOf(expected.length, actual.length)
        var matches = 0
        val remaining = actual.toMutableList()
        expected.forEach { ch ->
            val idx = remaining.indexOf(ch)
            if (idx >= 0) {
                matches++
                remaining.removeAt(idx)
            }
        }
        return ((matches.toFloat() / maxLen.toFloat()) * 100f).toInt().coerceIn(0, 99)
    }

    private fun normalizeHangulKeepSpaces(raw: String): String =
        raw.replace(Regex("[^\\p{IsHangul}\\s]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
