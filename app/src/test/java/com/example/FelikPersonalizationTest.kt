package com.example

import com.example.felik.engine.CorrectionDecision
import com.example.felik.engine.CorrectionEngine
import com.example.felik.engine.FilePersonalizationStorage
import com.example.felik.engine.InMemoryPersonalizationStorage
import com.example.felik.engine.LocalPersonalizer
import com.example.felik.engine.TokenProtectionReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FelikPersonalizationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `custom word addition protects token from phonetic conversion`() {
        val personalizer = LocalPersonalizer(InMemoryPersonalizationStorage())
        val engine = CorrectionEngine(personalizer = personalizer)

        assertEquals("current", engine.convertWord("karunta").finalOutput)

        personalizer.addCustomWord("karunta")
        val res = engine.convertWord("karunta")
        assertEquals("karunta", res.finalOutput)
        assertEquals(TokenProtectionReason.USER_LEARNED_WORD, res.protectionReason)
        assertEquals(CorrectionDecision.KEEP_ORIGINAL, res.decision)
    }

    @Test
    fun `repeating auto-correction rejection twice suppresses auto-correct and protects spelling`() {
        val personalizer = LocalPersonalizer(InMemoryPersonalizationStorage())
        val engine = CorrectionEngine(personalizer = personalizer)

        // 1st rejection records count=1 (not yet suppressed)
        personalizer.recordCorrectionRejected("frend", "friend")
        assertFalse(personalizer.isCorrectionSuppressed("frend", "friend"))

        // 2nd rejection records count=2 and learns custom word
        personalizer.recordCorrectionRejected("frend", "friend")
        assertTrue(personalizer.isCorrectionSuppressed("frend", "friend"))

        val afterReject = engine.convertWord("frend")
        assertEquals("frend", afterReject.finalOutput)
        assertEquals(CorrectionDecision.KEEP_ORIGINAL, afterReject.decision)
    }

    @Test
    fun `accepted suggestion boosts preferred candidate and persists across file reload`() {
        val file = File(tempFolder.root, "felik_test_memory.json")
        val p1 = LocalPersonalizer(FilePersonalizationStorage(file))
        p1.addCustomWord("felikapp")
        p1.recordCorrectionAccepted("ruf", "rough", previousWord = "a")
        p1.recordCommittedWord("tomorrow", previousWord = "you")

        // Reload from disk in a fresh LocalPersonalizer instance
        val p2 = LocalPersonalizer(FilePersonalizationStorage(file))
        val snap = p2.snapshot()
        assertTrue("felikapp" in snap.customWords)
        assertEquals("rough", snap.preferredMappings["ruf"])
        assertEquals(2, snap.personalBigramsCount)
        assertEquals(1, snap.totalAcceptedCorrections)

        val boost = p2.candidatePersonalBoost("ruf", "rough", "a")
        assertTrue("Expected positive personal boost, got $boost", boost > 0.08)

        p2.clearAll()
        val cleared = p2.snapshot()
        assertTrue(cleared.customWords.isEmpty())
        assertTrue(cleared.preferredMappings.isEmpty())
        assertEquals(0, cleared.personalBigramsCount)
    }

    @Test
    fun `async file personalization storage persists off-thread cleanly`() {
        val file = File(tempFolder.root, "wordmind_async_test.json")
        val exec = Executors.newSingleThreadExecutor()
        try {
            val personalizer = LocalPersonalizer(FilePersonalizationStorage(file, exec))
            personalizer.addCustomWord("Zyntho")
            personalizer.recordCommittedWord("hello", null)

            exec.shutdown()
            assertTrue(exec.awaitTermination(5, TimeUnit.SECONDS))

            val reloaded = LocalPersonalizer(FilePersonalizationStorage(file))
            assertTrue(reloaded.isCustomProtectedWord("zyntho"))
        } finally {
            exec.shutdownNow()
        }
    }
}
