package com.nova.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gate in front of the memory, on the JVM: what is a fact, what is a question, what is a secret,
 * and what a correction replaces. Every case here is a message a person could actually send.
 */
class MemoryRulesTest {

    @Test
    fun aQuestionIsNotAFact() {
        assertFalse(MemoryRules.worthKeeping("إيه الفرق بين الذاكرة والبرومبت؟"))
        assertFalse(MemoryRules.worthKeeping("فين الملف اللي بيتحفظ فيه؟"))
        assertFalse(MemoryRules.worthKeeping("هل ده شغال على أندرويد ١٢"))
        /* A question that carries a preference word is still a question. */
        assertFalse(MemoryRules.worthKeeping("بحب القهوة؟"))
    }

    @Test
    fun aStatedPreferenceIsAFact() {
        assertTrue(MemoryRules.worthKeeping("بحب القهوة السادة"))
        assertTrue(MemoryRules.worthKeeping("مش بحب الأصوات العالية"))
        assertTrue(MemoryRules.worthKeeping("دائماً بكتب بالعربي"))
    }

    @Test
    fun aDecisionAndAConstraintAreFacts() {
        assertTrue(MemoryRules.worthKeeping("القرار إن الموديل يشتغل جوه التطبيق"))
        assertTrue(MemoryRules.worthKeeping("اللاب ٨ جيجا والذاكرة ضعيفة"))
        assertTrue(MemoryRules.worthKeeping("مش معايا فلوس لموديل أكبر"))
    }

    @Test
    fun aPassingRemarkAndAPastedBlockAreNotFacts() {
        assertFalse(MemoryRules.worthKeeping("تمام"))
        assertFalse(MemoryRules.worthKeeping("شكراً"))
        val pasted = (1..40).joinToString("\n") { "سطر من نص منسوخ رقم $it" }
        assertFalse(MemoryRules.worthKeeping(pasted))
    }

    @Test
    fun aSecretNeverEnters() {
        assertFalse(MemoryRules.worthKeeping("باسورد الإيميل بتاعي 1234"))
        assertFalse(MemoryRules.worthKeeping("رقم الكارت 4111 1111 1111 1111"))
        assertFalse(MemoryRules.worthKeeping("الـ api key بتاعي sk-abc123"))
        assertTrue(MemoryRules.hasSecret("4111111111111111"))
        assertFalse(MemoryRules.hasSecret("بحب القهوة السادة"))
    }

    @Test
    fun aCorrectionIsMarkedAsOne() {
        assertTrue(MemoryRules.isCorrection("لأ، مش بحب القهوة السادة، بحبها باللبن"))
        assertFalse(MemoryRules.isCorrection("بحب القهوة السادة"))
    }

    @Test
    fun aCorrectionReplacesTheFactItCorrects() {
        assertTrue(MemoryRules.replaces("بحب القهوة السادة", "لأ، القهوة السادة مش بحبها، بحبها باللبن"))
        assertFalse(MemoryRules.replaces("بحب القهوة السادة", "اللاب بتاعي ٨ جيجا"))
    }
}
