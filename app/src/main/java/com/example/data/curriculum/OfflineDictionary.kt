package com.example.data.curriculum

import com.example.engine.KoreanGrammarEngine

data class LocalDictWord(
    val korean: String,
    val english: String,
    val romanization: String,
    val category: String, // "Greeting", "Verb", "Adjective", "Food", "Place", "People", "Time", "Object", "Travel", "Expression"
    val isVerb: Boolean = false,
    val exampleKo: String = "",
    val exampleEn: String = ""
)

/**
 * Bundled offline searchable Korean dictionary (zero network required).
 */
object OfflineDictionary {
    val entries: List<LocalDictWord> = listOf(
        // Greetings & Core Expressions
        LocalDictWord("안녕하세요", "hello / hi (polite)", "annyeonghaseyo", "Greeting", false, "안녕하세요! 반가워요.", "Hello! Nice to meet you."),
        LocalDictWord("안녕", "hi / bye (casual)", "annyeong", "Greeting"),
        LocalDictWord("감사합니다", "thank you (formal)", "gamsahamnida", "Greeting"),
        LocalDictWord("고맙다", "to be thankful", "gomapda", "Verb", true, "정말 고마워요.", "Thank you so much."),
        LocalDictWord("죄송합니다", "I'm sorry (formal)", "joesonghamnida", "Greeting"),
        LocalDictWord("미안하다", "to be sorry", "mianhada", "Adjective", true, "늦어서 미안해요.", "Sorry for being late."),
        LocalDictWord("실례합니다", "excuse me", "sillyehamnida", "Greeting"),
        LocalDictWord("괜찮다", "to be okay / fine", "gwaenchanta", "Adjective", true, "괜찮아요!", "It's okay!"),
        LocalDictWord("부탁하다", "to request / ask a favor", "butakhada", "Verb", true, "잘 부탁해요.", "Please take care of this."),
        LocalDictWord("네", "yes (polite)", "ne", "Expression"),
        LocalDictWord("예", "yes (formal)", "ye", "Expression"),
        LocalDictWord("아니요", "no (polite)", "aniyo", "Expression"),
        LocalDictWord("잠깐만", "just a moment", "jamkkanman", "Expression", false, "잠깐만 기다려 주세요.", "Please wait a moment."),
        LocalDictWord("천천히", "slowly", "cheoncheonhi", "Expression", false, "천천히 말해 주세요.", "Please speak slowly."),
        LocalDictWord("다시", "again", "dasi", "Expression", false, "다시 말해 주세요.", "Please say it again."),
        LocalDictWord("조용히", "quietly", "joyonghi", "Expression"),
        LocalDictWord("정말", "really / truly", "jeongmal", "Expression"),
        LocalDictWord("아주", "very", "aju", "Expression"),
        LocalDictWord("너무", "too / very", "neomu", "Expression"),
        LocalDictWord("조금", "a little", "jogeum", "Expression"),
        LocalDictWord("많이", "a lot", "mani", "Expression"),
        LocalDictWord("빨리", "quickly / fast", "ppalli", "Expression"),
        LocalDictWord("지금", "now", "jigeum", "Time"),
        LocalDictWord("여기", "here", "yeogi", "Place"),
        LocalDictWord("거기", "there", "geogi", "Place"),
        LocalDictWord("저기", "over there", "jeogi", "Place"),
        LocalDictWord("어디", "where", "eodi", "Expression"),
        LocalDictWord("무엇", "what", "mueot", "Expression"),
        LocalDictWord("누구", "who", "nugu", "Expression"),
        LocalDictWord("언제", "when", "eonje", "Expression"),
        LocalDictWord("왜", "why", "wae", "Expression"),
        LocalDictWord("어떻게", "how", "eotteoke", "Expression"),
        LocalDictWord("얼마", "how much", "eolma", "Expression"),

        // Core Verbs
        LocalDictWord("가다", "to go", "gada", "Verb", true, "서울에 가요.", "I go to Seoul."),
        LocalDictWord("오다", "to come", "oda", "Verb", true, "여기로 오세요.", "Please come here."),
        LocalDictWord("먹다", "to eat", "meokda", "Verb", true, "밥을 먹어요.", "I eat rice."),
        LocalDictWord("마시다", "to drink", "masida", "Verb", true, "물을 마셔요.", "I drink water."),
        LocalDictWord("보다", "to see / watch / look", "boda", "Verb", true, "영화를 봐요.", "I watch a movie."),
        LocalDictWord("듣다", "to listen / hear", "deutda", "Verb", true, "한국어를 들어요.", "I listen to Korean."),
        LocalDictWord("말하다", "to speak / tell", "malhada", "Verb", true, "천천히 말하세요.", "Please speak slowly."),
        LocalDictWord("읽다", "to read", "ikda", "Verb", true, "책을 읽어요.", "I read a book."),
        LocalDictWord("쓰다", "to write / use", "sseuda", "Verb", true, "한글을 써요.", "I write Hangul."),
        LocalDictWord("배우다", "to learn", "baeuda", "Verb", true, "한국어를 배워요.", "I learn Korean."),
        LocalDictWord("가르치다", "to teach", "gareuchida", "Verb", true),
        LocalDictWord("공부하다", "to study", "gongbuhada", "Verb", true),
        LocalDictWord("일하다", "to work", "ilhada", "Verb", true),
        LocalDictWord("쉬다", "to rest", "swida", "Verb", true, "잠깐 쉬세요.", "Take a short rest."),
        LocalDictWord("자다", "to sleep", "jada", "Verb", true),
        LocalDictWord("일어나다", "to wake up / stand up", "ireonada", "Verb", true),
        LocalDictWord("앉다", "to sit", "anda", "Verb", true, "여기에 앉으세요.", "Please sit here."),
        LocalDictWord("서다", "to stand", "seoda", "Verb", true),
        LocalDictWord("기다리다", "to wait", "gidarida", "Verb", true, "잠깐 기다려 주세요.", "Please wait a moment."),
        LocalDictWord("멈추다", "to stop", "meomchuda", "Verb", true, "여기에서 멈춰 주세요.", "Please stop here."),
        LocalDictWord("내리다", "to get off / descend", "naerida", "Verb", true),
        LocalDictWord("타다", "to ride / get on", "tada", "Verb", true),
        LocalDictWord("열다", "to open", "yeolda", "Verb", true, "문을 열어 주세요.", "Please open the door."),
        LocalDictWord("닫다", "to close", "datda", "Verb", true, "창문을 닫아 주세요.", "Please close the window."),
        LocalDictWord("켜다", "to turn on", "kyeoda", "Verb", true, "불을 켜 주세요.", "Please turn on the light."),
        LocalDictWord("끄다", "to turn off", "kkeuda", "Verb", true, "휴대폰을 꺼 주세요.", "Please turn off your phone."),
        LocalDictWord("주다", "to give", "juda", "Verb", true, "물 좀 주세요.", "Please give me water."),
        LocalDictWord("받다", "to receive", "batda", "Verb", true),
        LocalDictWord("사다", "to buy", "sada", "Verb", true),
        LocalDictWord("팔다", "to sell", "palda", "Verb", true),
        LocalDictWord("만나다", "to meet", "mannada", "Verb", true),
        LocalDictWord("찾다", "to find / look for", "chatda", "Verb", true),
        LocalDictWord("돕다", "to help", "dopda", "Verb", true, "도와주세요.", "Please help me."),
        LocalDictWord("사용하다", "to use", "sayonghada", "Verb", true),
        LocalDictWord("만들다", "to make / create", "mandeulda", "Verb", true),
        LocalDictWord("보내다", "to send", "bonaeda", "Verb", true),
        LocalDictWord("전화하다", "to call (phone)", "jeonhwahada", "Verb", true),
        LocalDictWord("사진 찍다", "to take a photo", "sajin jjikda", "Verb", false),
        LocalDictWord("이해하다", "to understand", "ihaehada", "Verb", true),
        LocalDictWord("알다", "to know", "alda", "Verb", true),
        LocalDictWord("모르다", "to not know", "moreuda", "Verb", true),
        LocalDictWord("좋아하다", "to like", "joahada", "Verb", true),
        LocalDictWord("사랑하다", "to love", "saranghada", "Verb", true),
        LocalDictWord("생각하다", "to think", "saenggakhada", "Verb", true),
        LocalDictWord("살다", "to live", "salda", "Verb", true),
        LocalDictWord("걷다", "to walk", "geotda", "Verb", true),
        LocalDictWord("뛰다", "to run", "ttwida", "Verb", true),
        LocalDictWord("청소하다", "to clean", "cheongsohada", "Verb", true),
        LocalDictWord("요리하다", "to cook", "yorihada", "Verb", true),
        LocalDictWord("주문하다", "to order", "jumunhada", "Verb", true),
        LocalDictWord("계산하다", "to pay / calculate", "gyesanhada", "Verb", true),
        LocalDictWord("시작하다", "to start / begin", "sijakhada", "Verb", true),
        LocalDictWord("끝나다", "to finish / end", "kkeutnada", "Verb", true),

        // Adjectives
        LocalDictWord("좋다", "good / nice", "jota", "Adjective", true),
        LocalDictWord("나쁘다", "bad", "nappeuda", "Adjective", true),
        LocalDictWord("크다", "big", "keuda", "Adjective", true),
        LocalDictWord("작다", "small", "jakda", "Adjective", true),
        LocalDictWord("많다", "many / a lot", "manta", "Adjective", true),
        LocalDictWord("적다", "few / little", "jeokda", "Adjective", true),
        LocalDictWord("맛있다", "delicious", "masitda", "Adjective", true),
        LocalDictWord("맛없다", "not tasty", "maseopda", "Adjective", true),
        LocalDictWord("비싸다", "expensive", "bissada", "Adjective", true),
        LocalDictWord("싸다", "cheap", "ssada", "Adjective", true),
        LocalDictWord("빠르다", "fast", "ppareuda", "Adjective", true),
        LocalDictWord("느리다", "slow", "neurida", "Adjective", true),
        LocalDictWord("쉽다", "easy", "swipda", "Adjective", true),
        LocalDictWord("어렵다", "difficult", "eoryeopda", "Adjective", true),
        LocalDictWord("예쁘다", "pretty", "yeppeuda", "Adjective", true),
        LocalDictWord("깨끗하다", "clean", "kkaekkeutada", "Adjective", true),
        LocalDictWord("조용하다", "quiet", "joyonghada", "Adjective", true),
        LocalDictWord("바쁘다", "busy", "bappeuda", "Adjective", true),
        LocalDictWord("배고프다", "hungry", "baegopeuda", "Adjective", true),
        LocalDictWord("목마르다", "thirsty", "mongmareuda", "Adjective", true),
        LocalDictWord("피곤하다", "tired", "pigonhada", "Adjective", true),
        LocalDictWord("행복하다", "happy", "haengbokada", "Adjective", true),
        LocalDictWord("춥다", "cold (weather)", "chupda", "Adjective", true),
        LocalDictWord("덥다", "hot (weather)", "deopda", "Adjective", true),
        LocalDictWord("따뜻하다", "warm", "ttatteutada", "Adjective", true),
        LocalDictWord("시원하다", "cool / refreshing", "siwonhada", "Adjective", true),

        // Food & Drink
        LocalDictWord("물", "water", "mul", "Food"),
        LocalDictWord("커피", "coffee", "keopi", "Food"),
        LocalDictWord("아이스 아메리카노", "iced americano", "aiseu amerikano", "Food"),
        LocalDictWord("차", "tea", "cha", "Food"),
        LocalDictWord("우유", "milk", "uyu", "Food"),
        LocalDictWord("밥", "rice / meal", "bap", "Food"),
        LocalDictWord("김치", "kimchi", "gimchi", "Food"),
        LocalDictWord("비빔밥", "bibimbap (mixed rice)", "bibimbap", "Food"),
        LocalDictWord("라면", "ramen", "ramyeon", "Food"),
        LocalDictWord("떡볶이", "tteokbokki (spicy rice cakes)", "tteokbokki", "Food"),
        LocalDictWord("김밥", "kimbap (seaweed rice roll)", "gimbap", "Food"),
        LocalDictWord("삼각김밥", "triangle kimbap", "samgakgimbap", "Food"),
        LocalDictWord("불고기", "bulgogi (marinated beef)", "bulgogi", "Food"),
        LocalDictWord("빵", "bread", "ppang", "Food"),
        LocalDictWord("과일", "fruit", "gwail", "Food"),
        LocalDictWord("사과", "apple", "sagwa", "Food"),
        LocalDictWord("국", "soup", "guk", "Food"),
        LocalDictWord("반찬", "side dishes", "banchan", "Food"),
        LocalDictWord("소금", "salt", "sogeum", "Food"),
        LocalDictWord("설탕", "sugar", "seoltang", "Food"),
        LocalDictWord("메뉴", "menu", "menyu", "Food"),
        LocalDictWord("영수증", "receipt", "yeongsujeung", "Food"),

        // Places & Travel
        LocalDictWord("한국", "Korea", "hanguk", "Place"),
        LocalDictWord("서울", "Seoul", "seoul", "Place"),
        LocalDictWord("집", "home / house", "jip", "Place"),
        LocalDictWord("학교", "school", "hakgyo", "Place"),
        LocalDictWord("회사", "company / office", "hoesa", "Place"),
        LocalDictWord("카페", "café", "kape", "Place"),
        LocalDictWord("식당", "restaurant", "sikdang", "Place"),
        LocalDictWord("편의점", "convenience store", "pyeonuijeom", "Place"),
        LocalDictWord("시장", "market", "sijang", "Place"),
        LocalDictWord("병원", "hospital", "byeongwon", "Place"),
        LocalDictWord("약국", "pharmacy", "yakguk", "Place"),
        LocalDictWord("은행", "bank", "eunhaeng", "Place"),
        LocalDictWord("화장실", "restroom / bathroom", "hwajangsil", "Place"),
        LocalDictWord("지하철", "subway", "jihacheol", "Travel"),
        LocalDictWord("버스", "bus", "beoseu", "Travel"),
        LocalDictWord("택시", "taxi", "taeksi", "Travel"),
        LocalDictWord("역", "station", "yeok", "Travel"),
        LocalDictWord("공항", "airport", "gonghang", "Travel"),
        LocalDictWord("길", "road / street / way", "gil", "Travel"),
        LocalDictWord("오른쪽", "right side", "oreunjjok", "Travel"),
        LocalDictWord("왼쪽", "left side", "oenjjok", "Travel"),
        LocalDictWord("앞", "front / ahead", "ap", "Travel"),
        LocalDictWord("뒤", "back / behind", "dwi", "Travel"),
        LocalDictWord("직진", "go straight", "jikjin", "Travel"),

        // People
        LocalDictWord("사람", "person", "saram", "People"),
        LocalDictWord("친구", "friend", "chingu", "People"),
        LocalDictWord("가족", "family", "gajok", "People"),
        LocalDictWord("엄마", "mom", "eomma", "People"),
        LocalDictWord("아빠", "dad", "appa", "People"),
        LocalDictWord("형", "older brother (male speaker)", "hyeong", "People"),
        LocalDictWord("오빠", "older brother (female speaker)", "oppa", "People"),
        LocalDictWord("누나", "older sister (male speaker)", "nuna", "People"),
        LocalDictWord("언니", "older sister (female speaker)", "eonni", "People"),
        LocalDictWord("동생", "younger sibling", "dongsaeng", "People"),
        LocalDictWord("선생님", "teacher", "seonsaengnim", "People"),
        LocalDictWord("학생", "student", "haksaeng", "People"),
        LocalDictWord("의사", "doctor", "uisa", "People"),
        LocalDictWord("기사님", "driver (polite)", "gisanim", "People"),

        // Everyday Objects
        LocalDictWord("책", "book", "chaek", "Object"),
        LocalDictWord("공책", "notebook", "gongchaek", "Object"),
        LocalDictWord("펜", "pen", "pen", "Object"),
        LocalDictWord("휴대폰", "cell phone", "hyudaepon", "Object"),
        LocalDictWord("컴퓨터", "computer", "keompyuteo", "Object"),
        LocalDictWord("가방", "bag", "gabang", "Object"),
        LocalDictWord("우산", "umbrella", "usan", "Object"),
        LocalDictWord("옷", "clothes", "ot", "Object"),
        LocalDictWord("신발", "shoes", "sinbal", "Object"),
        LocalDictWord("문", "door", "mun", "Object"),
        LocalDictWord("창문", "window", "changmun", "Object"),
        LocalDictWord("의자", "chair", "uija", "Object"),
        LocalDictWord("책상", "desk", "chaeksang", "Object"),
        LocalDictWord("불", "light / fire", "bul", "Object"),
        LocalDictWord("카드", "card", "kadeu", "Object"),
        LocalDictWord("현금", "cash", "hyeongeum", "Object"),
        LocalDictWord("돈", "money", "don", "Object"),
        LocalDictWord("표", "ticket", "pyo", "Object"),
        LocalDictWord("열쇠", "key", "yeolsoe", "Object"),
        LocalDictWord("휴지", "tissue / toilet paper", "hyuji", "Object"),

        // Time & Counters
        LocalDictWord("오늘", "today", "oneul", "Time"),
        LocalDictWord("내일", "tomorrow", "naeil", "Time"),
        LocalDictWord("어제", "yesterday", "eoje", "Time"),
        LocalDictWord("아침", "morning / breakfast", "achim", "Time"),
        LocalDictWord("점심", "lunch / noon", "jeomsim", "Time"),
        LocalDictWord("저녁", "evening / dinner", "jeonyeok", "Time"),
        LocalDictWord("밤", "night", "bam", "Time"),
        LocalDictWord("주말", "weekend", "jumal", "Time"),
        LocalDictWord("시간", "time / hour (duration)", "sigan", "Time"),
        LocalDictWord("시", "o'clock (counter)", "si", "Time"),
        LocalDictWord("분", "minute (counter)", "bun", "Time"),
        LocalDictWord("원", "KRW won (currency)", "won", "Object"),
        LocalDictWord("개", "items counter", "gae", "Object"),
        LocalDictWord("잔", "cups/glasses counter", "jan", "Object"),
        LocalDictWord("명", "people counter", "myeong", "People"),
        LocalDictWord("병", "bottles counter", "byeong", "Food"),
        LocalDictWord("날씨", "weather", "nalssi", "Time"),
        LocalDictWord("비", "rain", "bi", "Time"),
        LocalDictWord("눈", "snow / eye", "nun", "Time"),
        LocalDictWord("노약자석", "priority seat", "noyakjaseok", "Travel"),
        LocalDictWord("한국어", "Korean language", "hangugeo", "Expression"),
        LocalDictWord("한글", "Hangul script", "hangeul", "Expression"),
        LocalDictWord("글자", "letter / character", "geulja", "Expression"),
        LocalDictWord("모음", "vowel", "moeum", "Expression"),
        LocalDictWord("자음", "consonant", "jaeum", "Expression"),
        LocalDictWord("하늘", "sky / heaven", "haneul", "Object"),
        LocalDictWord("땅", "earth / ground", "ttang", "Object")
    )

    val categories: List<String> by lazy {
        listOf("All") + entries.map { it.category }.distinct().sorted()
    }

    fun search(query: String, category: String = "All"): List<LocalDictWord> {
        val q = query.trim().lowercase()
        return entries.filter { w ->
            (category == "All" || w.category == category) && (
                q.isEmpty() ||
                    w.korean.contains(q) ||
                    w.english.lowercase().contains(q) ||
                    w.romanization.lowercase().contains(q)
                )
        }
    }

    fun lookupByKorean(word: String): LocalDictWord? {
        val candidates = KoreanGrammarEngine.guessStemCandidates(word)
        for (cand in candidates) {
            entries.firstOrNull { it.korean == cand }?.let { return it }
        }
        return entries.firstOrNull { word.contains(it.korean) && it.korean.length >= 2 }
    }
}
