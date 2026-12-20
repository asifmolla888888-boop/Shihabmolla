package com.example

import com.example.engine.AssistantEngine
import com.example.engine.WakeParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun parseWakePhrase_bengaliAndEnglishWakeOnly() {
        assertTrue(AssistantEngine.parseWakePhrase("হেলো মিম") is WakeParseResult.WakeOnly)
        assertTrue(AssistantEngine.parseWakePhrase("হ্যালো মিম!") is WakeParseResult.WakeOnly)
        assertTrue(AssistantEngine.parseWakePhrase("হাই মীম") is WakeParseResult.WakeOnly)
        assertTrue(AssistantEngine.parseWakePhrase("Hello Mim") is WakeParseResult.WakeOnly)
        assertTrue(AssistantEngine.parseWakePhrase("hey mim?") is WakeParseResult.WakeOnly)
        assertTrue(AssistantEngine.parseWakePhrase("মিম") is WakeParseResult.WakeOnly)
    }

    @Test
    fun parseWakePhrase_withTrailingCommand() {
        val bn = AssistantEngine.parseWakePhrase("হেলো মিম সময় কত")
        assertEquals(WakeParseResult.WakeWithCommand("সময় কত"), bn)

        val en = AssistantEngine.parseWakePhrase("Hello Mim, open youtube")
        assertEquals(WakeParseResult.WakeWithCommand("open youtube"), en)
    }

    @Test
    fun parseWakePhrase_regularQueryReturnsNone() {
        assertTrue(AssistantEngine.parseWakePhrase("আজকের আবহাওয়া কেমন") is WakeParseResult.None)
        assertTrue(AssistantEngine.parseWakePhrase("25 + 15") is WakeParseResult.None)
    }

    @Test
    fun normalizeBengaliDigits_convertsAllDigits() {
        assertEquals("7:30", AssistantEngine.normalizeBengaliDigits("৭:৩০"))
        assertEquals("01712345689", AssistantEngine.normalizeBengaliDigits("০১৭১২৩৪৫৬৮৯"))
        assertEquals("Alarm 6 AM", AssistantEngine.normalizeBengaliDigits("Alarm ৬ AM"))
    }

    @Test
    fun parseWakePhrase_withPhoneControlCommand() {
        assertEquals(
            WakeParseResult.WakeWithCommand("টর্চ জ্বালাও"),
            AssistantEngine.parseWakePhrase("হেলো মিম টর্চ জ্বালাও")
        )
        assertEquals(
            WakeParseResult.WakeWithCommand("সকাল ৭টায় অ্যালার্ম দাও"),
            AssistantEngine.parseWakePhrase("মীম সকাল ৭টায় অ্যালার্ম দাও")
        )
    }
}
