package com.example.felik.engine

import kotlin.math.abs

/**
 * Orchestrates the completely offline Felik phonetic conversion pipeline (Stages 1–4 & 6):
 * Tokenization -> Protection & Personal Dictionary Checks -> [PhoneticNormalizer] ->
 * [CandidateGenerator] -> [PhoneticMatcher] + [ContextAnalyzer] + [LocalPersonalizer] ->
 * Candidate Ranking -> [ConfidenceScorer].
 *
 * Strictly offline. Zero network calls, zero trained ML claims.
 */
class CorrectionEngine(
    val vocabulary: LocalVocabulary = LocalVocabulary(),
    val normalizer: PhoneticNormalizer = PhoneticNormalizer(),
    val candidateGenerator: CandidateGenerator = CandidateGenerator(vocabulary),
    val phoneticMatcher: PhoneticMatcher = PhoneticMatcher(),
    val contextAnalyzer: ContextAnalyzer = ContextAnalyzer(vocabulary),
    val confidenceScorer: ConfidenceScorer = ConfidenceScorer(),
    val personalizer: LocalPersonalizer = LocalPersonalizer()
) {
    /**
     * Converts a single token with optional surrounding context (`prev2`, `prev1`, `next`).
     */
    fun convertWord(
        rawToken: String,
        previousWord: String? = null,
        nextWord: String? = null,
        isSentenceStart: Boolean = true,
        configOverride: ConfidenceConfig? = null,
        previousTwoWord: String? = null
    ): CorrectionResult {
        val startNanos = System.nanoTime()
        val split = splitPunctuation(rawToken)
        val core = split.core
        val coreLower = core.lowercase()

        // Stage 4: Check user-learned custom words first
        if (coreLower.isNotEmpty() && personalizer.isCustomProtectedWord(coreLower)) {
            return protectedResult(
                rawToken = rawToken,
                core = core,
                split = split,
                reason = TokenProtectionReason.USER_LEARNED_WORD,
                coreLower = coreLower,
                startNanos = startNanos
            )
        }

        val protection = vocabulary.detectProtectionReason(
            rawToken = rawToken,
            coreLower = coreLower,
            isSentenceStart = isSentenceStart
        )

        if (protection != TokenProtectionReason.NONE) {
            return protectedResult(
                rawToken = rawToken,
                core = core,
                split = split,
                reason = protection,
                coreLower = coreLower,
                startNanos = startNanos
            )
        }

        val inputSig = normalizer.normalize(coreLower)
        val rawCandidates = candidateGenerator.generate(inputSig, coreLower)

        val prevLower = previousWord?.let { splitPunctuation(it).core.lowercase() }
        val prev2Lower = previousTwoWord?.let { splitPunctuation(it).core.lowercase() }
        val nextLower = nextWord?.let { splitPunctuation(it).core.lowercase() }

        val scoredWithRaw = rawCandidates.map { entry ->
            val match = phoneticMatcher.evaluate(inputSig, coreLower, entry)
            val context = contextAnalyzer.analyze(
                previousWordLower = prevLower,
                nextWordLower = nextLower,
                candidate = entry,
                previousTwoWordLower = prev2Lower
            )
            val personalBoost = personalizer.candidatePersonalBoost(
                rawLower = coreLower,
                candidateLower = entry.word,
                previousWordLower = prevLower
            )

            // Weighted deterministic ranking formula favoring phonetic fit
            val baseScore = 0.66 * match.phoneticSimilarity +
                0.18 * match.characterSimilarity +
                0.16 * entry.frequency

            val exactHomophoneBonus = if (inputSig.phoneticStream == entry.signature.phoneticStream) 0.12 else 0.0
            val exactSkeletonBonus = if (inputSig.consonantSkeleton == entry.signature.consonantSkeleton) 0.04 else 0.0
            val lenDiff = abs(entry.word.length - coreLower.length)
            val lengthPenalty = when {
                lenDiff > 3 -> 0.08
                lenDiff == 3 && inputSig.phoneticStream != entry.signature.phoneticStream -> 0.06
                lenDiff == 2 && inputSig.phoneticStream != entry.signature.phoneticStream -> 0.03
                else -> 0.0
            }
            val rawRankScore = baseScore + exactHomophoneBonus + exactSkeletonBonus +
                0.16 * context.contextScore + personalBoost - lengthPenalty
            val finalScore = rawRankScore.coerceIn(0.0, 1.0)

            val reasons = buildList {
                addAll(match.reasons)
                addAll(context.reasons)
                if (personalBoost > 0.0) add("learned personal preference")
            }.distinct()

            rawRankScore to CandidateScore(
                word = entry.word,
                phoneticSimilarity = match.phoneticSimilarity,
                characterSimilarity = match.characterSimilarity,
                frequencyPrior = entry.frequency,
                contextScore = context.contextScore,
                personalBoost = personalBoost,
                finalScore = finalScore,
                matchReasons = reasons
            )
        }

        val ranked = scoredWithRaw
            .sortedByDescending { it.first }
            .map { it.second }
            .take(5)

        val scorer = if (configOverride != null) ConfidenceScorer(configOverride) else confidenceScorer
        var scoringDecision = scorer.decide(coreLower, ranked)
        var finalProtection = TokenProtectionReason.NONE

        // Stage 4: Suppress auto-correction if user previously undid this exact correction repeatedly
        val topCandidateWord = scoringDecision.chosenWord
        if (scoringDecision.decision == CorrectionDecision.AUTO_CORRECT &&
            topCandidateWord != null &&
            personalizer.isCorrectionSuppressed(coreLower, topCandidateWord)
        ) {
            scoringDecision = ConfidenceScorer.ScoringDecision(
                decision = CorrectionDecision.SUGGEST_ONLY,
                confidence = scoringDecision.confidence,
                chosenWord = topCandidateWord
            )
            finalProtection = TokenProtectionReason.USER_REJECTED_CORRECTION
        }

        val finalToken = if (scoringDecision.decision == CorrectionDecision.AUTO_CORRECT &&
            scoringDecision.chosenWord != null
        ) {
            val cased = applyCasing(core, scoringDecision.chosenWord)
            "${split.leading}$cased${split.trailing}"
        } else {
            rawToken
        }

        val elapsedMicros = (System.nanoTime() - startNanos) / 1_000L

        return CorrectionResult(
            originalToken = rawToken,
            coreToken = core,
            leadingPunctuation = split.leading,
            trailingPunctuation = split.trailing,
            finalOutput = finalToken,
            suggestedWord = scoringDecision.chosenWord?.let { applyCasing(core, it) },
            decision = scoringDecision.decision,
            confidence = scoringDecision.confidence,
            protectionReason = finalProtection,
            inputSignature = inputSig,
            rankedCandidates = ranked,
            processingTimeMicros = elapsedMicros
        )
    }

    /**
     * Converts all whitespace-delimited tokens in a sentence while preserving punctuation,
     * spacing, casing, names, slang, abbreviations, and intentional expressions.
     */
    fun convertSentence(
        text: String,
        configOverride: ConfidenceConfig? = null
    ): SentenceCorrectionResult {
        val startNanos = System.nanoTime()
        if (text.isBlank()) {
            return SentenceCorrectionResult(
                originalText = text,
                convertedText = text,
                tokenResults = emptyList(),
                totalProcessingTimeMicros = 0L
            )
        }

        val parts = Regex("\\S+|\\s+").findAll(text).map { it.value }.toList()
        val wordIndices = parts.indices.filter { parts[it].isNotBlank() }

        val resultsByPartIndex = HashMap<Int, CorrectionResult>()
        var sentenceBoundary = true

        for (pos in wordIndices.indices) {
            val partIdx = wordIndices[pos]
            val token = parts[partIdx]
            val prevToken = if (pos > 0) parts[wordIndices[pos - 1]] else null
            val prev2Token = if (pos > 1) parts[wordIndices[pos - 2]] else null
            val nextToken = if (pos < wordIndices.lastIndex) parts[wordIndices[pos + 1]] else null

            val prevResolved = if (pos > 0) {
                resultsByPartIndex[wordIndices[pos - 1]]?.finalOutput ?: prevToken
            } else null
            val prev2Resolved = if (pos > 1) {
                resultsByPartIndex[wordIndices[pos - 2]]?.finalOutput ?: prev2Token
            } else null

            val result = convertWord(
                rawToken = token,
                previousWord = prevResolved,
                nextWord = nextToken,
                isSentenceStart = sentenceBoundary,
                configOverride = configOverride,
                previousTwoWord = prev2Resolved
            )
            resultsByPartIndex[partIdx] = result

            sentenceBoundary = token.endsWith(".") || token.endsWith("!") || token.endsWith("?")
        }

        val rebuilt = parts.mapIndexed { idx, segment ->
            resultsByPartIndex[idx]?.finalOutput ?: segment
        }.joinToString(separator = "")

        val tokenResults = wordIndices.mapNotNull { resultsByPartIndex[it] }
        val elapsedMicros = (System.nanoTime() - startNanos) / 1_000L

        return SentenceCorrectionResult(
            originalText = text,
            convertedText = rebuilt,
            tokenResults = tokenResults,
            totalProcessingTimeMicros = elapsedMicros
        )
    }

    private fun protectedResult(
        rawToken: String,
        core: String,
        split: SplitToken,
        reason: TokenProtectionReason,
        coreLower: String,
        startNanos: Long
    ): CorrectionResult = CorrectionResult(
        originalToken = rawToken,
        coreToken = core,
        leadingPunctuation = split.leading,
        trailingPunctuation = split.trailing,
        finalOutput = rawToken,
        suggestedWord = null,
        decision = CorrectionDecision.KEEP_ORIGINAL,
        confidence = if (reason == TokenProtectionReason.VALID_ENGLISH_WORD) 1.0 else 0.95,
        protectionReason = reason,
        inputSignature = null,
        rankedCandidates = emptyList(),
        processingTimeMicros = (System.nanoTime() - startNanos) / 1_000L
    )

    private data class SplitToken(
        val leading: String,
        val core: String,
        val trailing: String
    )

    private fun splitPunctuation(token: String): SplitToken {
        var start = 0
        var end = token.length
        while (start < end && !token[start].isLetterOrDigit() && token[start] != '@' && token[start] != '#') {
            start++
        }
        while (end > start && !token[end - 1].isLetterOrDigit()) {
            end--
        }
        return SplitToken(
            leading = token.substring(0, start),
            core = token.substring(start, end),
            trailing = token.substring(end)
        )
    }

    private fun applyCasing(originalCore: String, replacementLower: String): String {
        if (replacementLower == "i") return "I"
        if (originalCore.isEmpty()) return replacementLower
        return when {
            originalCore.length > 1 && originalCore.all { it.isUpperCase() } ->
                replacementLower.uppercase()
            originalCore.first().isUpperCase() ->
                replacementLower.replaceFirstChar { it.uppercaseChar() }
            else -> replacementLower
        }
    }
}
