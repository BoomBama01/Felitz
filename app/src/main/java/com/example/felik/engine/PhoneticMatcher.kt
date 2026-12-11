package com.example.felik.engine

import kotlin.math.max
import kotlin.math.min

/**
 * Computes phonetic similarity and character similarity between an input token
 * and candidate [VocabEntry] items using deterministic string/phonetic algorithms.
 */
class PhoneticMatcher {

    data class MatchEvaluation(
        val phoneticSimilarity: Double,
        val characterSimilarity: Double,
        val reasons: List<String>
    )

    fun evaluate(
        inputSignature: PhoneticSignature,
        rawLower: String,
        candidate: VocabEntry
    ): MatchEvaluation {
        val candSig = candidate.signature
        val reasons = mutableListOf<String>()

        // 1. Phonetic stream similarity (true exact stream match gets homophone boost)
        val streamSim = normalizedEditSimilarity(
            inputSignature.phoneticStream,
            candSig.phoneticStream
        )
        val exactStreamMatch = inputSignature.phoneticStream == candSig.phoneticStream
        if (exactStreamMatch) {
            reasons += "exact phonetic stream (${candSig.phoneticStream})"
        }

        // 2. Consonant skeleton similarity (with fuzzy-glide check)
        val exactSkeletonSim = normalizedEditSimilarity(
            inputSignature.consonantSkeleton,
            candSig.consonantSkeleton
        )
        val fuzzyMatch = candSig.consonantSkeleton in inputSignature.fuzzySkeletons ||
            inputSignature.consonantSkeleton in candSig.fuzzySkeletons
        val skeletonSim = when {
            inputSignature.consonantSkeleton == candSig.consonantSkeleton -> {
                reasons += "consonant skeleton match (${candSig.consonantSkeleton})"
                1.0
            }
            fuzzyMatch -> {
                reasons += "fuzzy phonetic skeleton match"
                val inSkel = inputSignature.consonantSkeleton
                val caSkel = candSig.consonantSkeleton
                val initialVowelOnlyDiff = inSkel.length >= 3 && caSkel.length >= 3 &&
                    inSkel[0].isUpperCase() && caSkel[0].isUpperCase() &&
                    inSkel.substring(1) == caSkel.substring(1)
                val hasTAndD = (inSkel.contains('d') && caSkel.contains('T')) ||
                    (inSkel.contains('T') && caSkel.contains('d'))
                val hasTAndTh = (inSkel.contains('t') && caSkel.contains('T')) ||
                    (inSkel.contains('T') && caSkel.contains('t'))
                val floor = when {
                    initialVowelOnlyDiff -> 0.95
                    hasTAndD || hasTAndTh -> 0.94
                    else -> 0.88
                }
                max(exactSkeletonSim, floor)
            }
            else -> exactSkeletonSim
        }

        // 3. Vowel-wildcard phonetic alignment
        val inputWild = toVowelWildcard(inputSignature.phoneticStream)
        val candWild = toVowelWildcard(candSig.phoneticStream)
        val wildcardSim = normalizedEditSimilarity(inputWild, candWild)
        if (inputWild == candWild && inputWild.isNotEmpty()) {
            reasons += "syllable pattern match ($inputWild)"
        }

        // 4. Initial sound anchor
        val initialScore = computeInitialAlignment(inputSignature, candSig)

        // 5. Stressed/first vowel class agreement (with schwa/central vowel tolerance)
        val vowelScore = computeVowelClassAlignment(
            inputSignature.stressedVowelClass,
            candSig.stressedVowelClass,
            reasons
        )

        // 6. Final vowel presence alignment (distinguishes "foto" from "foot", "siti" from "sit", "redy" from "red")
        val inEndsVowel = inputSignature.phoneticStream.lastOrNull() in FINAL_VOWEL_CHARS
        val caEndsVowel = candSig.phoneticStream.lastOrNull() in FINAL_VOWEL_CHARS
        val finalVowelBonus = when {
            inEndsVowel && caEndsVowel -> 0.06
            inEndsVowel != caEndsVowel -> -0.06
            else -> 0.0
        }

        // 7. Soundex agreement
        val soundexScore = if (inputSignature.soundex == candSig.soundex) {
            reasons += "soundex match (${candSig.soundex})"
            1.0
        } else {
            0.0
        }

        val phoneticSimilarity = (
            0.34 * skeletonSim +
                0.22 * streamSim +
                0.17 * wildcardSim +
                0.08 * initialScore +
                0.15 * vowelScore +
                0.04 * soundexScore +
                finalVowelBonus
            ).coerceIn(0.0, 1.0)

        // 8. Character similarity: Damerau-Levenshtein + Jaro-Winkler
        val dlSim = normalizedDamerauSimilarity(rawLower, candidate.word)
        val jwSim = jaroWinkler(rawLower, candidate.word)
        val characterSimilarity = (0.55 * dlSim + 0.45 * jwSim).coerceIn(0.0, 1.0)

        return MatchEvaluation(
            phoneticSimilarity = phoneticSimilarity,
            characterSimilarity = characterSimilarity,
            reasons = if (reasons.size <= 1) reasons else reasons.distinct()
        )
    }

    private fun computeVowelClassAlignment(
        inVowel: Char?,
        candVowel: Char?,
        reasons: MutableList<String>
    ): Double {
        if (inVowel == null || candVowel == null) return 0.5
        if (inVowel == candVowel) {
            reasons += "primary vowel class match ($candVowel)"
            return 1.0
        }
        return if ((inVowel to candVowel) in CLOSE_VOWEL_PAIRS) 0.72 else 0.18
    }

    private fun computeInitialAlignment(
        input: PhoneticSignature,
        cand: PhoneticSignature
    ): Double {
        val inFirst = input.consonantSkeleton.firstOrNull()
        val caFirst = cand.consonantSkeleton.firstOrNull()
        if (inFirst == null || caFirst == null) return 0.5
        if (inFirst == caFirst) return 1.0

        return if ((inFirst to caFirst) in CLOSE_INITIAL_PAIRS) 0.78 else 0.15
    }

    private fun toVowelWildcard(stream: String): String {
        if (stream.isEmpty()) return ""
        val trimmed = if (stream.length > 3 && stream.last() in VOWELS) stream.dropLast(1) else stream
        val sb = StringBuilder(trimmed.length)
        for (i in trimmed.indices) {
            val ch = trimmed[i]
            if (i > 0 && ch in VOWELS) {
                if (sb.lastOrNull() != '*') sb.append('*')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    companion object {
        private val VOWELS = setOf('a', 'e', 'i', 'o', 'u')
        private val FINAL_VOWEL_CHARS = setOf('i', 'o')
        private val CLOSE_VOWEL_PAIRS = setOf(
            'A' to 'U', 'U' to 'A',
            'A' to 'E', 'E' to 'A',
            'A' to 'O', 'O' to 'A',
            'E' to 'I', 'I' to 'E',
            'O' to 'U', 'U' to 'O'
        )
        private val CLOSE_INITIAL_PAIRS = setOf(
            'v' to 'w', 'w' to 'v',
            'g' to 'j', 'j' to 'g',
            'T' to 't', 't' to 'T',
            'T' to 'd', 'd' to 'T',
            'y' to 'U', 'U' to 'y',
            'h' to 'O', 'O' to 'h',
            'A' to 'E', 'E' to 'A',
            'A' to 'O', 'O' to 'A',
            'E' to 'I', 'I' to 'E',
            'O' to 'U', 'U' to 'O'
        )

        fun normalizedEditSimilarity(a: String, b: String): Double {
            if (a == b) return 1.0
            val maxLen = max(a.length, b.length)
            if (maxLen == 0) return 1.0
            val dist = levenshtein(a, b)
            return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
        }

        fun normalizedDamerauSimilarity(a: String, b: String): Double {
            if (a == b) return 1.0
            val maxLen = max(a.length, b.length)
            if (maxLen == 0) return 1.0
            val dist = damerauLevenshtein(a, b)
            return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
        }

        fun levenshtein(a: String, b: String): Int {
            if (a == b) return 0
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            val prev = IntArray(b.length + 1) { it }
            val curr = IntArray(b.length + 1)
            for (i in 1..a.length) {
                curr[0] = i
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                }
                curr.copyInto(prev)
            }
            return prev[b.length]
        }

        fun damerauLevenshtein(a: String, b: String): Int {
            if (a == b) return 0
            val n = a.length
            val m = b.length
            if (n == 0) return m
            if (m == 0) return n
            val cols = m + 1
            val dp = IntArray((n + 1) * cols)
            for (i in 0..n) dp[i * cols] = i
            for (j in 0..m) dp[j] = j

            for (i in 1..n) {
                val rowOff = i * cols
                val prevOff = (i - 1) * cols
                val prev2Off = if (i > 1) (i - 2) * cols else 0
                val ai = a[i - 1]
                for (j in 1..m) {
                    val bj = b[j - 1]
                    val cost = if (ai == bj) 0 else 1
                    var best = min(
                        min(dp[prevOff + j] + 1, dp[rowOff + j - 1] + 1),
                        dp[prevOff + j - 1] + cost
                    )
                    if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == bj) {
                        best = min(best, dp[prev2Off + j - 2] + 1)
                    }
                    dp[rowOff + j] = best
                }
            }
            return dp[n * cols + m]
        }

        fun jaroWinkler(s1: String, s2: String): Double {
            if (s1 == s2) return 1.0
            val len1 = s1.length
            val len2 = s2.length
            if (len1 == 0 || len2 == 0) return 0.0

            val matchDistance = max(0, max(len1, len2) / 2 - 1)
            val s1Matches = BooleanArray(len1)
            val s2Matches = BooleanArray(len2)
            var matches = 0

            for (i in 0 until len1) {
                val start = max(0, i - matchDistance)
                val end = min(i + matchDistance + 1, len2)
                for (j in start until end) {
                    if (s2Matches[j]) continue
                    if (s1[i] != s2[j]) continue
                    s1Matches[i] = true
                    s2Matches[j] = true
                    matches++
                    break
                }
            }
            if (matches == 0) return 0.0

            var transpositions = 0
            var k = 0
            for (i in 0 until len1) {
                if (!s1Matches[i]) continue
                while (!s2Matches[k]) k++
                if (s1[i] != s2[k]) transpositions++
                k++
            }

            val m = matches.toDouble()
            val jaro = (m / len1 + m / len2 + (m - transpositions / 2.0) / m) / 3.0
            var prefix = 0
            val maxPrefix = min(4, min(len1, len2))
            while (prefix < maxPrefix && s1[prefix] == s2[prefix]) {
                prefix++
            }
            return jaro + prefix * 0.1 * (1.0 - jaro)
        }
    }
}
