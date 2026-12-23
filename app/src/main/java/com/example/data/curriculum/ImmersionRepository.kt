package com.example.data.curriculum

data class YouTubePhrase(
    val id: String,
    val koreanQuery: String,
    val romanization: String,
    val englishMeaning: String,
    val category: String,
    val level: String,
    val tip: String
)

data class MinimalPairDrill(
    val id: String,
    val title: String,
    val contrastTag: String,
    val optionA: String,
    val meaningA: String,
    val optionB: String,
    val meaningB: String,
    val optionC: String? = null,
    val meaningC: String? = null,
    val tip: String
)

/**
 * Curated Korean YouTube immersion search queries + Minimal Pair & Liaison audio drills.
 */
object ImmersionRepository {

    val youtubePhrases: List<YouTubePhrase> = listOf(
        YouTubePhrase("yt_vlog_1", "일상 브이로그 한국어 자막", "ilsang beuirogeu hangugeo jamak", "Daily life vlog with Korean subtitles", "Daily Vlogs", "A1–A2", "Great for hearing natural polite sentences & everyday routines."),
        YouTubePhrase("yt_vlog_2", "서울 직장인 브이로그", "seoul jikjangin beuirogeu", "Seoul office worker vlog", "Daily Vlogs", "A2–B1", "Repeated morning commute, coffee, and work vocabulary."),
        YouTubePhrase("yt_slow_1", "쉬운 한국어 이야기", "swiun hangugeo iyagi", "Easy Korean stories", "Slow Stories", "A1", "Slow, clear narration built for comprehensible input."),
        YouTubePhrase("yt_slow_2", "초급 한국어 듣기 연습", "chogeup hangugeo deutgi yeonseup", "Beginner Korean listening practice", "Slow Stories", "A1", "Short dialogues repeated at careful speed."),
        YouTubePhrase("yt_cafe_1", "서울 카페 투어 브이로그", "seoul kape tueo beuirogeu", "Seoul café tour vlog", "Food & Café", "A1–A2", "Hear real café orders: 한 잔 주세요, 포장해 주세요!"),
        YouTubePhrase("yt_conv_1", "한국 편의점 신상 리뷰", "hanguk pyeonuijeom sinsang ribyu", "Korean convenience store new snacks review", "Food & Café", "A1–A2", "Fun break-time videos full of taste & price words (맛있어요, 원)."),
        YouTubePhrase("yt_cook_1", "초간단 한식 레시피", "chogandan hansik resipi", "Super simple Korean food recipe", "Food & Café", "A2", "Hear imperative verbs constantly: 넣으세요, 섞으세요!"),
        YouTubePhrase("yt_travel_1", "서울 지하철 타는 법", "seoul jihacheol taneun beop", "How to ride the Seoul subway", "Travel", "A1–A2", "Useful signs, station names, and direction phrases."),
        YouTubePhrase("yt_podcast_1", "한국어 팟캐스트 자막", "hangugeo patkaeseuteu jamak", "Korean podcast with subtitles", "Podcasts", "A2–B1", "Turn on Korean CC and shadow one short sentence per break."),
        YouTubePhrase("yt_shadow_1", "한국어 쉐도잉 초급", "hangugeo swedoing chogeup", "Korean shadowing for beginners", "Speaking", "A1–A2", "Pause-and-repeat drills to lock in Korean intonation."),
        YouTubePhrase("yt_kid_1", "한국어 동화 자막", "hangugeo donghwa jamak", "Korean fairy tales with subtitles", "Slow Stories", "A1", "Simple repeated past tense (-았/었어요) & animal/nature words."),
        YouTubePhrase("yt_market_1", "전통시장 먹방 서울", "jeontongsijang meokbang seoul", "Traditional Seoul market street food", "Food & Café", "A2", "Real fast numbers, prices (얼마예요?), and polite vendor exchanges.")
    )

    val youtubeCategories: List<String> by lazy {
        listOf("All") + youtubePhrases.map { it.category }.distinct()
    }

    val minimalPairs: List<MinimalPairDrill> = listOf(
        MinimalPairDrill("mp_g", "Velar Stop 3-Way", "ㄱ / ㅋ / ㄲ", "달", "moon", "탈", "mask", "딸", "daughter", "Plain = soft, Aspirated ㅌ = puff of air, Tense ㄸ = tight & higher pitch."),
        MinimalPairDrill("mp_k", "K-Sound 3-Way", "ㄱ / ㅋ / ㄲ", "공", "ball", "콩", "bean", "꽁", "freeze/tight", "Put your hand by your mouth: feel air on 콩 (ㅋ), almost none on 꽁 (ㄲ)!"),
        MinimalPairDrill("mp_b", "Lip Stop 3-Way", "ㅂ / ㅍ / ㅃ", "불", "fire / light", "풀", "grass / glue", "뿔", "horn", "ㅍ bursts air; ㅃ snaps tightly from closed lips."),
        MinimalPairDrill("mp_s", "S-Sound Contrast", "ㅅ / ㅆ", "사다", "to buy", "싸다", "to be cheap", null, null, "ㅅ is breathy and relaxed; ㅆ is sharp and tense with crisp hiss."),
        MinimalPairDrill("mp_j", "J-Sound 3-Way", "ㅈ / ㅊ / ㅉ", "자다", "to sleep", "차다", "to kick / be cold", "짜다", "to be salty", "Listen for the puff of air on 차 (ㅊ) vs sharp tension on 짜 (ㅉ)."),
        MinimalPairDrill("mp_eo_o", "Open vs Rounded Vowel", "ㅓ / ㅗ", "서", "west / stand", "소", "cow", null, null, "어 = relaxed jaw slightly open; 오 = tightly rounded lips pushed forward."),
        MinimalPairDrill("mp_eu_u", "Flat vs Rounded Vowel", "ㅡ / ㅜ", "그", "that", "구", "nine", null, null, "Smile wide flat for 으 (ㅡ); pucker tight lips for 우 (ㅜ)."),
        MinimalPairDrill("mp_bang", "Bread vs Room", "ㅂ / ㅃ", "방", "room", "빵", "bread", null, null, "A classic café/home mix-up! 빵 has tight tense ㅃ."),
        MinimalPairDrill("mp_liaison", "Liaison Ear Check", "연음 Rule", "먹어", "eat (spoken [머거])", "일어", "language / stand up", "한국어", "Korean ([한구거])", "Never pause between Batchim and a silent ㅇ — slide straight across!")
    )
}
