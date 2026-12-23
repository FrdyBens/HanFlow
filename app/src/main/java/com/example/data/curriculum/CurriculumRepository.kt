package com.example.data.curriculum

object CurriculumRepository {

    val sectors: List<Sector> = listOf(
        // ------------------------------------------------------------------
        // SECTOR 1: HANGUL FOUNDATIONS (Fully Populated)
        // ------------------------------------------------------------------
        Sector(
            id = 1,
            title = "Hangul Foundations",
            koreanTitle = "한글 기초",
            description = "Master vowels, consonants, double sounds, compound vowels, Batchim, syllable blocks, and natural liaison rules.",
            examPassPercent = 70,
            lessons = listOf(
                Lesson(
                    id = "s1_basic_vowels",
                    sectorId = 1,
                    order = 1,
                    title = "Basic Vowels",
                    subtitle = "Heaven, Earth, and Humanity strokes",
                    durationMin = 5,
                    introNote = "Hangul vowels are built from just three ideas: a vertical line (human), a horizontal line (earth), and a short tick (sun/heaven). Always write top-to-bottom, left-to-right.",
                    items = listOf(
                        StudyItem("v_a", "아", "a", "ah (as in father)", "Open mouth wide; ㅇ is silent at the start.", "ㅇ + ㅏ", "Vertical stroke down, short tick right"),
                        StudyItem("v_ya", "야", "ya", "yah (as in yard)", "Two ticks always add a 'y' glide.", "ㅇ + ㅑ", "Down, then two short ticks right"),
                        StudyItem("v_eo", "어", "eo", "uh (as in cup)", "Rounded-back open 'uh' — tick points left.", "ㅇ + ㅓ", "Short tick left, then vertical down"),
                        StudyItem("v_yeo", "여", "yeo", "yuh (as in young)", "Add a second tick pointing left for 'y'.", "ㅇ + ㅕ", "Two ticks left, vertical down"),
                        StudyItem("v_o", "오", "o", "oh (as in more)", "Tick points up above the horizon line.", "ㅇ + ㅗ", "Short tick down to horizon, line right"),
                        StudyItem("v_yo", "요", "yo", "yo (as in yoga)", "Two vertical ticks rising above the line.", "ㅇ + ㅛ", "Two ticks down, horizontal line right"),
                        StudyItem("v_u", "우", "u", "oo (as in moon)", "Tight rounded lips; tick points down.", "ㅇ + ㅜ", "Horizontal line right, tick down"),
                        StudyItem("v_yu", "유", "yu", "yoo (as in you)", "Two ticks below the horizon line.", "ㅇ + ㅠ", "Horizontal line, two ticks down"),
                        StudyItem("v_eu", "으", "eu", "eu (flat lips)", "Smile wide and push air from the center.", "ㅇ + ㅡ", "Single flat stroke left to right"),
                        StudyItem("v_i", "이", "i", "ee (as in see)", "Clean high front vowel.", "ㅇ + ㅣ", "Single vertical stroke top to bottom")
                    )
                ),
                Lesson(
                    id = "s1_basic_consonants",
                    sectorId = 1,
                    order = 2,
                    title = "Basic Consonants",
                    subtitle = "14 core shapes modeled on mouth geometry",
                    durationMin = 7,
                    introNote = "King Sejong shaped every consonant after the tongue, lips, teeth, and throat. Notice how ㄱ/ㄴ/ㅁ/ㅅ/ㅇ shift subtly softer between vowels.",
                    items = listOf(
                        StudyItem("c_g", "가", "ga", "g/k sound (ㄱ)", "Tongue back touches soft palate; softer 'g' inside words.", "ㄱ + ㅏ", "Right then down"),
                        StudyItem("c_n", "나", "na", "n sound (ㄴ)", "Tongue tip taps behind upper teeth.", "ㄴ + ㅏ", "Down then right"),
                        StudyItem("c_d", "다", "da", "d/t sound (ㄷ)", "Unaspirated stop — softer than English 'd/t'.", "ㄷ + ㅏ", "Left-to-right top, then ㄴ shape"),
                        StudyItem("c_r", "라", "ra/la", "r/l sound (ㄹ)", "Quick flap like Spanish 'r' between vowels.", "ㄹ + ㅏ", "ㄱ, middle line, ㄴ"),
                        StudyItem("c_m", "마", "ma", "m sound (ㅁ)", "Shaped like closed lips.", "ㅁ + ㅏ", "Down, ㄱ, close bottom"),
                        StudyItem("c_b", "바", "ba", "b/p sound (ㅂ)", "Like a cup of water; soft bilabial stop.", "ㅂ + ㅏ", "Left down, right down, mid, bottom"),
                        StudyItem("c_s", "사", "sa", "s sound (ㅅ)", "Becomes 'sh' before 이, 야, 여, 요, 유!", "ㅅ + ㅏ", "Sweep left-down, right-down"),
                        StudyItem("c_ng", "아", "silent / ng", "silent start / ng end (ㅇ)", "Silent as initial consonant, '-ng' as final Batchim.", "ㅇ + ㅏ", "Counter-clockwise circle"),
                        StudyItem("c_j", "자", "ja", "j/ch sound (ㅈ)", "Like soft 'j' between vowels.", "ㅈ + ㅏ", "Horizontal top, then ㅅ sweep"),
                        StudyItem("c_ch", "차", "cha", "ch (aspirated) (ㅊ)", "Extra puff of air! Top tick marks aspiration.", "ㅊ + ㅏ", "Short tick, then ㅈ"),
                        StudyItem("c_k", "카", "ka", "k (aspirated) (ㅋ)", "Strong puff of air from back of throat.", "ㅋ + ㅏ", "ㄱ with middle horizontal stroke"),
                        StudyItem("c_t", "타", "ta", "t (aspirated) (ㅌ)", "Crisp aspirated 't' like top.", "ㅌ + ㅏ", "Top, mid, bottom-L"),
                        StudyItem("c_p", "파", "pa", "p (aspirated) (ㅍ)", "Strong burst of air through lips.", "ㅍ + ㅏ", "Top, two verticals, bottom"),
                        StudyItem("c_h", "하", "ha", "h sound (ㅎ)", "Breath from throat, hat above a circle.", "ㅎ + ㅏ", "Short tick, bar, circle")
                    )
                ),
                Lesson(
                    id = "s1_double_consonants",
                    sectorId = 1,
                    order = 3,
                    title = "Double Consonants",
                    subtitle = "Tense (쌍자음) sounds without air puff",
                    durationMin = 5,
                    introNote = "Tense consonants (ㄲ, ㄸ, ㅃ, ㅆ, ㅉ) are NOT louder—they are tighter! Hold the vocal cords tense and release with zero extra puff of air.",
                    items = listOf(
                        StudyItem("dc_kk", "까", "kka", "tense 'k' (ㄲ)", "No puff of air, slightly higher pitch.", "ㄲ + ㅏ", "Draw two compact ㄱ side by side"),
                        StudyItem("dc_tt", "따", "tta", "tense 't' (ㄸ)", "Tight stop at tongue tip, zero aspiration.", "ㄸ + ㅏ", "Draw two compact ㄷ side by side"),
                        StudyItem("dc_pp", "빠", "ppa", "tense 'p' (ㅃ)", "Press lips firmly then snap open.", "ㅃ + ㅏ", "Draw two compact ㅂ side by side"),
                        StudyItem("dc_ss", "싸", "ssa", "tense 's' (ㅆ)", "Sharp crisp hissing 's' (싸다 = cheap).", "ㅆ + ㅏ", "Draw two compact ㅅ side by side"),
                        StudyItem("dc_jj", "짜", "jja", "tense 'j' (ㅉ)", "Sharp tight 'j' (짜다 = salty).", "ㅉ + ㅏ", "Draw two compact ㅈ side by side"),
                        StudyItem("dc_word1", "빵", "ppang", "bread", "Real word contrast: 빵 (bread) vs 방 (room).", "ㅃ + ㅏ + ㅇ", "Double ㅂ, vertical ㅏ, bottom ㅇ"),
                        StudyItem("dc_word2", "딸", "ttal", "daughter", "Contrast: 딸 (daughter) vs 달 (moon).", "ㄸ + ㅏ + ㄹ", "Double ㄷ, ㅏ, final ㄹ")
                    )
                ),
                Lesson(
                    id = "s1_compound_vowels",
                    sectorId = 1,
                    order = 4,
                    title = "Compound Vowels",
                    subtitle = "AE, E, and W-glide combinations",
                    durationMin = 6,
                    introNote = "Compound vowels combine two simple vowel shapes. In modern Seoul Korean, 애 (ae) and 에 (e) sound nearly identical—context and spelling distinguish them!",
                    items = listOf(
                        StudyItem("cv_ae", "애", "ae", "eh (as in bed)", "ㅏ + ㅣ combined.", "ㅇ + ㅐ", "Tick right, two vertical lines"),
                        StudyItem("cv_yae", "얘", "yae", "yeh", "ㅑ + ㅣ combined.", "ㅇ + ㅒ", "Two ticks between verticals"),
                        StudyItem("cv_e", "에", "e", "eh (as in bet)", "ㅓ + ㅣ combined.", "ㅇ + ㅔ", "Tick left, two verticals"),
                        StudyItem("cv_ye", "예", "ye", "yeh / yes", "ㅕ + ㅣ combined. 예 means 'yes' (polite).", "ㅇ + ㅖ", "Two ticks left of verticals"),
                        StudyItem("cv_wa", "와", "wa", "wah", "ㅗ + ㅏ. Also means 'Wow!'", "ㅇ + ㅘ", "오 on bottom-left, ㅏ right"),
                        StudyItem("cv_wae", "왜", "wae", "wae / why", "ㅗ + ㅐ. 왜 = 'Why?'", "ㅇ + ㅙ", "ㅗ below, ㅐ right"),
                        StudyItem("cv_oe", "외", "oe/we", "weh", "ㅗ + ㅣ (pronounced like 'we').", "ㅇ + ㅚ", "ㅗ below, ㅣ right"),
                        StudyItem("cv_wo", "워", "wo", "wuh", "ㅜ + ㅓ.", "ㅇ + ㅝ", "ㅜ left-top, ㅓ right"),
                        StudyItem("cv_we", "웨", "we", "weh", "ㅜ + ㅔ.", "ㅇ + ㅞ", "ㅜ below, ㅔ right"),
                        StudyItem("cv_wi", "위", "wi", "wee (as in we)", "ㅜ + ㅣ. 위 = 'top / up'.", "ㅇ + ㅟ", "ㅜ below, ㅣ right"),
                        StudyItem("cv_ui", "의", "ui", "eu-ee", "ㅡ + ㅣ. Often 'e' as possessive particle.", "ㅇ + ㅢ", "Horizontal ㅡ, vertical ㅣ")
                    )
                ),
                Lesson(
                    id = "s1_batchim",
                    sectorId = 1,
                    order = 5,
                    title = "Batchim (Final Consonants)",
                    subtitle = "The 7 representative closing sounds",
                    durationMin = 7,
                    introNote = "Every syllable can carry 1 or 2 consonants underneath—the Batchim (받침, 'support'). No matter which of the 16 consonants sits there, at the end of a syllable there are only 7 closing sounds!",
                    liaisonNote = "7 Closing Sounds: ㄱ/ㅋ/ㄲ -> [k] | ㄴ -> [n] | ㄷ/ㅌ/ㅅ/ㅆ/ㅈ/ㅊ/ㅎ -> [t] | ㄹ -> [l] | ㅁ -> [m] | ㅂ/ㅍ -> [p] | ㅇ -> [ng]. Stops are unreleased—hold the closure without popping!",
                    items = listOf(
                        StudyItem("b_k", "국", "guk", "soup", "Unreleased [k] closure (ㄱ).", "ㄱ + ㅜ + ㄱ", "Horizontal ㄱ, ㅜ, final ㄱ"),
                        StudyItem("b_n", "산", "san", "mountain", "Clean final [n] (ㄴ).", "ㅅ + ㅏ + ㄴ", "ㅅ, ㅏ, bottom ㄴ"),
                        StudyItem("b_t", "옷", "ot", "clothes", "ㅅ in Batchim closes as unreleased [t]!", "ㅇ + ㅗ + ㅅ", "ㅇ, ㅗ, bottom ㅅ"),
                        StudyItem("b_l", "물", "mul", "water", "Final ㄹ sounds like a light [l].", "ㅁ + ㅜ + ㄹ", "ㅁ, ㅜ, bottom ㄹ"),
                        StudyItem("b_m", "밤", "bam", "night / chestnut", "Lips stay closed on [m] (ㅁ).", "ㅂ + ㅏ + ㅁ", "ㅂ, ㅏ, bottom ㅁ"),
                        StudyItem("b_p", "밥", "bap", "cooked rice / meal", "Unreleased [p] closure (ㅂ).", "ㅂ + ㅏ + ㅂ", "ㅂ, ㅏ, bottom ㅂ"),
                        StudyItem("b_ng", "강", "gang", "river", "ㅇ at the bottom is ALWAYS '-ng'.", "ㄱ + ㅏ + ㅇ", "ㄱ, ㅏ, bottom ㅇ"),
                        StudyItem("b_dbl", "읽", "ik", "read (stem)", "Double Batchim ㄺ simplifies to [k] before consonants.", "ㅇ + ㅣ + ㄺ", "ㅇ, ㅣ, ㄹ+ㄱ underneath")
                    )
                ),
                Lesson(
                    id = "s1_syllable_blocks",
                    sectorId = 1,
                    order = 6,
                    title = "Syllable Block Assembly",
                    subtitle = "Horizontal, vertical & Batchim geometry",
                    durationMin = 6,
                    introNote = "Every Hangul syllable fits inside one invisible square! Vertical vowels (ㅏ, ㅓ, ㅣ, ㅐ, ㅔ) place the vowel to the RIGHT of the consonant. Horizontal vowels (ㅗ, ㅜ, ㅡ, ㅛ, ㅠ) place the vowel BELOW. Batchim always sits on the BOTTOM floor.",
                    items = listOf(
                        StudyItem("sb_han", "한", "han", "Korea / one", "Vertical vowel ㅏ + final ㄴ = left-right-bottom block.", "ㅎ + ㅏ + ㄴ", "ㅎ left, ㅏ right, ㄴ bottom"),
                        StudyItem("sb_geul", "글", "geul", "writing / script", "Horizontal vowel ㅡ + final ㄹ = top-mid-bottom stack.", "ㄱ + ㅡ + ㄹ", "ㄱ top, ㅡ mid, ㄹ bottom"),
                        StudyItem("sb_seoul", "서", "seo", "west / Seo-", "Simple C+V vertical block.", "ㅅ + ㅓ", "ㅅ left, ㅓ right"),
                        StudyItem("sb_ul", "울", "ul", "ul (in Seoul)", "Silent ㅇ + horizontal ㅜ + final ㄹ.", "ㅇ + ㅜ + ㄹ", "ㅇ top, ㅜ mid, ㄹ bottom"),
                        StudyItem("sb_kka", "꽃", "kkot", "flower", "Tense ㄲ + horizontal ㅗ + ㅊ Batchim ([t]).", "ㄲ + ㅗ + ㅊ", "ㄲ top, ㅗ mid, ㅊ bottom"),
                        StudyItem("sb_byul", "별", "byeol", "star", "ㅂ + vertical ㅕ + bottom ㄹ.", "ㅂ + ㅕ + ㄹ", "ㅂ left, ㅕ right, ㄹ bottom")
                    )
                ),
                Lesson(
                    id = "s1_liaison_rules",
                    sectorId = 1,
                    order = 7,
                    title = "Sound Changes & Liaison",
                    subtitle = "연음 (carrying over), nasalization & aspiration",
                    durationMin = 6,
                    introNote = "Spoken Korean flows like music! When a syllable ending in a Batchim is followed by a silent ㅇ vowel syllable, the Batchim jumps straight into the empty ㅇ slot.",
                    liaisonNote = "Key Rules:\n• Liaison (연음): 먹어 -> [머거] meog-eo, 한국어 -> [한구거] han-gu-geo\n• Double Batchim split: 읽어 -> [일거] il-geo\n• Nasalization (비음화): 감사합니다 -> [감사함니다] (ㅂ before ㄴ becomes ㅁ)\n• Aspiration (격음화): 좋다 -> [조타] (ㅎ + ㄷ merges into ㅌ)",
                    items = listOf(
                        StudyItem("lr_meogeo", "먹어", "meogeo", "eat (casual)", "Pronounced [머거] — ㄱ slides onto silent ㅇ!", "먹 + 어 -> 머거", "Liaison shift"),
                        StudyItem("lr_hangugo", "한국어", "hangugeo", "Korean language", "Pronounced [한구거] — never pause after 국.", "한 + 국 + 어 -> 한구거", "Smooth 3-beat flow"),
                        StudyItem("lr_gamsa", "감사합니다", "gamsahamnida", "Thank you (formal)", "Pronounced [감사함니다] — ㅂ softens to ㅁ before ㄴ.", "합 + 니 -> 함니", "Nasal assimilation"),
                        StudyItem("lr_jota", "좋다", "jota", "good / nice", "Pronounced [조타] — ㅎ + ㄷ fuses into aspirated ㅌ.", "좋 + 다 -> 조타", "Aspiration fusion"),
                        StudyItem("lr_ilgeo", "읽어", "ilgeo", "read (casual)", "Pronounced [일거] — ㄹ stays, ㄱ jumps over!", "읽 + 어 -> 일거", "Double Batchim split"),
                        StudyItem("lr_sinla", "신라", "silla", "Silla (kingdom)", "Pronounced [실라] — ㄴ + ㄹ becomes double ㄹㄹ.", "신 + 라 -> 실라", "Liquidization")
                    )
                )
            )
        ),

        // ------------------------------------------------------------------
        // SECTOR 2: EVERYDAY VOCABULARY & PHRASES
        // ------------------------------------------------------------------
        Sector(
            id = 2,
            title = "Everyday Vocabulary",
            koreanTitle = "생활 어휘와 표현",
            description = "Build daily fluency with greetings, Native vs. Sino-Korean numbers, food, time expressions, and core verbs.",
            examPassPercent = 70,
            lessons = listOf(
                Lesson(
                    id = "s2_greetings",
                    sectorId = 2,
                    order = 1,
                    title = "Greetings & Politeness",
                    subtitle = "First impressions in Seoul",
                    durationMin = 5,
                    introNote = "Politeness levels shape every Korean greeting. Master the polite (-요) and formal (-ㅂ니다) standards so you always sound warm and respectful.",
                    items = listOf(
                        StudyItem("g_hello", "안녕하세요", "annyeonghaseyo", "Hello (polite)", "Literally 'Are you in peace?'", "안녕 + 하세요"),
                        StudyItem("g_thanks", "감사합니다", "gamsahamnida", "Thank you (formal)", "Universal safe thank you [감사함니다].", "감사 + 합니다"),
                        StudyItem("g_sorry", "죄송합니다", "joesonghamnida", "I am sorry (formal)", "Polite apology [죄송함니다].", "죄송 + 합니다"),
                        StudyItem("g_excuse", "실례합니다", "sillyehamnida", "Excuse me", "When passing through a crowd or asking.", "실례 + 합니다"),
                        StudyItem("g_bye_stay", "안녕히 계세요", "annyeonghi gyeseyo", "Goodbye (to one staying)", "Say this when YOU are leaving.", "안녕히 + 계세요"),
                        StudyItem("g_bye_go", "안녕히 가세요", "annyeonghi gaseyo", "Goodbye (to one leaving)", "Say this when THEY are leaving.", "안녕히 + 가세요")
                    )
                ),
                Lesson(
                    id = "s2_numbers",
                    sectorId = 2,
                    order = 2,
                    title = "Native & Sino Numbers",
                    subtitle = "Two counting systems & when to use each",
                    durationMin = 7,
                    introNote = "Korean uses two number sets! Native Korean (하나, 둘, 셋...) counts hours, age, and objects with counters like 개 or 잔. Sino-Korean (일, 이, 삼...) counts minutes, dates, prices, and phone numbers.",
                    items = listOf(
                        StudyItem("n_1n", "하나", "hana", "1 (Native)", "Becomes 한 before counters (한 잔 = 1 cup).", "Native"),
                        StudyItem("n_2n", "둘", "dul", "2 (Native)", "Becomes 두 before counters (두 개 = 2 items).", "Native"),
                        StudyItem("n_3n", "셋", "set", "3 (Native)", "Becomes 세 before counters (세 명 = 3 people).", "Native"),
                        StudyItem("n_1s", "일", "il", "1 (Sino)", "Used for January (일월), 1 minute (일 분).", "Sino"),
                        StudyItem("n_2s", "이", "i", "2 (Sino)", "Used for floor 2, 200 won, etc.", "Sino"),
                        StudyItem("n_3s", "삼", "sam", "3 (Sino)", "Used in prices, minutes, dates.", "Sino"),
                        StudyItem("n_10s", "십", "sip", "10 (Sino)", "십 + 일 = 11 (십일); 이 + 십 = 20 (이십).", "Sino")
                    )
                ),
                Lesson(
                    id = "s2_food",
                    sectorId = 2,
                    order = 3,
                    title = "Food & Café",
                    subtitle = "Order confidently at restaurants & cafés",
                    durationMin = 6,
                    introNote = "Pair any menu item with 주세요 ('please give me'). Example: 아이스 아메리카노 한 잔 주세요!",
                    items = listOf(
                        StudyItem("f_coffee", "커피", "keopi", "Coffee", "Loanword using aspirated ㅋ and ㅍ.", "커 + 피"),
                        StudyItem("f_water", "물", "mul", "Water", "물 좀 주세요 = Water please.", "ㅁ + ㅜ + ㄹ"),
                        StudyItem("f_kimchi", "김치", "gimchi", "Kimchi", "Korea's iconic fermented cabbage dish.", "김 + 치"),
                        StudyItem("f_bibim", "비빔밥", "bibimbap", "Bibimbap (mixed rice)", "비빔 (mixed) + 밥 (rice).", "비 + 빔 + 밥"),
                        StudyItem("f_juseyo", "주세요", "juseyo", "Please give me", "Put right after the item you want!", "주 + 세 + 요"),
                        StudyItem("f_delicious", "맛있어요", "masisseoyo", "It's delicious", "Pronounced [마시써요] by liaison.", "맛 + 있어요")
                    )
                ),
                Lesson(
                    id = "s2_time",
                    sectorId = 2,
                    order = 4,
                    title = "Time & Everyday Words",
                    subtitle = "Hours, minutes, today & tomorrow",
                    durationMin = 5,
                    introNote = "Combine Native hours (시) with Sino minutes (분): 3:15 = 세 시 십오 분.",
                    items = listOf(
                        StudyItem("t_today", "오늘", "oneul", "Today", "오늘 날씨가 좋아요 = Today's weather is nice.", "오 + 늘"),
                        StudyItem("t_tomorrow", "내일", "naeil", "Tomorrow", "내일 봐요 = See you tomorrow!", "내 + 일"),
                        StudyItem("t_yesterday", "어제", "eoje", "Yesterday", "Past events anchor word.", "어 + 제"),
                        StudyItem("t_now", "지금", "jigeum", "Now", "지금 몇 시예요? = What time is it now?", "지 + 금"),
                        StudyItem("t_morning", "아침", "achim", "Morning / breakfast", "Used for both the time and meal.", "아 + 침")
                    )
                ),
                Lesson(
                    id = "s2_actions",
                    sectorId = 2,
                    order = 5,
                    title = "Daily Actions",
                    subtitle = "Core polite verbs you use every hour",
                    durationMin = 6,
                    introNote = "Verbs always sit at the very end of a Korean sentence. Notice how polite verbs end in -요.",
                    items = listOf(
                        StudyItem("a_go", "가요", "gayo", "Go / going", "Dictionary form: 가다.", "가 + 아요 -> 가요"),
                        StudyItem("a_come", "와요", "wayo", "Come / coming", "Dictionary form: 오다 (ㅗ+ㅏ->ㅘ).", "오 + 아요 -> 와요"),
                        StudyItem("a_eat", "먹어요", "meogeoyo", "Eat / eating", "Liaison [머거요]. Dict: 먹다.", "먹 + 어요"),
                        StudyItem("a_drink", "마셔요", "masyeoyo", "Drink / drinking", "Dict: 마시다 (ㅣ+ㅓ->ㅕ).", "마시 + 어요"),
                        StudyItem("a_study", "공부해요", "gongbuhaeyo", "Study", "하다 verbs always turn into 해요!", "공부 + 해요"),
                        StudyItem("a_sleep", "자요", "jayo", "Sleep", "Dict: 자다.", "자 + 아요 -> 자요")
                    )
                )
            )
        ),

        // ------------------------------------------------------------------
        // SECTOR 3: CORE GRAMMAR & SOV SENTENCES
        // ------------------------------------------------------------------
        Sector(
            id = 3,
            title = "Core Grammar & SOV",
            koreanTitle = "핵심 문법과 어순",
            description = "Think in Korean order (Subject–Object–Verb), master 은/는, 이/가, 을/를 particles, and conjugate polite -아요/어요 endings.",
            examPassPercent = 70,
            lessons = listOf(
                Lesson(
                    id = "s3_sov_order",
                    sectorId = 3,
                    order = 1,
                    title = "SOV Word Order",
                    subtitle = "Why the verb always lands last",
                    durationMin = 6,
                    introNote = "English says: 'I eat kimchi' (S–V–O). Korean says: 'I kimchi eat' (저는 김치를 먹어요, S–O–V). Keep the verb pinned to the end and particles free you to swap emphasis.",
                    items = listOf(
                        StudyItem("sov_1", "저는 물을 마셔요", "jeoneun mureul masyeoyo", "I drink water", "Subject (저는) + Object (물을) + Verb (마셔요).", "S + O + V", isHandwritingCandidate = false),
                        StudyItem("sov_2", "친구가 밥을 먹어요", "chinguga babeul meogeoyo", "My friend eats rice", "가 marks subject; 을 marks object.", "S + O + V", isHandwritingCandidate = false),
                        StudyItem("sov_3", "저는 서울에 가요", "jeoneun seoure gayo", "I go to Seoul", "에 marks destination ('to Seoul').", "S + Place + V", isHandwritingCandidate = false),
                        StudyItem("sov_4", "오늘 한국어를 공부해요", "oneul hangugeoreul gongbuhaeyo", "Today I study Korean", "Time words sit naturally near the start.", "Time + O + V", isHandwritingCandidate = false)
                    )
                ),
                Lesson(
                    id = "s3_particles",
                    sectorId = 3,
                    order = 2,
                    title = "Core Particles",
                    subtitle = "은/는 (topic), 이/가 (subject), 을/를 (object)",
                    durationMin = 7,
                    introNote = "Particles glue onto the END of nouns and choose their twin based on Batchim!\n• After a Batchim (consonant): 은, 이, 을\n• After a vowel (no Batchim): 는, 가, 를",
                    items = listOf(
                        StudyItem("p_topic_c", "책은", "chaegeun", "As for the book", "책 ends in ㄱ Batchim -> attach 은.", "책 + 은"),
                        StudyItem("p_topic_v", "저는", "jeoneun", "As for me (I)", "저 ends in vowel ㅓ -> attach 는.", "저 + 는"),
                        StudyItem("p_subj_c", "물이", "muri", "water (subject)", "물 ends in ㄹ Batchim -> attach 이 [무리].", "물 + 이"),
                        StudyItem("p_subj_v", "비가", "biga", "rain (subject)", "비 ends in vowel ㅣ -> attach 가.", "비 + 가"),
                        StudyItem("p_obj_c", "밥을", "babeul", "rice (object)", "밥 ends in ㅂ Batchim -> attach 을 [바블].", "밥 + 을"),
                        StudyItem("p_obj_v", "커피를", "keopireul", "coffee (object)", "커피 ends in vowel ㅣ -> attach 를.", "커피 + 를")
                    )
                ),
                Lesson(
                    id = "s3_polite_endings",
                    sectorId = 3,
                    order = 3,
                    title = "Polite -아요 / -어요",
                    subtitle = "Bright vs. dark vowel harmony",
                    durationMin = 7,
                    introNote = "Drop -다 from a dictionary verb and check the stem's last vowel:\n• Bright (ㅏ, ㅗ) -> add -아요 (가다 -> 가요, 보다 -> 봐요)\n• All other vowels -> add -어요 (먹다 -> 먹어요, 읽다 -> 읽어요)\n• 하다 verbs -> always become 해요 (공부하다 -> 공부해요)",
                    items = listOf(
                        StudyItem("pe_bright", "좋아요", "joayo", "It's good", "Stem 좋 has bright ㅗ -> +아요 [조아요].", "좋 + 아요"),
                        StudyItem("pe_dark", "읽어요", "ilgeoyo", "Read (polite)", "Stem 읽 has ㅣ -> +어요 [일거요].", "읽 + 어요"),
                        StudyItem("pe_hada", "일해요", "ilhaeyo", "Work (polite)", "일하다 -> 하다 always becomes 해요.", "일 + 해요"),
                        StudyItem("pe_want", "먹고 싶어요", "meokgo sipeoyo", "I want to eat", "Verb stem + -고 싶어요 = 'want to ~'.", "먹 + 고 싶어요", isHandwritingCandidate = false)
                    )
                ),
                Lesson(
                    id = "s3_past_negation",
                    sectorId = 3,
                    order = 4,
                    title = "Past Tense & Negation",
                    subtitle = "-았/었어요 and 안 / 못",
                    durationMin = 7,
                    introNote = "Past tense inserts -았/었- right before -어요! For negation, put 안 ('don't / won't') or 못 ('can't') straight before the verb.",
                    items = listOf(
                        StudyItem("pn_went", "갔어요", "gasseoyo", "I went", "가 + 았어요 -> 갔어요.", "가 + 았어요"),
                        StudyItem("pn_ate", "먹었어요", "meogeosseoyo", "I ate", "먹 + 었어요 [머거써요].", "먹 + 었어요"),
                        StudyItem("pn_did", "공부했어요", "gongbuhaesseoyo", "I studied", "하다 past always becomes 했어요.", "공부 + 했어요"),
                        StudyItem("pn_an", "안 먹어요", "an meogeoyo", "I don't eat (choice)", "안 = intentional 'not'.", "안 + 먹어요", isHandwritingCandidate = false),
                        StudyItem("pn_mot", "못 가요", "mot gayo", "I can't go (unable)", "못 = unable due to circumstance.", "못 + 가요", isHandwritingCandidate = false),
                        StudyItem("pn_can", "할 수 있어요", "hal su isseoyo", "I can do it", "Verb stem + -(으)ㄹ 수 있어요 = 'can'.", "하 + ㄹ 수 있어요", isHandwritingCandidate = false)
                    )
                )
            )
        ),

        // ------------------------------------------------------------------
        // SECTOR 4: REAL-WORLD CONVERSATIONS & IMPERATIVES
        // ------------------------------------------------------------------
        Sector(
            id = 4,
            title = "Real-World Actions",
            koreanTitle = "실전 대화와 부탁",
            description = "Order food, ask directions, make polite requests with -(으)세요 / -아/어 주세요, and sound natural with locals.",
            examPassPercent = 70,
            lessons = listOf(
                Lesson(
                    id = "s4_imperatives",
                    sectorId = 4,
                    order = 1,
                    title = "Telling & Asking Politely",
                    subtitle = "-(으)세요 and -아/어 주세요",
                    durationMin = 6,
                    introNote = "To ask someone to do something politely, use verb stem + -(으)세요 ('please do') or -아/어 주세요 ('please do for me'). With close friends, drop 요 for casual -아/어 줘.",
                    items = listOf(
                        StudyItem("imp_wait", "기다려 주세요", "gidaryeo juseyo", "Please wait for me", "Soft polite request.", "기다리 + 어 주세요", isHandwritingCandidate = false),
                        StudyItem("imp_close", "문을 닫아 주세요", "muneul dada juseyo", "Please close the door", "문 + 을 (Batchim!) + 닫아 주세요.", "문 + 을 + 닫아 주세요", isHandwritingCandidate = false),
                        StudyItem("imp_sit", "여기에 앉으세요", "yeogie anjeuseyo", "Please sit here", "앉다 (ㄵ Batchim) + -으세요 [안즈세요].", "앉 + 으세요", isHandwritingCandidate = false),
                        StudyItem("imp_slow", "천천히 말해 주세요", "cheoncheonhi malhae juseyo", "Please speak slowly", "Lifesaver phrase for listening breaks!", "천천히 + 말해 주세요", isHandwritingCandidate = false),
                        StudyItem("imp_stop", "여기서 세워 주세요", "yeogiseo sewo juseyo", "Please stop here (taxi)", "Natural phrase for drivers.", "여기서 + 세워 주세요", isHandwritingCandidate = false),
                        StudyItem("imp_casual", "창문 열어 줘", "changmun yeoreo jwo", "Open the window (casual)", "Close friends only: -아/어 줘.", "창문 + 열어 줘", isHandwritingCandidate = false)
                    )
                ),
                Lesson(
                    id = "s4_directions",
                    sectorId = 4,
                    order = 2,
                    title = "Locations & Directions",
                    subtitle = "Navigate Seoul streets & stations",
                    durationMin = 6,
                    introNote = "Use (으)로 to mark direction ('to the right / left'). Remember: ㄹ Batchim takes 로, not 으로!",
                    items = listOf(
                        StudyItem("dir_right", "오른쪽으로 가세요", "oreunjjogeuro gaseyo", "Go to the right", "오른쪽 ends in ㄱ -> 으로.", "오른쪽 + 으로 + 가세요", isHandwritingCandidate = false),
                        StudyItem("dir_left", "왼쪽으로 가세요", "oenjjogeuro gaseyo", "Go to the left", "왼쪽 + 으로 + 가세요.", "왼쪽 + 으로 + 가세요", isHandwritingCandidate = false),
                        StudyItem("dir_straight", "직진하세요", "jikjinhaseyo", "Go straight", "직진 (straight) + 하세요.", "직진 + 하세요", isHandwritingCandidate = false),
                        StudyItem("dir_where", "역이 어디에 있어요?", "yeogi eodie isseoyo?", "Where is the station?", "역 + 이 [여기] 어디에 있어요?", "역 + 이 + 어디에", isHandwritingCandidate = false),
                        StudyItem("dir_near", "여기서 가까워요", "yeogiseo gakkawoyo", "It's close from here", "ㅂ-irregular: 가깝다 -> 가까워요.", "여기 + 서 + 가까워요", isHandwritingCandidate = false)
                    )
                )
            )
        )
    )

    val readingPassages: List<ReadingPassage> = listOf(
        ReadingPassage(
            id = "read_cafe",
            title = "Seoul Café Culture",
            koreanTitle = "서울 카페 문화",
            levelTag = "Beginner A1",
            imageResName = "img_reading_cafe",
            sentences = listOf(
                "한국 사람들은 카페를 아주 좋아해요.",
                "서울에는 예쁜 카페가 정말 많아요.",
                "아침에 아이스 아메리카노 한 잔을 마셔요.",
                "친구와 이야기를 하거나 공부를 해요."
            ),
            glossWords = listOf(
                GlossWord("한국", "hanguk", "Korea"),
                GlossWord("사람들은", "saramdeureun", "people (topic)", "들 = plural, 은 = topic"),
                GlossWord("카페를", "kapereul", "café (object)", "를 = object particle"),
                GlossWord("아주", "aju", "very"),
                GlossWord("좋아해요", "joahaeyo", "like (polite)"),
                GlossWord("서울에는", "seoureneun", "in Seoul", "에 = in/at, 는 = topic"),
                GlossWord("예쁜", "yeppeun", "pretty"),
                GlossWord("정말", "jeongmal", "really"),
                GlossWord("많아요", "manayo", "are many"),
                GlossWord("아침에", "achime", "in the morning"),
                GlossWord("아이스 아메리카노", "aiseu amerikano", "iced americano"),
                GlossWord("한 잔을", "han janeul", "one cup (object)", "한 = 1 (native), 잔 = cup"),
                GlossWord("마셔요", "masyeoyo", "drink"),
                GlossWord("친구와", "chinguwa", "with friends", "와 = with/and"),
                GlossWord("이야기를", "iyagireul", "conversation / stories"),
                GlossWord("하거나", "hageona", "do or...", "거나 = or"),
                GlossWord("공부를 해요", "gongbureul haeyo", "study")
            ),
            modelTranslation = "Korean people really love cafés. There are truly many pretty cafés in Seoul. In the morning, they drink a cup of iced americano. They chat with friends or study there.",
            keyConcepts = listOf("people", "cafe", "love", "like", "seoul", "many", "pretty", "morning", "iced americano", "cup", "drink", "friends", "talk", "chat", "study"),
            quiz = listOf(
                StoryQuizQuestion("What drink do they have in the morning?", listOf("Green tea", "Iced americano", "Hot milk", "Orange juice"), 1, "아침에 아이스 아메리카노 한 잔을 마셔요."),
                StoryQuizQuestion("What do people do at cafés besides talking?", listOf("Sleep", "Study", "Cook", "Exercise"), 1, "친구와 이야기를 하거나 공부를 해요.")
            )
        ),
        ReadingPassage(
            id = "read_hangul",
            title = "Invention of Hangul",
            koreanTitle = "한글의 탄생",
            levelTag = "Beginner A2",
            imageResName = "img_reading_hangul",
            sentences = listOf(
                "한글은 세종대왕이 만들었어요.",
                "글자는 과학적이고 배우기 쉬워요.",
                "자음은 입 모양을 보고 만들었어요.",
                "모음은 하늘, 땅, 사람을 표현해요."
            ),
            glossWords = listOf(
                GlossWord("한글은", "hangeureun", "Hangul (topic)"),
                GlossWord("세종대왕이", "sejongdaewangi", "King Sejong (subject)"),
                GlossWord("만들었어요", "mandeureosseoyo", "created / made", "Past tense -었어요"),
                GlossWord("글자는", "geuljaneun", "the letters (topic)"),
                GlossWord("과학적이고", "gwahakjeogigo", "scientific and"),
                GlossWord("배우기 쉬워요", "baeugi swiwoyo", "easy to learn", "-기 쉬워요 = easy to"),
                GlossWord("자음은", "jaeumeun", "consonants (topic)"),
                GlossWord("입 모양을", "ip moyangeul", "mouth shapes (object)"),
                GlossWord("보고", "bogo", "looking at / modeling"),
                GlossWord("모음은", "moeumeun", "vowels (topic)"),
                GlossWord("하늘", "haneul", "heaven / sky"),
                GlossWord("땅", "ttang", "earth / ground"),
                GlossWord("사람을", "sarameul", "humanity / person"),
                GlossWord("표현해요", "pyohyeonhaeyo", "express / represent")
            ),
            modelTranslation = "King Sejong created Hangul. The letters are scientific and easy to learn. Consonants were modeled after the shape of the mouth. Vowels express heaven, earth, and humanity.",
            keyConcepts = listOf("king sejong", "sejong", "hangul", "created", "made", "scientific", "easy", "learn", "consonants", "mouth", "shape", "vowels", "heaven", "sky", "earth", "human", "person"),
            quiz = listOf(
                StoryQuizQuestion("What were Hangul consonants modeled after?", listOf("Animals", "Mouth shapes", "Mountains", "Stars"), 1, "자음은 입 모양을 보고 만들었어요."),
                StoryQuizQuestion("Which three things do vowels express?", listOf("Sun, moon, water", "Heaven, earth, humanity", "Spring, summer, fall", "Wind, rain, fire"), 1, "모음은 하늘, 땅, 사람을 표현해요.")
            )
        ),
        ReadingPassage(
            id = "read_subway",
            title = "Subway Etiquette",
            koreanTitle = "지하철 에티켓",
            levelTag = "Beginner A1",
            imageResName = "img_reading_subway",
            sentences = listOf(
                "서울 지하철은 빠르고 깨끗해요.",
                "노약자석은 항상 비워 두어요.",
                "전철 안에서는 조용히 이야기해요.",
                "내리기 전에 먼저 줄을 서요."
            ),
            glossWords = listOf(
                GlossWord("지하철은", "jihacheoreun", "subway (topic)"),
                GlossWord("빠르고", "ppareugo", "fast and"),
                GlossWord("깨끗해요", "kkaekkeuthaeyo", "clean"),
                GlossWord("노약자석은", "noyakjaseogeun", "priority seats (topic)"),
                GlossWord("항상", "hangsang", "always"),
                GlossWord("비워 두어요", "biwo dueoyo", "keep open / leave empty"),
                GlossWord("전철 안에서는", "jeoncheol aneseoneun", "inside the train"),
                GlossWord("조용히", "joyonghi", "quietly"),
                GlossWord("이야기해요", "iyagihaeyo", "speak / talk"),
                GlossWord("내리기 전에", "naerigi jeone", "before getting off"),
                GlossWord("먼저", "meonjeo", "first"),
                GlossWord("줄을 서요", "jureul seoyo", "line up / queue")
            ),
            modelTranslation = "The Seoul subway is fast and clean. Priority seats are always kept empty. Inside the train, people talk quietly. Before getting off, people line up first.",
            keyConcepts = listOf("seoul", "subway", "fast", "clean", "priority", "seat", "empty", "open", "always", "train", "quiet", "talk", "line", "before", "off"),
            quiz = listOf(
                StoryQuizQuestion("How should people talk inside the subway?", listOf("Loudly", "Quietly", "On speakerphone", "Singing"), 1, "전철 안에서는 조용히 이야기해요."),
                StoryQuizQuestion("What is always kept open for those who need it?", listOf("Doorway", "Priority seats", "Exit stairs", "Luggage rack"), 1, "노약자석은 항상 비워 두어요.")
            )
        ),
        ReadingPassage(
            id = "read_conv_store",
            title = "Convenience Store Meals",
            koreanTitle = "편의점 식사",
            levelTag = "Beginner A1",
            imageResName = "img_reading_cafe",
            sentences = listOf(
                "한국 편의점은 하루 종일 열려 있어요.",
                "삼각김밥과 라면은 인기가 많아요.",
                "바쁜 날에 빠르고 맛있게 먹을 수 있어요.",
                "계산할 때 카드를 자주 사용해요."
            ),
            glossWords = listOf(
                GlossWord("편의점은", "pyeonuijeomeun", "convenience store"),
                GlossWord("하루 종일", "haru jongil", "all day long"),
                GlossWord("열려 있어요", "yeollyeo isseoyo", "is open"),
                GlossWord("삼각김밥과", "samgakgimbapgwa", "triangle kimbap and"),
                GlossWord("라면은", "ramyeoneun", "ramen (topic)"),
                GlossWord("인기가 많아요", "ingiga manayo", "is very popular"),
                GlossWord("바쁜 날에", "bappeun nare", "on busy days"),
                GlossWord("맛있게", "masitge", "deliciously"),
                GlossWord("먹을 수 있어요", "meogeul su isseoyo", "can eat", "-(으)ㄹ 수 있어요 = can"),
                GlossWord("계산할 때", "gyesanhal ttae", "when paying"),
                GlossWord("카드를", "kadeureul", "card (object)"),
                GlossWord("자주", "jaju", "often"),
                GlossWord("사용해요", "sayonghaeyo", "use")
            ),
            modelTranslation = "Korean convenience stores are open all day long. Triangle kimbap and ramen are very popular. On busy days, you can eat quickly and deliciously. When paying, people often use cards.",
            keyConcepts = listOf("convenience store", "open", "day", "triangle", "kimbap", "ramen", "popular", "busy", "quick", "fast", "delicious", "eat", "pay", "card", "often"),
            quiz = listOf(
                StoryQuizQuestion("When are Korean convenience stores open?", listOf("Mornings only", "All day long", "Weekends only", "Until 6 PM"), 1, "하루 종일 열려 있어요."),
                StoryQuizQuestion("How do people often pay?", listOf("Coins only", "Card", "Check", "Bank wire"), 1, "계산할 때 카드를 자주 사용해요.")
            )
        ),
        ReadingPassage(
            id = "read_street_food",
            title = "Night Market Street Food",
            koreanTitle = "야시장 길거리 음식",
            levelTag = "Beginner A2",
            imageResName = "img_reading_cafe",
            sentences = listOf(
                "주말 저녁에 친구와 시장에 갔어요.",
                "따뜻한 떡볶이하고 김밥을 샀어요.",
                "조금 매웠지만 정말 맛있었어요.",
                "다음 주말에도 다시 가고 싶어요."
            ),
            glossWords = listOf(
                GlossWord("주말", "jumal", "weekend"),
                GlossWord("저녁에", "jeonyeoge", "in the evening"),
                GlossWord("시장에 갔어요", "sijange gasseoyo", "went to the market", "Past tense 갔어요"),
                GlossWord("따뜻한", "ttatteutan", "warm"),
                GlossWord("떡볶이하고", "tteokbokkihago", "tteokbokki and", "하고 = conversational 'and'"),
                GlossWord("샀어요", "sasseoyo", "bought"),
                GlossWord("조금 매웠지만", "jogeum maewotjiman", "was a little spicy but", "ㅂ-irregular 맵다"),
                GlossWord("맛있었어요", "masisseosseoyo", "was delicious"),
                GlossWord("다음", "daeum", "next"),
                GlossWord("다시 가고 싶어요", "dasi gago sipeoyo", "want to go again")
            ),
            modelTranslation = "On the weekend evening, I went to the market with a friend. I bought warm tteokbokki and kimbap. It was a little spicy, but really delicious. I want to go again next weekend too.",
            keyConcepts = listOf("weekend", "evening", "friend", "market", "went", "warm", "tteokbokki", "kimbap", "bought", "little", "spicy", "delicious", "next", "again", "want"),
            quiz = listOf(
                StoryQuizQuestion("How did the tteokbokki taste?", listOf("Sweet and cold", "A little spicy and delicious", "Too salty", "Not tasty"), 1, "조금 매웠지만 정말 맛있었어요."),
                StoryQuizQuestion("When do they want to go back?", listOf("Tomorrow morning", "Next weekend", "Next year", "Never"), 1, "다음 주말에도 다시 가고 싶어요.")
            )
        ),
        ReadingPassage(
            id = "read_rainy_day",
            title = "A Rainy Morning in Seoul",
            koreanTitle = "비 오는 서울 아침",
            levelTag = "Beginner A1",
            imageResName = "img_reading_subway",
            sentences = listOf(
                "오늘 아침에는 비가 많이 와요.",
                "우산을 쓰고 버스 정류장까지 걸었어요.",
                "날씨가 조금 춥지만 따뜻한 차를 마셔요.",
                "집에 돌아가서 책을 읽을 거예요."
            ),
            glossWords = listOf(
                GlossWord("비가 많이 와요", "biga mani wayo", "it rains a lot", "비가 오다 = to rain"),
                GlossWord("우산을 쓰고", "usaneul sseugo", "holding an umbrella", "쓰다 = use/wear/open umbrella"),
                GlossWord("걸었어요", "georeosseoyo", "walked", "ㄷ-irregular 걷다"),
                GlossWord("조금 춥지만", "jogeum chupjiman", "a little cold but"),
                GlossWord("따뜻한 차를", "ttatteutan chareul", "warm tea (object)"),
                GlossWord("돌아가서", "doragaseo", "go back home and"),
                GlossWord("읽을 거예요", "ilgeul geoyeyo", "will read", "Future -(으)ㄹ 거예요")
            ),
            modelTranslation = "It is raining a lot this morning. I walked to the bus stop using an umbrella. The weather is a little cold, so I drink warm tea. I will go back home and read a book.",
            keyConcepts = listOf("rain", "morning", "today", "lot", "umbrella", "walked", "bus stop", "cold", "warm", "tea", "drink", "home", "read", "book", "will"),
            quiz = listOf(
                StoryQuizQuestion("How did the speaker get to the bus stop?", listOf("By taxi", "Walked with an umbrella", "Ran", "Subway"), 1, "우산을 쓰고 버스 정류장까지 걸었어요."),
                StoryQuizQuestion("What will they do after getting home?", listOf("Watch TV", "Read a book", "Sleep early", "Cook ramen"), 1, "집에 돌아가서 책을 읽을 거예요.")
            )
        ),
        ReadingPassage(
            id = "read_library",
            title = "Quiet Library Break",
            koreanTitle = "조용한 도서관 휴식",
            levelTag = "Beginner A2",
            imageResName = "img_reading_hangul",
            sentences = listOf(
                "민수는 오후마다 도서관에서 공부해요.",
                "휴대폰은 무음으로 바꾸고 조용히 앉아요.",
                "어려운 단어는 공책에 천천히 써요.",
                "두 시간 공부한 뒤에 잠깐 쉬어요."
            ),
            glossWords = listOf(
                GlossWord("오후마다", "ohumada", "every afternoon", "마다 = every"),
                GlossWord("도서관에서", "doseogwaneseo", "at the library"),
                GlossWord("무음으로", "mueumeuro", "to silent mode"),
                GlossWord("바꾸고", "bakkugo", "switch/change and"),
                GlossWord("어려운 단어는", "eoryeoun daneoneun", "difficult words"),
                GlossWord("공책에", "gongchaege", "in a notebook"),
                GlossWord("두 시간", "du sigan", "two hours (Native number)"),
                GlossWord("공부한 뒤에", "gongbuhan dwie", "after studying"),
                GlossWord("잠깐 쉬어요", "jamkkan swieoyo", "rests briefly")
            ),
            modelTranslation = "Minsu studies at the library every afternoon. He switches his phone to silent and sits quietly. He slowly writes difficult words in his notebook. After studying for two hours, he takes a short break.",
            keyConcepts = listOf("minsu", "afternoon", "every", "library", "study", "phone", "silent", "quiet", "sit", "difficult", "words", "notebook", "write", "slowly", "two hours", "rest", "break"),
            quiz = listOf(
                StoryQuizQuestion("Where does Minsu write hard vocabulary?", listOf("On his phone", "In a notebook", "On his hand", "On a wall"), 1, "어려운 단어는 공책에 천천히 써요."),
                StoryQuizQuestion("How long does he study before taking a break?", listOf("30 minutes", "One hour", "Two hours", "Four hours"), 2, "두 시간 공부한 뒤에 잠깐 쉬어요.")
            )
        ),
        ReadingPassage(
            id = "read_first_hello",
            title = "Meeting a New Neighbor",
            koreanTitle = "새 이웃과의 만남",
            levelTag = "Beginner A1",
            imageResName = "img_reading_hangul",
            sentences = listOf(
                "안녕하세요, 저는 옆집에 사는 지수예요.",
                "오늘 아침에 이사를 왔어요.",
                "떡을 조금 만들었어요. 맛있게 드세요!",
                "감사합니다. 앞으로 잘 부탁드려요."
            ),
            glossWords = listOf(
                GlossWord("옆집에", "yeopjibe", "next door"),
                GlossWord("사는", "saneun", "living (modifying)"),
                GlossWord("이사를 왔어요", "isareul wasseoyo", "moved in"),
                GlossWord("떡을", "tteogeul", "rice cake (object)"),
                GlossWord("맛있게 드세요", "masitge deuseyo", "enjoy your meal (polite honorific)"),
                GlossWord("앞으로 잘 부탁드려요", "apeuro jal butakdeuryeoyo", "I look forward to getting along well!")
            ),
            modelTranslation = "Hello, I am Jisu, living next door. I moved in this morning. I made a little rice cake. Please enjoy it! Thank you. I look forward to getting along well.",
            keyConcepts = listOf("hello", "jisu", "next door", "neighbor", "moved", "morning", "made", "rice cake", "enjoy", "thank you", "forward", "well"),
            quiz = listOf(
                StoryQuizQuestion("What did Jisu bring to the neighbor?", listOf("Coffee", "Rice cake", "Apples", "Flowers"), 1, "떡을 조금 만들었어요."),
                StoryQuizQuestion("When did Jisu move in?", listOf("Last week", "This morning", "Yesterday night", "Tomorrow"), 1, "오늘 아침에 이사를 왔어요.")
            )
        )
    )

    val offlineDictionary: List<DictionaryEntry> = listOf(
        DictionaryEntry("안녕하세요", "안녕", "안녕하세요", "안녕하십니까", "Hello / Hi", "annyeonghaseyo", "안녕 (peace) + 하세요 (be/do polite)", listOf("hello", "hi", "hey", "greeting", "안녕", "안녕하세요")),
        DictionaryEntry("감사합니다", "고마워", "고마워요", "감사합니다", "Thank you", "gamsahamnida", "감사 (gratitude) + 합니다 (formal do)", listOf("thank", "thanks", "thank you", "grateful", "고마워", "감사합니다")),
        DictionaryEntry("죄송합니다", "미안해", "미안해요", "죄송합니다", "I'm sorry", "joesonghamnida", "죄송 (apology) + 합니다 (formal)", listOf("sorry", "apologize", "excuse me", "미안", "죄송")),
        DictionaryEntry("아이스 아메리카노 한 잔 주세요", "아아 한 잔 줘", "아이스 아메리카노 한 잔 주세요", "아이스 아메리카노 한 잔 주십시오", "One iced americano, please", "aiseu amerikano han jan juseyo", "한 (1 native) + 잔 (cup counter) + 주세요 (please give)", listOf("coffee", "americano", "iced", "order", "cafe", "cup", "커피", "아메리카노")),
        DictionaryEntry("물 좀 주세요", "물 줘", "물 좀 주세요", "물 좀 주십시오", "Water, please", "mul jom juseyo", "물 (water) + 좀 (softener 'a bit') + 주세요", listOf("water", "drink", "thirsty", "물")),
        DictionaryEntry("얼마예요?", "얼마야?", "얼마예요?", "얼마입니까?", "How much is it?", "eolmayeyo?", "얼마 (how much) + 예요 (is polite)", listOf("how much", "price", "cost", "pay", "얼마")),
        DictionaryEntry("화장실이 어디예요?", "화장실 어디야?", "화장실이 어디예요?", "화장실이 어디입니까?", "Where is the restroom?", "hwajangsiri eodiyeyo?", "화장실 (restroom) + 이 (subject) + 어디 (where)", listOf("restroom", "bathroom", "toilet", "where", "화장실", "어디")),
        DictionaryEntry("맛있어요", "맛있어", "맛있어요", "맛있습니다", "It's delicious", "masisseoyo", "맛 (taste) + 있어요 (exists/has)", listOf("delicious", "tasty", "yummy", "good food", "맛있", "밥")),
        DictionaryEntry("한국어 배우고 있어요", "한국어 배우고 있어", "한국어 배우고 있어요", "한국어를 배우고 있습니다", "I'm learning Korean", "hangugeo baeugo isseoyo", "한국어 (Korean) + 배우고 있어요 (am learning)", listOf("learning", "study", "korean", "hangul", "practice", "한국어", "공부")),
        DictionaryEntry("천천히 말해 주세요", "천천히 말해 줘", "천천히 말해 주세요", "천천히 말씀해 주십시오", "Please speak slowly", "cheoncheonhi malhae juseyo", "천천히 (slowly) + 말해 주세요 (please speak)", listOf("slowly", "repeat", "speak", "understand", "천천히")),
        DictionaryEntry("오늘 날씨가 정말 좋아요", "오늘 날씨 진짜 좋아", "오늘 날씨가 정말 좋아요", "오늘 날씨가 정말 좋습니다", "The weather is really nice today", "oneul nalssiga jeongmal joayo", "오늘 (today) + 날씨 (weather) + 가 + 정말 (really) + 좋아요", listOf("weather", "nice", "today", "sunny", "날씨", "오늘")),
        DictionaryEntry("잘 지냈어요?", "잘 지냈어?", "잘 지냈어요?", "잘 지내셨습니까?", "Have you been well? / How are you?", "jal jinaesseoyo?", "잘 (well) + 지냈어요 (spent time - past)", listOf("how are you", "been well", "what's up", "잘 지냈")),
        DictionaryEntry("저는 배고파요", "나 배고파", "저는 배고파요", "저는 배가 고픕니다", "I'm hungry", "jeoneun baegopayo", "저 (I humble) + 는 (topic) + 배 (stomach) + 고파요 (empty/hungry)", listOf("hungry", "starving", "food", "eat", "배고파", "밥")),
        DictionaryEntry("내일 만나요", "내일 보자", "내일 만나요", "내일 뵙겠습니다", "Let's meet tomorrow / See you tomorrow", "naeil mannayo", "내일 (tomorrow) + 만나요 (meet politely)", listOf("tomorrow", "meet", "see you", "later", "내일", "만나")),
        DictionaryEntry("도와주세요", "도와줘", "도와주세요", "도와주십시오", "Please help me", "dowajuseyo", "돕다 (help) + 아/어 주세요 (do for me)", listOf("help", "assist", "lost", "도와")),
        DictionaryEntry("이해하지 못했어요", "이해 못 했어", "이해하지 못했어요", "이해하지 못했습니다", "I didn't understand", "ihaehaji motaesseoyo", "이해하다 (understand) + 지 못했어요 (couldn't)", listOf("didn't understand", "don't understand", "confused", "이해"))
    )

    fun allLessons(): List<Lesson> = sectors.flatMap { it.lessons }

    fun findLesson(lessonId: String): Lesson? = allLessons().firstOrNull { it.id == lessonId }

    fun findSector(sectorId: Int): Sector? = sectors.firstOrNull { it.id == sectorId }
}
