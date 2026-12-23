package com.example.data.core

import com.example.data.db.CoreWordEntity

/**
 * Curated 150-word Korean grounding core:
 * - 90 everyday concrete objects / nouns (9 categories × 10)
 * - 60 high-frequency action verbs (6 categories × 10)
 *
 * Every word defaults to `syntheticNeeded = true` until linked to at least one local DramaClip
 * (Phase B). Zero copyrighted media is bundled.
 */
object CoreWordSeed {

    const val TYPE_OBJECT = "object"
    const val TYPE_ACTION = "action"

    const val STATE_NEW = "new"
    const val STATE_LEARNING = "learning"
    const val STATE_MASTERED = "mastered"

    val words: List<CoreWordEntity> by lazy { objects + actions }

    private fun obj(id: String, lemmaKo: String, glossEn: String, category: String): CoreWordEntity =
        CoreWordEntity(
            id = id,
            lemmaKo = lemmaKo,
            glossEn = glossEn,
            wordType = TYPE_OBJECT,
            category = category,
            masteryState = STATE_NEW,
            syntheticNeeded = true
        )

    private fun verb(id: String, lemmaKo: String, glossEn: String, category: String): CoreWordEntity =
        CoreWordEntity(
            id = id,
            lemmaKo = lemmaKo,
            glossEn = glossEn,
            wordType = TYPE_ACTION,
            category = category,
            masteryState = STATE_NEW,
            syntheticNeeded = true
        )

    // 90 everyday objects (9 × 10)
    private val objects: List<CoreWordEntity> = listOf(
        // desk & study (10)
        obj("obj_book", "책", "book", "desk"),
        obj("obj_table", "책상", "desk / table", "desk"),
        obj("obj_chair", "의자", "chair", "desk"),
        obj("obj_notebook", "공책", "notebook", "desk"),
        obj("obj_pen", "펜", "pen", "desk"),
        obj("obj_pencil", "연필", "pencil", "desk"),
        obj("obj_paper", "종이", "paper", "desk"),
        obj("obj_eraser", "지우개", "eraser", "desk"),
        obj("obj_scissors", "가위", "scissors", "desk"),
        obj("obj_folder", "서류", "document", "desk"),

        // kitchen & dining (10)
        obj("obj_cup", "컵", "cup", "kitchen"),
        obj("obj_plate", "접시", "plate", "kitchen"),
        obj("obj_bowl", "그릇", "bowl", "kitchen"),
        obj("obj_spoon", "숟가락", "spoon", "kitchen"),
        obj("obj_chopsticks", "젓가락", "chopsticks", "kitchen"),
        obj("obj_fork", "포크", "fork", "kitchen"),
        obj("obj_knife", "칼", "knife", "kitchen"),
        obj("obj_pot", "냄비", "pot", "kitchen"),
        obj("obj_bottle", "병", "bottle", "kitchen"),
        obj("obj_napkin", "휴지", "tissue / napkin", "kitchen"),

        // food & drink (10)
        obj("obj_water", "물", "water", "food"),
        obj("obj_coffee", "커피", "coffee", "food"),
        obj("obj_tea", "차", "tea", "food"),
        obj("obj_milk", "우유", "milk", "food"),
        obj("obj_rice", "밥", "cooked rice / meal", "food"),
        obj("obj_bread", "빵", "bread", "food"),
        obj("obj_apple", "사과", "apple", "food"),
        obj("obj_egg", "계란", "egg", "food"),
        obj("obj_noodles", "라면", "ramen / noodles", "food"),
        obj("obj_fruit", "과일", "fruit", "food"),

        // room & furniture (10)
        obj("obj_door", "문", "door", "room"),
        obj("obj_window", "창문", "window", "room"),
        obj("obj_bed", "침대", "bed", "room"),
        obj("obj_pillow", "베개", "pillow", "room"),
        obj("obj_blanket", "이불", "blanket", "room"),
        obj("obj_sofa", "소파", "sofa", "room"),
        obj("obj_lamp", "스탠드", "lamp", "room"),
        obj("obj_mirror", "거울", "mirror", "room"),
        obj("obj_clock", "시계", "clock / watch", "room"),
        obj("obj_trash_can", "쓰레기통", "trash can", "room"),

        // tech & media (10)
        obj("obj_phone", "핸드폰", "phone", "tech"),
        obj("obj_laptop", "노트북", "laptop", "tech"),
        obj("obj_computer", "컴퓨터", "computer", "tech"),
        obj("obj_charger", "충전기", "charger", "tech"),
        obj("obj_earphones", "이어폰", "earphones", "tech"),
        obj("obj_tv", "텔레비전", "television", "tech"),
        obj("obj_remote", "리모컨", "remote control", "tech"),
        obj("obj_camera", "카메라", "camera", "tech"),
        obj("obj_battery", "배터리", "battery", "tech"),
        obj("obj_light_switch", "불", "light", "tech"),

        // personal items & bag (10)
        obj("obj_bag", "가방", "bag", "personal"),
        obj("obj_wallet", "지갑", "wallet", "personal"),
        obj("obj_key", "열쇠", "key", "personal"),
        obj("obj_card", "카드", "card", "personal"),
        obj("obj_money", "돈", "money", "personal"),
        obj("obj_glasses", "안경", "glasses", "personal"),
        obj("obj_umbrella", "우산", "umbrella", "personal"),
        obj("obj_towel", "수건", "towel", "personal"),
        obj("obj_passport", "여권", "passport", "personal"),
        obj("obj_letter", "편지", "letter", "personal"),

        // clothing (10)
        obj("obj_clothes", "옷", "clothes", "clothing"),
        obj("obj_shirt", "셔츠", "shirt", "clothing"),
        obj("obj_pants", "바지", "pants", "clothing"),
        obj("obj_jacket", "재킷", "jacket", "clothing"),
        obj("obj_coat", "코트", "coat", "clothing"),
        obj("obj_shoes", "신발", "shoes", "clothing"),
        obj("obj_socks", "양말", "socks", "clothing"),
        obj("obj_hat", "모자", "hat", "clothing"),
        obj("obj_scarf", "목도리", "scarf", "clothing"),
        obj("obj_mask", "마스크", "mask", "clothing"),

        // body & home spaces (10)
        obj("obj_hand", "손", "hand", "body_space"),
        obj("obj_face", "얼굴", "face", "body_space"),
        obj("obj_head", "머리", "head / hair", "body_space"),
        obj("obj_room", "방", "room", "body_space"),
        obj("obj_house", "집", "house / home", "body_space"),
        obj("obj_kitchen", "부엌", "kitchen", "body_space"),
        obj("obj_bathroom", "화장실", "bathroom", "body_space"),
        obj("obj_floor", "바닥", "floor", "body_space"),
        obj("obj_shelf", "선반", "shelf", "body_space"),
        obj("obj_box", "상자", "box", "body_space"),

        // places & transport (10)
        obj("obj_school", "학교", "school", "places"),
        obj("obj_office", "회사", "office / company", "places"),
        obj("obj_cafe", "카페", "cafe", "places"),
        obj("obj_store", "가게", "store / shop", "places"),
        obj("obj_hospital", "병원", "hospital", "places"),
        obj("obj_station", "역", "station", "places"),
        obj("obj_bus", "버스", "bus", "places"),
        obj("obj_subway", "지하철", "subway", "places"),
        obj("obj_car", "차", "car", "places"),
        obj("obj_street", "길", "street / road", "places")
    )

    // 60 high-frequency action verbs (6 × 10)
    private val actions: List<CoreWordEntity> = listOf(
        // manipulation (10)
        verb("verb_put", "놓다", "put / place down", "manipulation"),
        verb("verb_take_out", "꺼내다", "take out", "manipulation"),
        verb("verb_put_in", "넣다", "put in", "manipulation"),
        verb("verb_hold", "들다", "hold / carry", "manipulation"),
        verb("verb_pick_up", "집다", "pick up", "manipulation"),
        verb("verb_bring", "가져오다", "bring", "manipulation"),
        verb("verb_give", "주다", "give", "manipulation"),
        verb("verb_receive", "받다", "receive", "manipulation"),
        verb("verb_open", "열다", "open", "manipulation"),
        verb("verb_close", "닫다", "close", "manipulation"),

        // movement & posture (10)
        verb("verb_go", "가다", "go", "movement"),
        verb("verb_come", "오다", "come", "movement"),
        verb("verb_sit", "앉다", "sit", "movement"),
        verb("verb_stand", "서다", "stand", "movement"),
        verb("verb_walk", "걷다", "walk", "movement"),
        verb("verb_run", "뛰다", "run", "movement"),
        verb("verb_enter", "들어가다", "enter", "movement"),
        verb("verb_exit", "나가다", "go out", "movement"),
        verb("verb_stop", "멈추다", "stop", "movement"),
        verb("verb_wait", "기다리다", "wait", "movement"),

        // daily routines (10)
        verb("verb_eat", "먹다", "eat", "daily"),
        verb("verb_drink", "마시다", "drink", "daily"),
        verb("verb_cook", "만들다", "make / cook", "daily"),
        verb("verb_wash", "씻다", "wash", "daily"),
        verb("verb_clean", "청소하다", "clean", "daily"),
        verb("verb_sleep", "자다", "sleep", "daily"),
        verb("verb_wake_up", "일어나다", "wake up / get up", "daily"),
        verb("verb_wear", "입다", "wear (clothes)", "daily"),
        verb("verb_take_off", "벗다", "take off", "daily"),
        verb("verb_buy", "사다", "buy", "daily"),

        // study & media (10)
        verb("verb_read", "읽다", "read", "study"),
        verb("verb_write", "쓰다", "write / use", "study"),
        verb("verb_listen", "듣다", "listen", "study"),
        verb("verb_watch", "보다", "see / watch", "study"),
        verb("verb_learn", "배우다", "learn", "study"),
        verb("verb_teach", "가르치다", "teach", "study"),
        verb("verb_study", "공부하다", "study", "study"),
        verb("verb_practice", "연습하다", "practice", "study"),
        verb("verb_check", "확인하다", "check", "study"),
        verb("verb_find", "찾다", "find / look for", "study"),

        // communication (10)
        verb("verb_speak", "말하다", "speak / say", "communication"),
        verb("verb_ask", "묻다", "ask", "communication"),
        verb("verb_answer", "대답하다", "answer", "communication"),
        verb("verb_call", "전화하다", "call (phone)", "communication"),
        verb("verb_send", "보내다", "send", "communication"),
        verb("verb_meet", "만나다", "meet", "communication"),
        verb("verb_help", "돕다", "help", "communication"),
        verb("verb_show", "보여주다", "show", "communication"),
        verb("verb_borrow", "빌리다", "borrow", "communication"),
        verb("verb_return", "돌려주다", "return / give back", "communication"),

        // control & cognition (10)
        verb("verb_turn_on", "켜다", "turn on", "control"),
        verb("verb_turn_off", "끄다", "turn off", "control"),
        verb("verb_use", "사용하다", "use", "control"),
        verb("verb_start", "시작하다", "start", "control"),
        verb("verb_finish", "끝내다", "finish", "control"),
        verb("verb_choose", "고르다", "choose", "control"),
        verb("verb_know", "알다", "know", "control"),
        verb("verb_think", "생각하다", "think", "control"),
        verb("verb_remember", "기억하다", "remember", "control"),
        verb("verb_forget", "잊다", "forget", "control")
    )
}
