package com.example

import com.example.felik.engine.ConfidenceConfig
import com.example.felik.engine.CorrectionDecision
import com.example.felik.engine.CorrectionEngine
import com.example.felik.engine.EngineArchitectureInfo
import com.example.felik.engine.PhoneticNormalizer
import com.example.felik.engine.TokenProtectionReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Focused unit tests verifying Felik engine invariants:
 * - Confidence threshold gating
 * - Candidate ranking & margin separation
 * - Multi-word sentence context conversion
 * - Offline / non-ML transparency invariants
 */
class FelikEngineUnitTest {

    private val engine = CorrectionEngine()
    private val normalizer = PhoneticNormalizer()

    @Test
    fun `architecture metadata explicitly states offline rule-based non-ML engine`() {
        assertFalse(EngineArchitectureInfo.USES_CLOUD_APIS)
        assertFalse(EngineArchitectureInfo.USES_TRAINED_ML_MODEL)
        assertTrue(EngineArchitectureInfo.DISCLOSURE.contains("No neural network", ignoreCase = true))
    }

    @Test
    fun `phonetic normalizer collapses silent clusters and double letters`() {
        val tomoroSig = normalizer.normalize("tomoro")
        val tomorrowSig = normalizer.normalize("tomorrow")
        assertEquals(tomorrowSig.phoneticStream, tomoroSig.phoneticStream)
        assertEquals(tomorrowSig.consonantSkeleton, tomoroSig.consonantSkeleton)

        val frendSig = normalizer.normalize("frend")
        val friendSig = normalizer.normalize("friend")
        assertEquals(friendSig.consonantSkeleton, frendSig.consonantSkeleton)
    }

    @Test
    fun `high confidence threshold prevents automatic replacement while preserving suggestions`() {
        val strictConfig = ConfidenceConfig(autoCorrectThreshold = 0.99)
        val result = engine.convertWord("eone", configOverride = strictConfig)

        assertEquals("eone", result.finalOutput)
        assertNotEquals(CorrectionDecision.AUTO_CORRECT, result.decision)
        assertEquals("even", result.rankedCandidates.first().word)
    }

    @Test
    fun `nonsense gibberish stays unchanged below confidence threshold`() {
        val result = engine.convertWord("zxqplk")
        assertEquals("zxqplk", result.finalOutput)
        assertEquals(CorrectionDecision.KEEP_ORIGINAL, result.decision)
    }

    @Test
    fun `sentence conversion handles all five prompt examples together with slang and names`() {
        val input = "Hey Rohit, my frend will lafai at karunta news eone tomoro tbh!"
        val result = engine.convertSentence(input)
        assertEquals(
            "Hey Rohit, my friend will laugh at current news even tomorrow tbh!",
            result.convertedText
        )
    }

    @Test
    fun `sentence conversion preserves spacing newlines and punctuation`() {
        val input = "See you tomoro, my frend!\nDon't lafai pls."
        val result = engine.convertSentence(input)
        assertEquals(
            "See you tomorrow, my friend!\nDon't laugh pls.",
            result.convertedText
        )
    }

    @Test
    fun `slang and abbreviations report explicit protection reasons`() {
        val slang = engine.convertWord("bruh")
        assertEquals(TokenProtectionReason.SLANG_OR_INFORMAL, slang.protectionReason)

        val abbrev = engine.convertWord("asap")
        assertEquals(TokenProtectionReason.ABBREVIATION_OR_ACRONYM, abbrev.protectionReason)

        val expr = engine.convertWord("sooooo")
        assertEquals(TokenProtectionReason.INTENTIONAL_EXPRESSION, expr.protectionReason)
    }

    @Test
    fun `candidate ranking orders best phonetic match first`() {
        val result = engine.convertWord("karunta")
        assertTrue(result.rankedCandidates.isNotEmpty())
        assertEquals("current", result.rankedCandidates.first().word)
        assertTrue(result.confidence >= 0.72)
    }
}
