package com.example

import com.example.engine.HangulComposer
import org.junit.Assert.assertEquals
import org.junit.Test

class HangulComposerTest {

    @Test
    fun composesSimpleSyllableWithBatchim() {
        assertEquals("한", HangulComposer.composeAll("ㅎㅏㄴ"))
        assertEquals("글", HangulComposer.composeAll("ㄱㅡㄹ"))
        assertEquals("한글", HangulComposer.composeAll("ㅎㅏㄴㄱㅡㄹ"))
    }

    @Test
    fun splitsFinalConsonantWhenVowelFollows() {
        // 한 + ㅏ -> 하나
        assertEquals("하나", HangulComposer.composeAll("ㅎㅏㄴㅏ"))
        // 먹 + 어 -> 머거 (visual syllable composition rule)
        assertEquals("머거", HangulComposer.composeAll("ㅁㅓㄱㅓ"))
    }

    @Test
    fun composesCompoundVowelsAndDoubleBatchim() {
        assertEquals("와", HangulComposer.composeAll("ㅇㅗㅏ"))
        assertEquals("의", HangulComposer.composeAll("ㅇㅡㅣ"))
        assertEquals("읽", HangulComposer.composeAll("ㅇㅣㄹㄱ"))
        // Splitting double Batchim when vowel follows: 읽 + 어 -> 일거
        assertEquals("일거", HangulComposer.composeAll("ㅇㅣㄹㄱㅓ"))
    }

    @Test
    fun backspacePeelsOneJamoAtATime() {
        var text = HangulComposer.composeAll("ㅎㅏㄴ")
        assertEquals("한", text)
        text = HangulComposer.backspace(text)
        assertEquals("하", text)
        text = HangulComposer.backspace(text)
        assertEquals("ㅎ", text)
        text = HangulComposer.backspace(text)
        assertEquals("", text)
    }

    @Test
    fun backspaceSplitsCompoundVowelAndDoubleBatchim() {
        var word = HangulComposer.composeAll("ㅇㅣㄹㄱ")
        assertEquals("읽", word)
        word = HangulComposer.backspace(word)
        assertEquals("일", word)

        var vowel = HangulComposer.composeAll("ㅇㅗㅏ")
        assertEquals("와", vowel)
        vowel = HangulComposer.backspace(vowel)
        assertEquals("오", vowel)
    }

    @Test
    fun decomposesSyllablesBackToJamo() {
        assertEquals(listOf('ㅎ', 'ㅏ', 'ㄴ'), HangulComposer.decomposeToJamo("한"))
        assertEquals(listOf('ㅇ', 'ㅗ', 'ㅏ'), HangulComposer.decomposeToJamo("와"))
    }
}
