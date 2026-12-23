package com.example.engine

import com.example.data.db.StoryEntity
import com.example.data.db.StoryQuizQuestionEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.UUID
import kotlin.random.Random

enum class StoryQuizCategory(val dbKey: String, val label: String) {
    CHARACTERS("CHARACTERS", "Characters"),
    TOPIC("TOPIC", "Topic & Plot"),
    TWIST_LOCATION("TWIST_LOCATION", "Twist Location"),
    TWIST_CULPRIT("TWIST_CULPRIT", "Twist Culprit"),
    KOREAN_VOCAB("KOREAN_VOCAB", "Korean & Vocab");

    companion object {
        fun fromKey(key: String): StoryQuizCategory =
            entries.firstOrNull { it.dbKey.equals(key, ignoreCase = true) } ?: TOPIC
    }
}

data class StoryCharacter(
    val nameKo: String = "",
    val nameEn: String = "",
    val role: String = "",
    val action: String = ""
) {
    val displayName: String
        get() = listOf(nameKo, nameEn).filter { it.isNotBlank() }.joinToString(" (") +
            if (nameKo.isNotBlank() && nameEn.isNotBlank()) ")" else ""
}

data class StoryScene(
    val index: Int = 1,
    val heading: String = "",
    val koreanText: String = "",
    val englishText: String = "",
    val isTwistScene: Boolean = false
)

data class StoryVocabItem(
    val korean: String = "",
    val english: String = "",
    val grammarNote: String = ""
)

data class DraftQuizQuestion(
    val category: String,
    val prompt: String,
    val koreanFocus: String = "",
    val options: List<String>,
    val correctOptionIndex: Int,
    val explanation: String
)

/**
 * Pure-Kotlin Story Mode engine:
 * - Moshi-backed JSON serialization (works identically on Android and plain JVM unit tests)
 * - Deterministic offline twist story generator (used when offline / no API key / fallback)
 * - Deterministic 100-question fact/template assembler guaranteeing EXACTLY 100 distinct
 *   questions balanced across all 5 categories (20 each).
 */
object StoryEngine {

    const val TARGET_QUIZ_COUNT = 100
    const val PER_CATEGORY_TARGET = 20

    val DIFFICULTIES = listOf("Beginner", "Intermediate", "Upper-Int")
    val TOPICS = listOf("Mystery Cafe", "Midnight Subway", "Hanok Guest", "Lost Diary", "Rooftop Studio")

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val charListAdapter = moshi.adapter<List<StoryCharacter>>(
        Types.newParameterizedType(List::class.java, StoryCharacter::class.java)
    )
    private val sceneListAdapter = moshi.adapter<List<StoryScene>>(
        Types.newParameterizedType(List::class.java, StoryScene::class.java)
    )
    private val vocabListAdapter = moshi.adapter<List<StoryVocabItem>>(
        Types.newParameterizedType(List::class.java, StoryVocabItem::class.java)
    )
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    fun encodeCharacters(list: List<StoryCharacter>): String = charListAdapter.toJson(list)
    fun decodeCharacters(json: String): List<StoryCharacter> =
        runCatching { charListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())

    fun encodeScenes(list: List<StoryScene>): String = sceneListAdapter.toJson(list)
    fun decodeScenes(json: String): List<StoryScene> =
        runCatching { sceneListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())

    fun encodeVocab(list: List<StoryVocabItem>): String = vocabListAdapter.toJson(list)
    fun decodeVocab(json: String): List<StoryVocabItem> =
        runCatching { vocabListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())

    fun encodeOptions(list: List<String>): String = stringListAdapter.toJson(list)
    fun decodeOptions(json: String): List<String> =
        runCatching { stringListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())

    /** Builds a rich offline Korean twist story so Story Mode works reliably with zero API key/network. */
    fun buildOfflineTwistStory(
        topic: String = "Mystery Cafe",
        difficulty: String = "Beginner",
        storyId: String = "story_${UUID.randomUUID().toString().take(8)}"
    ): StoryEntity {
        val cleanTopic = topic.ifBlank { TOPICS.first() }
        val cleanDiff = difficulty.ifBlank { DIFFICULTIES.first() }

        val characters = listOf(
            StoryCharacter("민지", "Minji", "Cafe owner", "opened the bakery early and found the empty cake box"),
            StoryCharacter("준호", "Junho", "Regular student", "studied by the window every morning with iced americano"),
            StoryCharacter("서연", "Seoyeon", "Delivery courier", "dropped off milk and secretly swapped the cake to hide a mistake"),
            StoryCharacter("태민", "Taemin", "Barista", "brewed espresso and checked the receipt notebook"),
            StoryCharacter("지우", "Jiwu", "Local photographer", "took morning photos that captured the blue apron")
        )

        val scenes = listOf(
            StoryScene(
                index = 1,
                heading = "Morning Opening",
                koreanText = "아침 여섯 시에 민지는 작은 카페 문을 열었어요. 오늘 특별 생일 케이크를 손님에게 줘야 해요.",
                englishText = "At six in the morning, Minji opened the small cafe door. She has to give a special birthday cake to a customer today."
            ),
            StoryScene(
                index = 2,
                heading = "The Empty Box",
                koreanText = "냉장고를 열었을 때 케이크 상자가 비어 있었어요! 준호는 창가에서 커피를 마시며 놀랐어요.",
                englishText = "When she opened the fridge, the cake box was empty! Junho was surprised while drinking coffee by the window."
            ),
            StoryScene(
                index = 3,
                heading = "Checking the Clues",
                koreanText = "바리스타 태민은 영수증을 확인했고, 사진사 지우는 아침 사진 속에서 파란 앞치마를 발견했어요.",
                englishText = "Barista Taemin checked the receipt, and photographer Jiwu spotted a blue apron in the morning photos."
            ),
            StoryScene(
                index = 4,
                heading = "The Plot Twist!",
                koreanText = "사실 케이크를 가져간 사람은 도둑이 아니라 배달 기사 서연이었어요! 상자가 떨어질 뻔해서 새 케이크로 바꾸려고 몰래 가져갔어요.",
                englishText = "In fact, the person who took the cake was not a thief, but delivery courier Seoyeon! The box almost fell, so she secretly took it to swap it for a fresh cake.",
                isTwistScene = true
            ),
            StoryScene(
                index = 5,
                heading = "Warm Ending",
                koreanText = "서연은 새 딸기 케이크를 가지고 돌아왔고, 모두 함께 웃으며 따뜻한 커피를 마셨어요.",
                englishText = "Seoyeon returned with a fresh strawberry cake, and everyone laughed together while drinking warm coffee."
            )
        )

        val vocab = listOf(
            StoryVocabItem("카페", "cafe / coffee shop", "Loanword noun; place particle 에/에서"),
            StoryVocabItem("냉장고", "refrigerator", "냉 (cold) + 장 (storage) + 고 (room)"),
            StoryVocabItem("상자", "box", "Used with object marker 를: 상자를"),
            StoryVocabItem("영수증", "receipt", "Common cafe/shopping vocabulary"),
            StoryVocabItem("앞치마", "apron", "앞 (front) + 치마 (skirt)"),
            StoryVocabItem("비밀 / 사실", "secret / in fact", "사실 introduces a twist or reveal!"),
            StoryVocabItem("딸기", "strawberry", "Describes the fresh replacement cake"),
            StoryVocabItem("발견하다", "to discover / spot", "Past polite: 발견했어요"),
            StoryVocabItem("확인하다", "to check / verify", "Past polite: 확인했어요"),
            StoryVocabItem("돌아오다", "to come back / return", "Past polite: 돌아왔어요"),
            StoryVocabItem("웃다", "to laugh / smile", "Connective -으며: 웃으며 (while smiling)"),
            StoryVocabItem("가져가다", "to take away", "Modifier form: 가져간 사람 (person who took)")
        )

        val fullKo = scenes.joinToString("\n\n") { it.koreanText }
        val fullEn = scenes.joinToString("\n\n") { it.englishText }

        return StoryEntity(
            id = storyId,
            title = "The Missing Cake at $cleanTopic",
            koreanTitle = "사라진 생일 케이크의 비밀",
            topic = cleanTopic,
            difficulty = cleanDiff,
            summary = "When a special birthday cake disappears before opening at $cleanTopic, clues point to an unexpected twist.",
            fullKoreanText = fullKo,
            fullEnglishText = fullEn,
            charactersJson = encodeCharacters(characters),
            scenesJson = encodeScenes(scenes),
            twistMoment = "Scene 4 reveals nobody stole the cake — Seoyeon secretly swapped it after nearly dropping the box.",
            twistSceneIndex = 4,
            twistCulprit = "서연 (Seoyeon)",
            twistMotive = "She nearly dropped the cake box and wanted to replace it with a fresh strawberry cake before the customer arrived.",
            vocabJson = encodeVocab(vocab),
            source = "local",
            createdAtMs = System.currentTimeMillis()
        )
    }

    /**
     * Guarantees EXACTLY 100 distinct [StoryQuizQuestionEntity] rows tied to [story],
     * balanced evenly across all 5 [StoryQuizCategory] buckets (20 each).
     * Incorporates valid AI-generated questions first, then fills any remaining slots with
     * deterministic fact/template questions built directly from the story's saved metadata.
     */
    fun buildHundredQuestionBank(
        story: StoryEntity,
        aiQuestions: List<DraftQuizQuestion> = emptyList(),
        random: Random = Random(story.id.hashCode())
    ): List<StoryQuizQuestionEntity> {
        val buckets = StoryQuizCategory.entries.associateWith { mutableListOf<DraftQuizQuestion>() }
        val seenPrompts = mutableSetOf<String>()

        fun tryAdd(cat: StoryQuizCategory, draft: DraftQuizQuestion): Boolean {
            val cleanPrompt = draft.prompt.trim()
            val normPrompt = cleanPrompt.lowercase().replace(Regex("\\s+"), " ")
            if (cleanPrompt.isBlank() || normPrompt in seenPrompts) return false
            val validOpts = draft.options.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (validOpts.size < 2) return false
            val correctIdx = draft.correctOptionIndex.coerceIn(0, draft.options.lastIndex)
            val correctText = draft.options.getOrNull(correctIdx)?.trim().orEmpty()
            val finalIdx = validOpts.indexOf(correctText)
            if (finalIdx < 0) return false

            seenPrompts.add(normPrompt)
            buckets.getValue(cat).add(
                draft.copy(
                    category = cat.dbKey,
                    prompt = cleanPrompt,
                    options = validOpts,
                    correctOptionIndex = finalIdx
                )
            )
            return true
        }

        // 1) Keep valid AI questions first (respecting per-category target cap of 20)
        aiQuestions.forEach { q ->
            val cat = StoryQuizCategory.fromKey(q.category)
            if (buckets.getValue(cat).size < PER_CATEGORY_TARGET) {
                tryAdd(cat, q)
            }
        }

        // 2) Fill remaining slots deterministically from the story's saved facts
        val chars = decodeCharacters(story.charactersJson).ifEmpty {
            listOf(
                StoryCharacter("민지", "Minji", "Main character", "started the story"),
                StoryCharacter("준호", "Junho", "Friend", "watched what happened"),
                StoryCharacter("서연", "Seoyeon", "Key figure", "caused the plot twist"),
                StoryCharacter("태민", "Taemin", "Witness", "noticed a clue")
            )
        }
        val scenes = decodeScenes(story.scenesJson).ifEmpty {
            listOf(
                StoryScene(1, "Opening", story.fullKoreanText, story.fullEnglishText, isTwistScene = false),
                StoryScene(story.twistSceneIndex.coerceAtLeast(2), "Twist", story.twistMoment, story.twistMoment, isTwistScene = true)
            )
        }
        val vocab = decodeVocab(story.vocabJson).ifEmpty {
            listOf(
                StoryVocabItem("이야기", "story", "Core noun"),
                StoryVocabItem("비밀", "secret", "Often introduces twists"),
                StoryVocabItem("친구", "friend", "Core noun"),
                StoryVocabItem("사실", "in fact", "Twist connector")
            )
        }
        val twistScene = scenes.firstOrNull { it.isTwistScene }
            ?: scenes.firstOrNull { it.index == story.twistSceneIndex }
            ?: scenes.last()
        val culpritLabel = story.twistCulprit.ifBlank { chars.last().displayName }
        val motiveLabel = story.twistMotive.ifBlank { "to resolve a secret mistake before anyone noticed" }

        // Bucket 1: CHARACTERS (target 20)
        val charBucket = buckets.getValue(StoryQuizCategory.CHARACTERS)
        val charNames = chars.map { it.displayName }.distinct()
        var step = 0
        while (charBucket.size < PER_CATEGORY_TARGET && step < 120) {
            val c = chars[step % chars.size]
            val otherRoles = chars.filter { it.nameEn != c.nameEn }.map { it.role }.distinct().ifEmpty { listOf("Detective", "Neighbor", "Tourist") }
            val otherNames = charNames.filter { it != c.displayName }.ifEmpty { listOf("하늘 (Haneul)", "도윤 (Doyun)", "수아 (Sua)") }
            val otherActions = chars.filter { it.nameEn != c.nameEn }.map { it.action }.distinct().ifEmpty { listOf("left early", "read a letter", "called home") }
            val candidate = when (step % 4) {
                0 -> makeMcq(
                    category = StoryQuizCategory.CHARACTERS,
                    prompt = "[C${step + 1}] What is ${c.displayName}'s role in \"${story.title}\"?",
                    koreanFocus = c.nameKo,
                    correct = c.role,
                    distractors = otherRoles + listOf("News reporter", "Subway driver", "Teacher"),
                    explanation = "${c.displayName} is the ${c.role}.",
                    random = random
                )
                1 -> makeMcq(
                    category = StoryQuizCategory.CHARACTERS,
                    prompt = "[C${step + 1}] Which character in the story is described as the \"${c.role}\"?",
                    koreanFocus = c.nameKo,
                    correct = c.displayName,
                    distractors = otherNames + listOf("하늘 (Haneul)", "도윤 (Doyun)"),
                    explanation = "${c.displayName} plays the role of ${c.role}.",
                    random = random
                )
                2 -> makeMcq(
                    category = StoryQuizCategory.CHARACTERS,
                    prompt = "[C${step + 1}] What key action did ${c.displayName} take?",
                    koreanFocus = c.nameKo,
                    correct = c.action,
                    distractors = otherActions + listOf("moved to another city", "closed the shop forever"),
                    explanation = "In the story, ${c.displayName} ${c.action}.",
                    random = random
                )
                else -> makeMcq(
                    category = StoryQuizCategory.CHARACTERS,
                    prompt = "[C${step + 1}] Who is associated with the Hangul name \"${c.nameKo}\"?",
                    koreanFocus = c.nameKo,
                    correct = "${c.nameEn} (${c.role})",
                    distractors = chars.filter { it.nameEn != c.nameEn }.map { "${it.nameEn} (${it.role})" } + listOf("Sora (Librarian)", "Mina (Chef)"),
                    explanation = "${c.nameKo} romanizes to ${c.nameEn}, the ${c.role}.",
                    random = random
                )
            }
            tryAdd(StoryQuizCategory.CHARACTERS, candidate)
            step++
        }

        // Bucket 2: TOPIC & PLOT (target 20)
        val topicBucket = buckets.getValue(StoryQuizCategory.TOPIC)
        val distractorTopics = TOPICS.filter { !it.equals(story.topic, true) } + listOf("Space Station", "Ancient Temple", "Ski Resort")
        step = 0
        while (topicBucket.size < PER_CATEGORY_TARGET && step < 120) {
            val s = scenes[step % scenes.size]
            val candidate = when (step % 4) {
                0 -> makeMcq(
                    category = StoryQuizCategory.TOPIC,
                    prompt = "[T${step + 1}] What is the central topic/setting of \"${story.title}\"?",
                    koreanFocus = story.koreanTitle,
                    correct = story.topic,
                    distractors = distractorTopics,
                    explanation = "This ${story.difficulty} story centers on ${story.topic}.",
                    random = random
                )
                1 -> makeMcq(
                    category = StoryQuizCategory.TOPIC,
                    prompt = "[T${step + 1}] What is the main summary of Scene ${s.index} (\"${s.heading}\")?",
                    koreanFocus = s.koreanText.take(28),
                    correct = s.englishText.take(90),
                    distractors = scenes.filter { it.index != s.index }.map { it.englishText.take(90) } + listOf("Everyone goes to sleep without any mystery."),
                    explanation = "Scene ${s.index}: ${s.englishText}",
                    random = random
                )
                2 -> makeMcq(
                    category = StoryQuizCategory.TOPIC,
                    prompt = "[T${step + 1}] Which title best matches the Korean title \"${story.koreanTitle}\"?",
                    koreanFocus = story.koreanTitle,
                    correct = story.title,
                    distractors = listOf("The Forgotten Train Ticket", "A Rainy Day in Busan", "Cooking Class Surprise", "Midnight at the Library"),
                    explanation = "\"${story.koreanTitle}\" pairs with \"${story.title}\".",
                    random = random
                )
                else -> makeMcq(
                    category = StoryQuizCategory.TOPIC,
                    prompt = "[T${step + 1}] Which statement matches Scene ${s.index} of the story?",
                    koreanFocus = s.heading,
                    correct = "${s.heading}: ${story.summary.take(75)}",
                    distractors = listOf("The story takes place in outer space.", "No characters speak to each other.", "The setting changes to a submarine."),
                    explanation = "Story summary: ${story.summary}",
                    random = random
                )
            }
            tryAdd(StoryQuizCategory.TOPIC, candidate)
            step++
        }

        // Bucket 3: TWIST LOCATION / SCENE (target 20)
        val locBucket = buckets.getValue(StoryQuizCategory.TWIST_LOCATION)
        val nonTwistHeadings = scenes.filter { it.index != twistScene.index }.map { "Scene ${it.index}: ${it.heading}" }
            .ifEmpty { listOf("Scene 1: Opening", "Scene 2: Setup", "Scene 3: Clues") }
        step = 0
        while (locBucket.size < PER_CATEGORY_TARGET && step < 120) {
            val variant = step % 4
            val refScene = scenes[step % scenes.size]
            val candidate = when (variant) {
                0 -> makeMcq(
                    category = StoryQuizCategory.TWIST_LOCATION,
                    prompt = "[L${step + 1}] In which scene does the big plot twist happen?",
                    koreanFocus = twistScene.heading,
                    correct = "Scene ${twistScene.index}: ${twistScene.heading}",
                    distractors = nonTwistHeadings + listOf("Epilogue: Credits"),
                    explanation = story.twistMoment.ifBlank { "The twist unfolds in Scene ${twistScene.index}." },
                    random = random
                )
                1 -> makeMcq(
                    category = StoryQuizCategory.TWIST_LOCATION,
                    prompt = "[L${step + 1}] Does Scene ${refScene.index} (\"${refScene.heading}\") contain the main twist reveal?",
                    koreanFocus = refScene.heading,
                    correct = if (refScene.index == twistScene.index) "Yes — Scene ${refScene.index} reveals the twist" else "No — the twist happens in Scene ${twistScene.index}",
                    distractors = listOf(
                        if (refScene.index == twistScene.index) "No — there is no twist in Scene ${refScene.index}" else "Yes — Scene ${refScene.index} is the twist reveal",
                        "The twist was cut from the story",
                        "The twist only appears in the vocab list"
                    ),
                    explanation = "Main twist scene: Scene ${twistScene.index} (${twistScene.heading}).",
                    random = random
                )
                2 -> makeMcq(
                    category = StoryQuizCategory.TWIST_LOCATION,
                    prompt = "[L${step + 1}] Which moment describes the documented twist in \"${story.title}\"?",
                    koreanFocus = "반전 (twist)",
                    correct = story.twistMoment.take(95),
                    distractors = listOf(
                        "The shop closes permanently before anyone arrives.",
                        "A stranger mails an unrelated postcard.",
                        "The lights stay off during the entire story."
                    ),
                    explanation = "Twist moment: ${story.twistMoment}",
                    random = random
                )
                else -> makeMcq(
                    category = StoryQuizCategory.TWIST_LOCATION,
                    prompt = "[L${step + 1}] What happens immediately before or at Scene ${twistScene.index}?",
                    koreanFocus = twistScene.koreanText.take(26),
                    correct = "Scene ${twistScene.index} (\"${twistScene.heading}\") reveals the truth behind the mystery",
                    distractors = listOf(
                        "Scene 1 solves everything immediately",
                        "The twist is hidden outside the scenes",
                        "Scene 99 introduces a brand new galaxy"
                    ),
                    explanation = "The twist lands in Scene ${twistScene.index}: ${twistScene.heading}.",
                    random = random
                )
            }
            tryAdd(StoryQuizCategory.TWIST_LOCATION, candidate)
            step++
        }

        // Bucket 4: TWIST CULPRIT & MOTIVE (target 20)
        val culpritBucket = buckets.getValue(StoryQuizCategory.TWIST_CULPRIT)
        val otherCharNames = charNames.filter { !culpritLabel.contains(it.substringBefore(" ")) && !culpritLabel.contains(it) }
            .ifEmpty { listOf("민지 (Minji)", "준호 (Junho)", "태민 (Taemin)") }
        step = 0
        while (culpritBucket.size < PER_CATEGORY_TARGET && step < 120) {
            val candidate = when (step % 4) {
                0 -> makeMcq(
                    category = StoryQuizCategory.TWIST_CULPRIT,
                    prompt = "[M${step + 1}] Who caused the plot twist in \"${story.title}\"?",
                    koreanFocus = culpritLabel.substringBefore(" "),
                    correct = culpritLabel,
                    distractors = otherCharNames + listOf("An unknown tourist", "The building guard"),
                    explanation = "$culpritLabel was behind the twist.",
                    random = random
                )
                1 -> makeMcq(
                    category = StoryQuizCategory.TWIST_CULPRIT,
                    prompt = "[M${step + 1}] Why did $culpritLabel cause the twist?",
                    koreanFocus = "이유 (motive)",
                    correct = motiveLabel.take(95),
                    distractors = listOf(
                        "To win a singing contest downtown",
                        "To hide a broken bicycle from a neighbor",
                        "To escape on an overnight ferry"
                    ),
                    explanation = "Motive: $motiveLabel",
                    random = random
                )
                2 -> makeMcq(
                    category = StoryQuizCategory.TWIST_CULPRIT,
                    prompt = "[M${step + 1}] Was the motive behind $culpritLabel's twist explained in the story?",
                    koreanFocus = culpritLabel.substringBefore(" "),
                    correct = "Yes: ${motiveLabel.take(75)}",
                    distractors = listOf(
                        "No, the story never names who caused the twist",
                        "It was caused by a wild seagull",
                        "Nobody acted at all during the twist"
                    ),
                    explanation = "$culpritLabel acted because: $motiveLabel",
                    random = random
                )
                else -> makeMcq(
                    category = StoryQuizCategory.TWIST_CULPRIT,
                    prompt = "[M${step + 1}] Which character is NOT the culprit behind the twist?",
                    koreanFocus = "범인 (culprit)",
                    correct = otherCharNames[step % otherCharNames.size],
                    distractors = listOf(culpritLabel, "The person who caused the Scene ${twistScene.index} twist", "The twist culprit himself/herself"),
                    explanation = "The actual twist culprit is $culpritLabel, not ${otherCharNames[step % otherCharNames.size]}.",
                    random = random
                )
            }
            tryAdd(StoryQuizCategory.TWIST_CULPRIT, candidate)
            step++
        }

        // Bucket 5: KOREAN & VOCAB (target 20)
        val vocabBucket = buckets.getValue(StoryQuizCategory.KOREAN_VOCAB)
        step = 0
        while (vocabBucket.size < PER_CATEGORY_TARGET && step < 160) {
            val v = vocab[step % vocab.size]
            val otherEn = vocab.filter { it.korean != v.korean }.map { it.english }.distinct().ifEmpty { listOf("window", "train", "apple") }
            val otherKo = vocab.filter { it.korean != v.korean }.map { it.korean }.distinct().ifEmpty { listOf("창문", "기차", "사과") }
            val candidate = when (step % 4) {
                0 -> makeMcq(
                    category = StoryQuizCategory.KOREAN_VOCAB,
                    prompt = "[V${step + 1}] What does the Korean word \"${v.korean}\" mean in the story?",
                    koreanFocus = v.korean,
                    correct = v.english,
                    distractors = otherEn,
                    explanation = "${v.korean} = ${v.english}. ${v.grammarNote}",
                    random = random
                )
                1 -> makeMcq(
                    category = StoryQuizCategory.KOREAN_VOCAB,
                    prompt = "[V${step + 1}] Which Korean word from the story means \"${v.english}\"?",
                    koreanFocus = v.korean,
                    correct = v.korean,
                    distractors = otherKo,
                    explanation = "\"${v.english}\" is \"${v.korean}\" in Korean. ${v.grammarNote}",
                    random = random
                )
                2 -> makeMcq(
                    category = StoryQuizCategory.KOREAN_VOCAB,
                    prompt = "[V${step + 1}] Grammar / usage note check for \"${v.korean}\":",
                    koreanFocus = v.korean,
                    correct = v.grammarNote.ifBlank { "Key vocabulary word meaning ${v.english}" },
                    distractors = vocab.filter { it.korean != v.korean && it.grammarNote.isNotBlank() }.map { it.grammarNote }.distinct() + listOf("Not a Korean word at all"),
                    explanation = "${v.korean} (${v.english}): ${v.grammarNote}",
                    random = random
                )
                else -> makeMcq(
                    category = StoryQuizCategory.KOREAN_VOCAB,
                    prompt = "[V${step + 1}] Pick the matching KO → EN pair from this story's vocab list:",
                    koreanFocus = v.korean,
                    correct = "${v.korean} → ${v.english}",
                    distractors = otherKo.take(3).mapIndexed { i, ko -> "$ko → ${otherEn.getOrElse((i + 1) % otherEn.size) { "mystery" }}" },
                    explanation = "Correct match: ${v.korean} → ${v.english}.",
                    random = random
                )
            }
            tryAdd(StoryQuizCategory.KOREAN_VOCAB, candidate)
            step++
        }

        // Convert all 5 buckets (20 each = 100 total) to Room entities with stable distinct IDs
        val entities = mutableListOf<StoryQuizQuestionEntity>()
        StoryQuizCategory.entries.forEach { cat ->
            buckets.getValue(cat).take(PER_CATEGORY_TARGET).forEachIndexed { idx, draft ->
                val padded = (idx + 1).toString().padStart(2, '0')
                entities.add(
                    StoryQuizQuestionEntity(
                        id = "${story.id}_${cat.dbKey}_$padded",
                        storyId = story.id,
                        category = cat.dbKey,
                        prompt = draft.prompt,
                        koreanFocus = draft.koreanFocus,
                        optionsJson = encodeOptions(draft.options),
                        correctOptionIndex = draft.correctOptionIndex,
                        explanation = draft.explanation
                    )
                )
            }
        }
        return entities
    }

    private fun makeMcq(
        category: StoryQuizCategory,
        prompt: String,
        koreanFocus: String,
        correct: String,
        distractors: List<String>,
        explanation: String,
        random: Random
    ): DraftQuizQuestion {
        val cleanCorrect = correct.trim()
        val chosenDistractors = distractors
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(cleanCorrect, ignoreCase = true) }
            .distinct()
            .take(3)
        val fallbackPool = listOf("Option A (unrelated)", "Option B (different scene)", "Option C (different word)")
        val opts = (listOf(cleanCorrect) + chosenDistractors + fallbackPool)
            .distinct()
            .take(4)
            .shuffled(random)
        val correctIdx = opts.indexOf(cleanCorrect).coerceAtLeast(0)
        return DraftQuizQuestion(
            category = category.dbKey,
            prompt = prompt,
            koreanFocus = koreanFocus,
            options = opts,
            correctOptionIndex = correctIdx,
            explanation = explanation
        )
    }
}
