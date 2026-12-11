package com.example.wordmind.phonetic

import android.content.Context
import com.example.felik.engine.CandidateGenerator
import com.example.felik.engine.ConfidenceConfig
import com.example.felik.engine.CorrectionResult
import com.example.felik.engine.FilePersonalizationStorage
import com.example.felik.engine.LocalPersonalizer
import com.example.felik.engine.LocalVocabulary
import com.example.felik.engine.PersonalizationSnapshot
import com.example.felik.engine.PhoneticMatcher
import com.example.felik.engine.PhoneticNormalizer
import com.example.felik.engine.PhoneticSignature
import com.example.felik.engine.VocabEntry
import com.example.wordmind.settings.KeyboardSettings
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

typealias ContextAnalyzer = com.example.felik.engine.ContextAnalyzer
typealias CorrectionEngine = com.example.felik.engine.CorrectionEngine

/**
 * Facade exposing the preserved offline phonetic normalization, recall, and matching stack.
 */
class PhoneticEngine(
    val vocabulary: LocalVocabulary = LocalVocabulary(),
    val normalizer: PhoneticNormalizer = PhoneticNormalizer(),
    val candidateGenerator: CandidateGenerator = CandidateGenerator(vocabulary),
    val matcher: PhoneticMatcher = PhoneticMatcher()
) {
    fun normalize(word: String): PhoneticSignature = normalizer.normalize(word)

    fun candidatesFor(wordLower: String): List<VocabEntry> {
        val sig = normalizer.normalize(wordLower)
        return candidateGenerator.generate(sig, wordLower)
    }
}

/**
 * Offline local learning engine wrapping [LocalPersonalizer] with app-private JSON persistence.
 */
class LocalLearningEngine(
    private val personalizer: LocalPersonalizer
) {
    fun isProtected(wordLower: String): Boolean = personalizer.isCustomProtectedWord(wordLower)

    fun isSuppressed(rawLower: String, candidateLower: String): Boolean =
        personalizer.isCorrectionSuppressed(rawLower, candidateLower)

    fun recordCommittedWord(word: String, previousWord: String? = null) =
        personalizer.recordCommittedWord(word, previousWord)

    fun addCustomWord(word: String) = personalizer.addCustomWord(word)

    fun recordCorrectionAccepted(rawToken: String, chosenWord: String, previousWord: String? = null) =
        personalizer.recordCorrectionAccepted(rawToken, chosenWord, previousWord)

    fun recordCorrectionRejected(rawToken: String, autoCorrectedWord: String) =
        personalizer.recordCorrectionRejected(rawToken, autoCorrectedWord)

    fun snapshot(): PersonalizationSnapshot = personalizer.snapshot()

    fun clearAll() = personalizer.clearAll()

    fun rawPersonalizer(): LocalPersonalizer = personalizer
}

/**
 * Shared process-local holder unifying WordMind's [CorrectionEngine], [LocalLearningEngine],
 * and [KeyboardSettings] across the IME service and Settings activity.
 */
object WordMindEngineRegistry {
    @Volatile
    private var sharedCorrectionEngine: CorrectionEngine? = null

    @Volatile
    private var sharedLearningEngine: LocalLearningEngine? = null

    @Volatile
    private var sharedSettings: KeyboardSettings? = null

    @Volatile
    private var cachedThreshold: Double = Double.NaN

    @Volatile
    private var cachedConfigOverride: ConfidenceConfig? = null

    private val defaultAutoThreshold = ConfidenceConfig().autoCorrectThreshold

    private val diskWriteExecutor: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "WordMind-Persist").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY + 1
            }
        }
    }

    fun getCorrectionEngine(context: Context): CorrectionEngine {
        sharedCorrectionEngine?.let { return it }
        synchronized(this) {
            sharedCorrectionEngine?.let { return it }
            val appCtx = context.applicationContext
            val storageFile = File(appCtx.filesDir, "wordmind_personalization.json")
            val personalizer = LocalPersonalizer(FilePersonalizationStorage(storageFile, diskWriteExecutor))
            val engine = CorrectionEngine(personalizer = personalizer)
            sharedCorrectionEngine = engine
            sharedLearningEngine = LocalLearningEngine(personalizer)
            return engine
        }
    }

    fun getLearningEngine(context: Context): LocalLearningEngine {
        getCorrectionEngine(context)
        return sharedLearningEngine!!
    }

    fun getSettings(context: Context): KeyboardSettings {
        sharedSettings?.let { return it }
        synchronized(this) {
            sharedSettings?.let { return it }
            val settings = KeyboardSettings(context.applicationContext)
            sharedSettings = settings
            return settings
        }
    }

    fun evaluateWord(
        engine: CorrectionEngine,
        rawToken: String,
        previousWord: String?,
        previousTwoWord: String?,
        isSentenceStart: Boolean,
        autoCorrectThreshold: Double
    ): CorrectionResult {
        val overrideConfig = if (autoCorrectThreshold == defaultAutoThreshold) {
            null
        } else {
            if (cachedThreshold != autoCorrectThreshold || cachedConfigOverride == null) {
                cachedConfigOverride = ConfidenceConfig(autoCorrectThreshold = autoCorrectThreshold)
                cachedThreshold = autoCorrectThreshold
            }
            cachedConfigOverride
        }
        return engine.convertWord(
            rawToken = rawToken,
            previousWord = previousWord,
            nextWord = null,
            isSentenceStart = isSentenceStart,
            configOverride = overrideConfig,
            previousTwoWord = previousTwoWord
        )
    }
}
