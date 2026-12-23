package com.example.engine

enum class PolitenessRegister(val label: String, val endingHint: String) {
    CASUAL("Casual (반말)", "Use -아/어 / -줘 (close friend)"),
    POLITE("Polite (-요 / -세요)", "Use -(으)세요 / -아/어 주세요"),
    FORMAL("Formal (-십시오)", "Use -(으)십시오 / -아/어 주십시오")
}

data class CommandChallenge(
    val id: String,
    val scenario: String,
    val targetRegister: PolitenessRegister,
    val objectKeywords: List<String>,
    val expectedObjectWithParticle: String?, // e.g., "물을"
    val wrongParticleExample: String?, // e.g., "물를"
    val verbStems: List<String>, // accepted stems/forms
    val modelAnswer: String,
    val alternatives: List<String>,
    val grammarTip: String
)

data class CommandEvaluation(
    val scorePercent: Int,
    val passed: Boolean,
    val intentMatched: Boolean,
    val objectMatched: Boolean,
    val particleOk: Boolean,
    val registerMatched: Boolean,
    val feedbackLines: List<String>,
    val syllableDiff: List<KoreanGrammarEngine.SyllableDiff>,
    val modelAnswer: String,
    val alternatives: List<String>
)

/**
 * Smart offline evaluator for "Tell Someone What To Do" Korean command challenges.
 * Checks verb intent, object noun, Batchim particle accuracy, and politeness register!
 */
object CommandChallengeEngine {

    val challenges: List<CommandChallenge> = listOf(
        CommandChallenge(
            id = "cmd_water_polite",
            scenario = "Politely ask a server to give you some water.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("물"),
            expectedObjectWithParticle = "물을",
            wrongParticleExample = "물를",
            verbStems = listOf("주", "갖다 주", "부탁"),
            modelAnswer = "물 좀 주세요",
            alternatives = listOf("물을 주세요", "물 주세요", "물 좀 부탁해요"),
            grammarTip = "물 ends in Batchim ㄹ -> use 을 (or drop the particle naturally with 좀: '물 좀 주세요')."
        ),
        CommandChallenge(
            id = "cmd_door_polite",
            scenario = "Politely ask a coworker to close the door.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("문"),
            expectedObjectWithParticle = "문을",
            wrongParticleExample = "문를",
            verbStems = listOf("닫"),
            modelAnswer = "문을 닫아 주세요",
            alternatives = listOf("문 좀 닫아 주세요", "문 닫으세요", "문을 닫으세요"),
            grammarTip = "문 ends in ㄴ Batchim -> object particle 을. 닫다 + -아 주세요 = 'please close it for me'."
        ),
        CommandChallenge(
            id = "cmd_window_open_casual",
            scenario = "Tell your close friend to open the window.",
            targetRegister = PolitenessRegister.CASUAL,
            objectKeywords = listOf("창문"),
            expectedObjectWithParticle = "창문을",
            wrongParticleExample = "창문를",
            verbStems = listOf("열"),
            modelAnswer = "창문 열어 줘",
            alternatives = listOf("창문을 열어", "창문 열어", "창문을 열어 줘"),
            grammarTip = "창문 (window) + 열어 (open). Casual friends use -아/어 or -아/어 줘."
        ),
        CommandChallenge(
            id = "cmd_wait_polite",
            scenario = "Politely tell someone to wait just a moment.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("잠깐", "잠시"),
            expectedObjectWithParticle = null,
            wrongParticleExample = null,
            verbStems = listOf("기다"),
            modelAnswer = "잠깐만 기다려 주세요",
            alternatives = listOf("잠시만 기다려 주세요", "잠깐 기다리세요", "잠깐만 기다리세요"),
            grammarTip = "잠깐만 / 잠시만 ('just a moment') softens commands naturally."
        ),
        CommandChallenge(
            id = "cmd_stop_taxi",
            scenario = "Ask the taxi driver politely to stop right here.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("여기"),
            expectedObjectWithParticle = "여기에서",
            wrongParticleExample = null,
            verbStems = listOf("멈춰", "멈추", "세워", "세우"),
            modelAnswer = "여기서 세워 주세요",
            alternatives = listOf("여기에서 멈춰 주세요", "여기 세워 주세요", "여기 멈추세요"),
            grammarTip = "Both 세워 주세요 (pull over/stop vehicle) and 멈춰 주세요 (stop) sound natural!"
        ),
        CommandChallenge(
            id = "cmd_speak_slowly",
            scenario = "Politely ask a Korean speaker to speak slowly.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("천천히"),
            expectedObjectWithParticle = null,
            wrongParticleExample = null,
            verbStems = listOf("말", "말씀"),
            modelAnswer = "천천히 말해 주세요",
            alternatives = listOf("천천히 말씀해 주세요", "천천히 말하세요"),
            grammarTip = "천천히 ('slowly') goes right before the verb 말해 주세요."
        ),
        CommandChallenge(
            id = "cmd_sit_polite",
            scenario = "Invite a guest politely to sit down here.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("여기"),
            expectedObjectWithParticle = "여기에",
            wrongParticleExample = null,
            verbStems = listOf("앉"),
            modelAnswer = "여기에 앉으세요",
            alternatives = listOf("여기 앉으세요", "여기 앉아 주세요"),
            grammarTip = "앉다 has a double Batchim (ㄵ), so add -으세요 -> 앉으세요 [안즈세요]."
        ),
        CommandChallenge(
            id = "cmd_light_off_casual",
            scenario = "Tell your younger sibling to turn off the light.",
            targetRegister = PolitenessRegister.CASUAL,
            objectKeywords = listOf("불"),
            expectedObjectWithParticle = "불을",
            wrongParticleExample = "불를",
            verbStems = listOf("꺼", "끄"),
            modelAnswer = "불 꺼 줘",
            alternatives = listOf("불을 꺼", "불 꺼", "불을 꺼 줘"),
            grammarTip = "끄다 drops ㅡ before -어 -> 꺼. Keep it casual for a younger sibling."
        ),
        CommandChallenge(
            id = "cmd_phone_off_formal",
            scenario = "Formally instruct an audience to turn off their phones.",
            targetRegister = PolitenessRegister.FORMAL,
            objectKeywords = listOf("휴대폰", "핸드폰", "전화기"),
            expectedObjectWithParticle = "휴대폰을",
            wrongParticleExample = "휴대폰를",
            verbStems = listOf("꺼", "끄"),
            modelAnswer = "휴대폰을 꺼 주십시오",
            alternatives = listOf("휴대폰을 끄십시오", "핸드폰을 꺼 주십시오"),
            grammarTip = "Formal announcements end with -(으)십시오 or -아/어 주십시오."
        ),
        CommandChallenge(
            id = "cmd_read_book_polite",
            scenario = "Politely ask a student to read the book.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("책"),
            expectedObjectWithParticle = "책을",
            wrongParticleExample = "책를",
            verbStems = listOf("읽"),
            modelAnswer = "책을 읽으세요",
            alternatives = listOf("책을 읽어 주세요", "책 읽으세요"),
            grammarTip = "책 ends in ㄱ Batchim -> 을. 읽다 + -으세요 = 읽으세요 [일그세요]."
        ),
        CommandChallenge(
            id = "cmd_americano_polite",
            scenario = "Order one iced americano politely at a Seoul café.",
            targetRegister = PolitenessRegister.POLITE,
            objectKeywords = listOf("아메리카노", "커피"),
            expectedObjectWithParticle = null,
            wrongParticleExample = null,
            verbStems = listOf("주", "부탁"),
            modelAnswer = "아이스 아메리카노 한 잔 주세요",
            alternatives = listOf("아메리카노 주세요", "아이스 아메리카노 주세요", "커피 한 잔 주세요"),
            grammarTip = "Native number 한 + counter 잔 (cup) + 주세요!"
        ),
        CommandChallenge(
            id = "cmd_eat_casual",
            scenario = "Tell your best friend to eat a meal!",
            targetRegister = PolitenessRegister.CASUAL,
            objectKeywords = listOf("밥"),
            expectedObjectWithParticle = "밥을",
            wrongParticleExample = "밥를",
            verbStems = listOf("먹"),
            modelAnswer = "밥 먹어",
            alternatives = listOf("밥을 먹어", "밥 좀 먹어"),
            grammarTip = "With close friends use 먹어; with elders always honorify to 드세요!"
        )
    )

    fun evaluate(challenge: CommandChallenge, rawAnswer: String): CommandEvaluation {
        val clean = rawAnswer.replace(Regex("[^\\p{IsHangul}\\s]"), "").replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) {
            return CommandEvaluation(
                scorePercent = 0,
                passed = false,
                intentMatched = false,
                objectMatched = false,
                particleOk = false,
                registerMatched = false,
                feedbackLines = listOf("Type or speak your Korean command first."),
                syllableDiff = emptyList(),
                modelAnswer = challenge.modelAnswer,
                alternatives = challenge.alternatives
            )
        }

        val intentMatched = challenge.verbStems.any { clean.contains(it) }
        val objectMatched = challenge.objectKeywords.any { clean.contains(it) }

        val wrongParticle = challenge.wrongParticleExample != null && clean.contains(challenge.wrongParticleExample)
        val particleOk = !wrongParticle

        val isFormal = clean.endsWith("십시오") || clean.endsWith("ㅂ니다") || clean.endsWith("습니다") || clean.endsWith("하세요") && challenge.targetRegister == PolitenessRegister.FORMAL
        val isPolite = clean.endsWith("세요") || clean.endsWith("주세요") || clean.endsWith("해요") || clean.endsWith("어요") || clean.endsWith("아요")
        val isCasual = !isFormal && !isPolite && clean.isNotBlank()

        val registerMatched = when (challenge.targetRegister) {
            PolitenessRegister.FORMAL -> clean.endsWith("십시오") || clean.endsWith("주십시오")
            PolitenessRegister.POLITE -> isPolite
            PolitenessRegister.CASUAL -> isCasual
        }

        var score = 0
        if (intentMatched) score += 45
        if (objectMatched) score += 25
        if (particleOk) score += 10
        if (registerMatched) score += 20

        // Exact match bonus
        val exactMatch = clean == challenge.modelAnswer.replace(" ", "").let { challenge.modelAnswer } ||
            challenge.alternatives.any { it.replace(" ", "") == clean.replace(" ", "") } ||
            challenge.modelAnswer.replace(" ", "") == clean.replace(" ", "")
        if (exactMatch) score = 100

        val feedback = mutableListOf<String>()
        if (exactMatch) {
            feedback.add("Natural and spot-on Korean!")
        } else {
            if (intentMatched) feedback.add("✓ Action verb intent understood.")
            else feedback.add("✗ Try using a matching action verb (like ${challenge.verbStems.first()}...).")

            if (objectMatched) feedback.add("✓ Right target object/adverb.")
            else feedback.add("✗ Include the key word (${challenge.objectKeywords.first()}).")

            if (!particleOk && challenge.expectedObjectWithParticle != null) {
                feedback.add("✗ Check the Batchim particle! Use \"${challenge.expectedObjectWithParticle}\" instead of \"${challenge.wrongParticleExample}\".")
            }

            if (registerMatched) {
                feedback.add("✓ Politeness level matches ${challenge.targetRegister.label}.")
            } else {
                feedback.add("✗ Politeness mismatch — ${challenge.targetRegister.endingHint}.")
            }
        }

        // Best reference diff
        val bestRef = (listOf(challenge.modelAnswer) + challenge.alternatives)
            .maxByOrNull { ref ->
                KoreanGrammarEngine.diffSyllables(ref, clean).count { it.matched }
            } ?: challenge.modelAnswer

        return CommandEvaluation(
            scorePercent = score.coerceIn(0, 100),
            passed = score >= 75,
            intentMatched = intentMatched,
            objectMatched = objectMatched,
            particleOk = particleOk,
            registerMatched = registerMatched,
            feedbackLines = feedback,
            syllableDiff = KoreanGrammarEngine.diffSyllables(bestRef, clean),
            modelAnswer = challenge.modelAnswer,
            alternatives = challenge.alternatives
        )
    }
}
