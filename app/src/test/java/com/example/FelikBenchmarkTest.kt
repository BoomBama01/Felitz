package com.example

import com.example.felik.engine.CorrectionEngine
import com.example.felik.engine.InMemoryPersonalizationStorage
import com.example.felik.engine.LocalPersonalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FelikBenchmarkTest {

    private val engine = CorrectionEngine(
        personalizer = LocalPersonalizer(InMemoryPersonalizationStorage())
    )

    @Test
    fun `stage 2 two-word trigram and infinitive context improves sentence resolution`() {
        val cases = listOf(
            "see you tomoro" to "see you tomorrow",
            "my best frend" to "my best friend",
            "want to priper" to "want to prepare",
            "make me lafai" to "make me laugh",
            "on the ruf" to "on the roof",
            "a ruf road" to "a rough road"
        )
        cases.forEach { (input, expected) ->
            val res = engine.convertSentence(input)
            assertEquals("Failed trigram context for '$input'", expected, res.convertedText)
        }
    }

    @Test
    fun `stage 6 warm conversion throughput stays fast offline with normalizer LRU cache`() {
        val sampleTokens = listOf(
            "karunta", "lafai", "eone", "tomoro", "frend", "beliiv",
            "ekshun", "nife", "bisi", "skedjul", "nolij", "diffikalt",
            "hello", "world", "today", "because", "through", "enough"
        )

        // Warm up caches & JVM
        repeat(20) {
            sampleTokens.forEach { engine.convertWord(it) }
        }

        val startNanos = System.nanoTime()
        val iterations = 15
        repeat(iterations) {
            sampleTokens.forEach { engine.convertWord(it) }
        }
        val totalNanos = System.nanoTime() - startNanos
        val totalWords = iterations * sampleTokens.size
        val avgMicrosPerWord = (totalNanos / 1_000.0) / totalWords

        assertTrue(
            "Expected avg word latency < 3500 us offline, got $avgMicrosPerWord us",
            avgMicrosPerWord < 3500.0
        )
        assertTrue(engine.normalizer.cacheSize() > 0)

        // Memory trim reduces cached signatures cleanly without breaking subsequent conversions
        engine.normalizer.trimCache(4)
        assertTrue(engine.normalizer.cacheSize() <= 4)
        assertEquals("current", engine.convertWord("karunta").finalOutput)
    }
}
