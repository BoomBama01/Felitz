package com.example.felik.engine

/**
 * Calibrates final confidence from candidate scores, rank separation margin,
 * input risk heuristics, and thresholds in [ConfidenceConfig].
 */
class ConfidenceScorer(
    val config: ConfidenceConfig = ConfidenceConfig()
) {
    data class ScoringDecision(
        val decision: CorrectionDecision,
        val confidence: Double,
        val chosenWord: String?
    )

    fun decide(
        coreLower: String,
        rankedCandidates: List<CandidateScore>
    ): ScoringDecision {
        if (rankedCandidates.isEmpty()) {
            return ScoringDecision(
                decision = CorrectionDecision.KEEP_ORIGINAL,
                confidence = 0.0,
                chosenWord = null
            )
        }

        val top = rankedCandidates[0]
        val second = rankedCandidates.getOrNull(1)
        val margin = if (second != null) (top.finalScore - second.finalScore) else 0.25

        val marginAdjustment = when {
            margin >= 0.10 -> 0.05
            margin >= 0.03 -> 0.02
            margin < 0.015 && top.phoneticSimilarity < 0.85 -> -0.05
            else -> 0.0
        }

        val shortPenalty = if (coreLower.length <= 2) -0.18 else 0.0

        val calibratedConfidence = (top.finalScore + marginAdjustment + shortPenalty)
            .coerceIn(0.0, 1.0)

        val strongContextAssist = top.contextScore >= 0.40 &&
            calibratedConfidence >= config.strongContextOverrideThreshold &&
            margin >= 0.02

        val decision = when {
            calibratedConfidence >= config.autoCorrectThreshold &&
                (margin >= 0.025 || top.phoneticSimilarity >= 0.82) ->
                CorrectionDecision.AUTO_CORRECT
            strongContextAssist ->
                CorrectionDecision.AUTO_CORRECT
            calibratedConfidence >= config.suggestionThreshold ->
                CorrectionDecision.SUGGEST_ONLY
            else ->
                CorrectionDecision.KEEP_ORIGINAL
        }

        return ScoringDecision(
            decision = decision,
            confidence = calibratedConfidence,
            chosenWord = if (decision != CorrectionDecision.KEEP_ORIGINAL) top.word else null
        )
    }
}
