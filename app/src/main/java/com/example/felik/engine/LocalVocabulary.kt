package com.example.felik.engine

/**
 * Offline in-memory English vocabulary, protection registry, phonetic inverted indexes,
 * and local bigram collocation table. Zero network access.
 */
class LocalVocabulary(
    private val normalizer: PhoneticNormalizer = PhoneticNormalizer()
) {
    val entries: List<VocabEntry>
    private val entryByWord: Map<String, VocabEntry>
    private val byPhoneticStream: Map<String, List<VocabEntry>>
    private val byConsonantSkeleton: Map<String, List<VocabEntry>>
    private val byFuzzySkeleton: Map<String, List<VocabEntry>>
    private val bySoundex: Map<String, List<VocabEntry>>

    /**
     * Local rule-crafted collocation pairs (previousWord -> set of strongly expected nextWords)
     * and (nextWord -> set of strongly expected previousWords).
     */
    val forwardBigrams: Map<String, Set<String>>
    val backwardBigrams: Map<String, Set<String>>

    init {
        val built = LexiconData.words.map { raw ->
            VocabEntry(
                word = raw.word,
                frequency = raw.freq,
                tags = raw.tags,
                signature = normalizer.normalize(raw.word)
            )
        }
        entries = built
        entryByWord = built.associateBy { it.word }

        val streamMap = HashMap<String, MutableList<VocabEntry>>()
        val skelMap = HashMap<String, MutableList<VocabEntry>>()
        val fuzzyMap = HashMap<String, MutableList<VocabEntry>>()
        val soundexMap = HashMap<String, MutableList<VocabEntry>>()

        for (entry in built) {
            val sig = entry.signature
            streamMap.getOrPut(sig.phoneticStream) { mutableListOf() }.add(entry)
            skelMap.getOrPut(sig.consonantSkeleton) { mutableListOf() }.add(entry)
            soundexMap.getOrPut(sig.soundex) { mutableListOf() }.add(entry)
            for (fuzzy in sig.fuzzySkeletons) {
                fuzzyMap.getOrPut(fuzzy) { mutableListOf() }.add(entry)
            }
        }

        byPhoneticStream = streamMap
        byConsonantSkeleton = skelMap
        byFuzzySkeleton = fuzzyMap
        bySoundex = soundexMap

        val fwd = buildForwardBigrams()
        forwardBigrams = fwd
        val bwd = HashMap<String, MutableSet<String>>()
        for ((left, rights) in fwd) {
            for (right in rights) {
                bwd.getOrPut(right) { mutableSetOf() }.add(left)
            }
        }
        backwardBigrams = bwd
    }

    val size: Int
        get() = entries.size

    fun lookupExact(wordLower: String): VocabEntry? = entryByWord[wordLower]

    fun isKnownEnglishWord(wordLower: String): Boolean = entryByWord.containsKey(wordLower)

    fun detectProtectionReason(
        rawToken: String,
        coreLower: String,
        isSentenceStart: Boolean
    ): TokenProtectionReason {
        if (coreLower.isEmpty() || !coreLower.all { it in 'a'..'z' || it == '\'' }) {
            return TokenProtectionReason.NON_ALPHABETIC_OR_SYMBOL
        }
        if (rawToken.startsWith("@") || rawToken.startsWith("#") ||
            rawToken.contains("://") || rawToken.contains("@")
        ) {
            return TokenProtectionReason.NON_ALPHABETIC_OR_SYMBOL
        }
        if (coreLower in ProtectedTokens.contractions) {
            return TokenProtectionReason.CONTRACTION
        }
        if (coreLower in ProtectedTokens.slangAndInformal) {
            return TokenProtectionReason.SLANG_OR_INFORMAL
        }
        if (coreLower in ProtectedTokens.abbreviationsAndAcronyms) {
            return TokenProtectionReason.ABBREVIATION_OR_ACRONYM
        }
        // Protect short ALL-CAPS acronyms (e.g., FBI, CPU, SDK) while allowing CAPS-LOCK words like FREND
        val alphaOnly = rawToken.filter { it.isLetter() }
        if (alphaOnly.length in 2..4 && alphaOnly.all { it.isUpperCase() } &&
            (alphaOnly.length <= 3 || alphaOnly.none { it.lowercaseChar() in setOf('a', 'e', 'i', 'o', 'u') })
        ) {
            return TokenProtectionReason.ABBREVIATION_OR_ACRONYM
        }
        if (coreLower in ProtectedTokens.properNames) {
            return TokenProtectionReason.PROPER_NAME
        }
        if (ProtectedTokens.isIntentionalExpression(coreLower)) {
            return TokenProtectionReason.INTENTIONAL_EXPRESSION
        }
        if (isKnownEnglishWord(coreLower)) {
            return TokenProtectionReason.VALID_ENGLISH_WORD
        }
        // Protect capitalized mid-sentence words (probable person/place/brand name)
        if (!isSentenceStart && alphaOnly.length >= 2 &&
            alphaOnly.first().isUpperCase() && alphaOnly.drop(1).all { it.isLowerCase() }
        ) {
            return TokenProtectionReason.MID_SENTENCE_PROPER_NOUN
        }
        return TokenProtectionReason.NONE
    }

    fun findByPhoneticStream(stream: String): List<VocabEntry> =
        byPhoneticStream[stream].orEmpty()

    fun findByConsonantSkeleton(skeleton: String): List<VocabEntry> =
        byConsonantSkeleton[skeleton].orEmpty()

    fun findByFuzzySkeleton(fuzzy: String): List<VocabEntry> =
        byFuzzySkeleton[fuzzy].orEmpty()

    fun findBySoundex(soundex: String): List<VocabEntry> =
        bySoundex[soundex].orEmpty()

    private fun buildForwardBigrams(): Map<String, Set<String>> = mapOf(
        "current" to setOf("situation", "status", "version", "time", "state", "level", "rate", "price", "project", "work", "location", "address", "account", "issue", "problem", "system"),
        "the" to setOf("current", "friend", "situation", "status", "best", "problem", "answer", "question", "morning", "night", "future", "world", "weather", "schedule"),
        "my" to setOf("friend", "friends", "current", "phone", "family", "brother", "sister", "mother", "father", "teacher", "doctor", "manager", "office", "home", "house", "car", "name", "life"),
        "your" to setOf("friend", "friends", "current", "phone", "family", "name", "time", "work", "question", "answer", "message", "email"),
        "our" to setOf("friend", "friends", "current", "team", "project", "work", "school", "home", "office", "plan", "future"),
        "best" to setOf("friend", "friends", "thing", "way", "part", "time", "option", "choice", "idea", "practice"),
        "good" to setOf("friend", "morning", "evening", "night", "afternoon", "idea", "news", "time", "luck", "work", "job", "question"),
        "old" to setOf("friend", "friends", "house", "car", "phone", "school", "days", "time"),
        "new" to setOf("friend", "friends", "phone", "job", "project", "version", "car", "house", "idea", "year"),
        "close" to setOf("friend", "friends", "enough", "together"),
        "see" to setOf("you", "tomorrow", "today", "tonight", "later", "soon", "again"),
        "you" to setOf("tomorrow", "today", "tonight", "laugh", "even", "know", "think", "want", "need", "like", "have", "can", "will"),
        "until" to setOf("tomorrow", "today", "tonight", "later", "monday", "friday", "sunday"),
        "by" to setOf("tomorrow", "today", "tonight", "myself", "yourself"),
        "for" to setOf("tomorrow", "today", "example", "sure", "now", "free"),
        "tomorrow" to setOf("morning", "afternoon", "evening", "night"),
        "not" to setOf("even", "laugh", "sure", "ready", "enough", "possible", "available", "happy", "working"),
        "don't" to setOf("laugh", "even", "know", "worry", "think", "want", "need", "forget", "believe"),
        "dont" to setOf("laugh", "even", "know", "worry", "think", "want", "need", "forget", "believe"),
        "didn't" to setOf("laugh", "even", "know", "think", "want", "need", "see", "hear"),
        "didnt" to setOf("laugh", "even", "know", "think", "want", "need", "see", "hear"),
        "can't" to setOf("even", "laugh", "believe", "wait", "understand", "remember", "find", "help"),
        "cant" to setOf("even", "laugh", "believe", "wait", "understand", "remember", "find", "help"),
        "couldn't" to setOf("even", "laugh", "believe", "find", "sleep"),
        "wouldn't" to setOf("even", "laugh", "know"),
        "to" to setOf("laugh", "work", "sleep", "eat", "drink", "speak", "write", "read", "learn", "help", "meet", "leave", "stay", "wait", "believe", "receive", "explain"),
        "even" to setOf("if", "though", "better", "more", "worse", "less", "when", "after", "before", "now", "today", "tomorrow", "more"),
        "laugh" to setOf("at", "about", "together", "loud", "with"),
        "make" to setOf("me", "you", "us", "sure", "sense", "money"),
        "made" to setOf("me", "him", "her", "us", "sense"),
        "very" to setOf("good", "nice", "happy", "busy", "easy", "important", "different", "difficult", "funny", "helpful", "tired", "hungry", "special"),
        "right" to setOf("now", "here", "there", "away"),
        "rough" to setOf("road", "day", "time", "start", "patch", "idea"),
        "thank" to setOf("you", "god"),
        "high" to setOf("school", "quality", "level", "speed", "pressure"),
        "at" to setOf("school", "home", "work", "night", "least", "first", "last"),
        "in" to setOf("school", "time", "front", "fact", "general", "public", "english", "trouble")
    )
}
