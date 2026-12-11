package com.example.felik.engine

import kotlin.math.abs

/**
 * Recalls candidate words from [LocalVocabulary] using multiple offline channels:
 * 1. Exact phonetic stream match
 * 2. Exact consonant skeleton match
 * 3. Fuzzy / glide-tolerant skeleton match
 * 4. Soundex bucket match
 * 5. Length-bounded character edit scan (for orthographic/transposition edge cases)
 */
class CandidateGenerator(
    private val vocabulary: LocalVocabulary
) {
    fun generate(
        inputSignature: PhoneticSignature,
        rawLower: String,
        maxCandidates: Int = 30
    ): List<VocabEntry> {
        if (rawLower.isEmpty()) return emptyList()

        val candidates = LinkedHashMap<String, VocabEntry>()

        fun addAll(list: List<VocabEntry>) {
            for (entry in list) {
                candidates.putIfAbsent(entry.word, entry)
            }
        }

        // Channel 1: Exact normalized phonetic stream
        addAll(vocabulary.findByPhoneticStream(inputSignature.phoneticStream))

        // Channel 2: Exact consonant skeleton
        addAll(vocabulary.findByConsonantSkeleton(inputSignature.consonantSkeleton))

        // Channel 3: Fuzzy skeleton variants (consonant drops, v/w/o/u glides, voicing pairs)
        for (fuzzy in inputSignature.fuzzySkeletons) {
            addAll(vocabulary.findByFuzzySkeleton(fuzzy))
            addAll(vocabulary.findByConsonantSkeleton(fuzzy))
        }

        // Channel 4: Soundex bucket
        addAll(vocabulary.findBySoundex(inputSignature.soundex))

        // Channel 5: Bounded orthographic fallback for short/transposed words
        if (candidates.size < 12) {
            val maxLenDiff = if (rawLower.length <= 4) 2 else 3
            val maxDist = if (rawLower.length <= 4) 2 else 3
            for (entry in vocabulary.entries) {
                if (entry.word in candidates) continue
                if (abs(entry.word.length - rawLower.length) > maxLenDiff) continue
                val sameStart = entry.word.first() == rawLower.first() ||
                    entry.signature.consonantSkeleton.firstOrNull() ==
                    inputSignature.consonantSkeleton.firstOrNull()
                if (!sameStart && rawLower.length > 4) continue

                val dist = PhoneticMatcher.damerauLevenshtein(rawLower, entry.word)
                if (dist <= maxDist) {
                    candidates[entry.word] = entry
                    if (candidates.size >= maxCandidates * 2) break
                }
            }
        }

        return candidates.values.take(maxCandidates)
    }
}
