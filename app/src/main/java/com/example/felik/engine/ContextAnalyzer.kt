package com.example.felik.engine

/**
 * Rule-based local context analyzer (Stage 2: Sentence Context Understanding).
 *
 * Uses a 2-word left window (`prev2`, `prev1`) plus right neighbor (`next`),
 * local bigram & trigram collocations from [LocalVocabulary], and syntactic slot expectations
 * (determiner + adjective + noun, modal/auxiliary + verb, subject + verb, etc.).
 * Completely offline and rule-based — no trained neural language model.
 */
class ContextAnalyzer(
    private val vocabulary: LocalVocabulary
) {
    data class ContextEvaluation(
        val contextScore: Double,
        val reasons: List<String>
    )

    fun analyze(
        previousWordLower: String?,
        nextWordLower: String?,
        candidate: VocabEntry,
        previousTwoWordLower: String? = null
    ): ContextEvaluation {
        var score = 0.0
        val reasons = mutableListOf<String>()

        val prev = previousWordLower?.takeIf { it.isNotEmpty() }
        val prev2 = previousTwoWordLower?.takeIf { it.isNotEmpty() }
        val next = nextWordLower?.takeIf { it.isNotEmpty() }

        // 1. Direct bigram collocation lookup (prev1 -> candidate)
        if (prev != null) {
            val expectedAfterPrev = vocabulary.forwardBigrams[prev]
            if (expectedAfterPrev != null && candidate.word in expectedAfterPrev) {
                score += 0.45
                reasons += "collocation \"$prev ${candidate.word}\""
            }
        }

        // 2. Direct bigram collocation lookup (candidate -> next)
        if (next != null) {
            val expectedAfterCand = vocabulary.forwardBigrams[candidate.word]
            if (expectedAfterCand != null && next in expectedAfterCand) {
                score += 0.45
                reasons += "collocation \"${candidate.word} $next\""
            }
        }

        // 3. Two-word left trigram phrase cues (prev2 + prev1 -> candidate)
        if (prev2 != null && prev != null) {
            val phraseKey = "$prev2 $prev"
            val expectedAfterPhrase = TRIGRAM_EXPECTATIONS[phraseKey]
            if (expectedAfterPhrase != null && candidate.word in expectedAfterPhrase) {
                score += 0.40
                reasons += "phrase \"$phraseKey ${candidate.word}\""
            }
            // "going to <VERB>", "want to <VERB>", "have to <VERB>"
            if (prev == "to" && prev2 in INFINITIVE_TRIGGERS && WordTag.VERB in candidate.tags) {
                score += 0.20
                reasons += "infinitive \"$phraseKey ${candidate.word}\""
            }
            // "my best <NOUN>", "the current <NOUN>"
            if (prev2 in DETERMINERS && WordTag.ADJ in (vocabulary.lookupExact(prev)?.tags ?: emptySet()) &&
                WordTag.NOUN in candidate.tags
            ) {
                score += 0.22
                reasons += "head noun after \"$phraseKey\""
            }
        }

        // 4. Syntactic slot compatibility heuristics
        val prevEntry = prev?.let { vocabulary.lookupExact(it) }
        val nextEntry = next?.let { vocabulary.lookupExact(it) }

        if (prev != null) {
            when {
                prev in DETERMINERS -> {
                    if (WordTag.NOUN in candidate.tags || WordTag.ADJ in candidate.tags) {
                        score += 0.18
                        reasons += "noun/adj slot after \"$prev\""
                    }
                    val startsWithVowel = candidate.word.first() in VOWELS
                    if (prev == "an" && startsWithVowel) {
                        score += 0.14
                        reasons += "vowel-initial after \"an\""
                    } else if (prev == "a" && !startsWithVowel) {
                        score += 0.10
                    } else if (prev == "an" && !startsWithVowel) {
                        score -= 0.12
                    }
                }
                prev in AUX_OR_INFINITIVE -> {
                    if (WordTag.VERB in candidate.tags || WordTag.ADV in candidate.tags) {
                        score += 0.22
                        reasons += "verb/adv slot after \"$prev\""
                    }
                }
                prev in DEGREE_ADVERBS -> {
                    if (WordTag.ADJ in candidate.tags || WordTag.ADV in candidate.tags) {
                        score += 0.20
                        reasons += "adj/adv slot after \"$prev\""
                    }
                }
                prev in SUBJECT_PRONOUNS -> {
                    if (WordTag.VERB in candidate.tags || WordTag.AUX in candidate.tags || WordTag.ADV in candidate.tags) {
                        score += 0.18
                        reasons += "verb/aux slot after subject \"$prev\""
                    }
                }
                prevEntry != null && WordTag.PREP in prevEntry.tags -> {
                    if (WordTag.NOUN in candidate.tags || WordTag.TIME in candidate.tags ||
                        WordTag.PRON in candidate.tags
                    ) {
                        score += 0.14
                        reasons += "object/time slot after prep \"$prev\""
                    }
                }
            }
        }

        if (next != null && nextEntry != null) {
            if (WordTag.ADJ in candidate.tags && WordTag.NOUN in nextEntry.tags) {
                score += if (prev in DETERMINERS) 0.30 else 0.16
                reasons += "modifier before noun \"$next\""
            }
            if (WordTag.ADV in candidate.tags &&
                (WordTag.ADJ in nextEntry.tags || WordTag.VERB in nextEntry.tags || WordTag.CONJ in nextEntry.tags)
            ) {
                score += 0.12
            }
        }

        return ContextEvaluation(
            contextScore = score.coerceIn(0.0, 1.0),
            reasons = reasons.distinct()
        )
    }

    companion object {
        private val VOWELS = setOf('a', 'e', 'i', 'o', 'u')
        private val DETERMINERS = setOf("a", "an", "the", "my", "your", "our", "his", "her", "their", "this", "that", "these", "those", "every", "some", "any")
        private val AUX_OR_INFINITIVE = setOf("to", "will", "would", "can", "could", "should", "must", "might", "may", "do", "does", "did", "don't", "dont", "didn't", "didnt", "can't", "cant", "won't", "wont")
        private val DEGREE_ADVERBS = setOf("very", "so", "too", "quite", "really", "pretty", "extremely", "totally")
        private val SUBJECT_PRONOUNS = setOf("i", "you", "we", "they", "he", "she", "it")
        private val INFINITIVE_TRIGGERS = setOf("want", "going", "need", "have", "try", "trying", "love", "like", "ready", "happy", "forgot", "forget", "remember", "decide", "decided")

        private val TRIGRAM_EXPECTATIONS: Map<String, Set<String>> = mapOf(
            "see you" to setOf("tomorrow", "today", "tonight", "soon", "later", "there", "here"),
            "talk to" to setOf("you", "him", "her", "them", "someone"),
            "my best" to setOf("friend", "friends", "time", "work", "idea"),
            "on the" to setOf("roof", "road", "table", "floor", "phone", "way", "right", "left"),
            "make me" to setOf("laugh", "happy", "smile", "feel", "better"),
            "made me" to setOf("laugh", "happy", "smile", "feel", "angry", "sad"),
            "did not" to setOf("even", "laugh", "know", "think", "see", "understand"),
            "do not" to setOf("laugh", "even", "know", "worry", "forget"),
            "will not" to setOf("even", "laugh", "work", "happen", "forget"),
            "in my" to setOf("opinion", "house", "room", "office", "mind", "life", "phone"),
            "at the" to setOf("station", "airport", "office", "hospital", "school", "moment", "time")
        )
    }
}
