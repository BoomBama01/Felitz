package com.example.felik.engine

/**
 * Rule-based English phonetic normalizer (no trained ML model).
 *
 * Converts pronunciation-driven spellings into normalized phonetic streams,
 * consonant skeletons, Soundex codes, and glide-tolerant fuzzy skeletons.
 */
class PhoneticNormalizer {

    private val signatureCache = object : LinkedHashMap<String, PhoneticSignature>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PhoneticSignature>?): Boolean {
            return size > 512
        }
    }

    fun normalize(rawWord: String): PhoneticSignature {
        val cleaned = rawWord.lowercase().filter { it in 'a'..'z' }
        if (cleaned.isEmpty()) {
            return EMPTY_SIGNATURE
        }
        synchronized(signatureCache) {
            signatureCache[cleaned]?.let { return it }
        }
        val computed = computeSignature(cleaned)
        synchronized(signatureCache) {
            signatureCache[cleaned] = computed
        }
        return computed
    }

    fun cacheSize(): Int = synchronized(signatureCache) { signatureCache.size }

    fun trimCache(maxKeep: Int = 64) {
        synchronized(signatureCache) {
            if (maxKeep <= 0) {
                signatureCache.clear()
                return
            }
            val iter = signatureCache.entries.iterator()
            while (signatureCache.size > maxKeep && iter.hasNext()) {
                iter.next()
                iter.remove()
            }
        }
    }

    private fun computeSignature(cleaned: String): PhoneticSignature {

        val appliedRules = mutableListOf<String>()
        var stream = cleaned

        // 1. Initial silent-letter & Greek psych- clusters
        when {
            stream.startsWith("psych") -> {
                stream = "saik" + stream.substring(5)
                appliedRules += "psych->saik"
            }
            stream.startsWith("kn") && stream.length > 2 -> {
                stream = "n" + stream.substring(2)
                appliedRules += "initial kn->n"
            }
            stream.startsWith("gn") && stream.length > 2 -> {
                stream = "n" + stream.substring(2)
                appliedRules += "initial gn->n"
            }
            stream.startsWith("wr") && stream.length > 2 -> {
                stream = "r" + stream.substring(2)
                appliedRules += "initial wr->r"
            }
            stream.startsWith("ps") && stream.length > 2 -> {
                stream = "s" + stream.substring(2)
                appliedRules += "initial ps->s"
            }
            stream.startsWith("pt") && stream.length > 2 -> {
                stream = "t" + stream.substring(2)
                appliedRules += "initial pt->t"
            }
            stream.startsWith("rh") && stream.length > 2 -> {
                stream = "r" + stream.substring(2)
                appliedRules += "initial rh->r"
            }
            stream.startsWith("wh") && stream.length > 2 -> {
                if (stream.startsWith("who")) {
                    stream = "ho" + stream.substring(3)
                    appliedRules += "who->ho"
                } else {
                    stream = "w" + stream.substring(2)
                    appliedRules += "wh->w"
                }
            }
            stream.startsWith("x") -> {
                stream = "z" + stream.substring(1)
                appliedRules += "initial x->z"
            }
        }

        // 2. Final / medial silent clusters
        if (stream.endsWith("mb") && stream.length > 3) {
            stream = stream.dropLast(1)
            appliedRules += "final mb->m"
        }
        if (stream.endsWith("mn") && stream.length > 3) {
            stream = stream.dropLast(1)
            appliedRules += "final mn->m"
        }
        if (stream.endsWith("bt") && stream.length > 3) {
            stream = stream.dropLast(2) + "t"
            appliedRules += "final bt->t"
        }
        stream = applyReplacement(stream, "ceipt", "sit", "ceipt->sit", appliedRules)
        stream = applyReplacement(stream, "stle", "sl", "stle->sl", appliedRules)
        stream = applyReplacement(stream, "sten", "sn", "sten->sn", appliedRules)
        stream = applyReplacement(stream, "ften", "fn", "ften->fn", appliedRules)

        // 3. Common English suffix / digraph / trigraph phonetic rules
        stream = applyReplacement(stream, "psych", "saik", "psych->saik", appliedRules)
        stream = applyReplacement(stream, "tious", "Sus", "tious->Sus", appliedRules)
        stream = applyReplacement(stream, "cious", "Sus", "cious->Sus", appliedRules)
        stream = applyReplacement(stream, "tion", "Sn", "tion->Sn", appliedRules)
        stream = applyReplacement(stream, "sion", "Sn", "sion->Sn", appliedRules)
        stream = applyReplacement(stream, "cian", "Sn", "cian->Sn", appliedRules)
        stream = applyReplacement(stream, "shun", "Sn", "shun->Sn", appliedRules)
        stream = applyReplacement(stream, "shan", "Sn", "shan->Sn", appliedRules)
        stream = applyReplacement(stream, "oth", "aT", "oth->aT", appliedRules)
        stream = applyReplacement(stream, "ire", "air", "ire->air", appliedRules)
        if (stream in COMPOUND_ONE_WORDS) {
            stream = stream.dropLast(3) + "wan"
            appliedRules += "compound -one->wan"
        }
        stream = applyReplacement(stream, "though", "To", "though->To", appliedRules)
        stream = applyReplacement(stream, "through", "Tru", "through->Tru", appliedRules)
        stream = applyReplacement(stream, "ought", "ot", "ought->ot", appliedRules)
        stream = applyReplacement(stream, "aught", "ot", "aught->ot", appliedRules)
        stream = applyReplacement(stream, "cough", "kof", "cough->kof", appliedRules)
        stream = applyReplacement(stream, "ough", "uf", "ough->uf", appliedRules)
        stream = applyReplacement(stream, "augh", "af", "augh->af", appliedRules)
        stream = applyReplacement(stream, "ould", "ud", "ould->ud", appliedRules)
        stream = applyReplacement(stream, "eigh", "ei", "eigh->ei", appliedRules)
        stream = applyReplacement(stream, "igh", "ai", "igh->ai", appliedRules)
        stream = applyReplacement(stream, "sch", "sk", "sch->sk", appliedRules)
        stream = applyReplacement(stream, "dge", "j", "dge->j", appliedRules)
        stream = applyReplacement(stream, "dg", "j", "dg->j", appliedRules)
        stream = applyReplacement(stream, "tch", "C", "tch->C", appliedRules)
        stream = applyReplacement(stream, "ch", "C", "ch->C", appliedRules)
        stream = applyReplacement(stream, "sh", "S", "sh->S", appliedRules)
        stream = applyReplacement(stream, "th", "T", "th->T", appliedRules)
        stream = applyReplacement(stream, "ph", "f", "ph->f", appliedRules)
        stream = applyReplacement(stream, "qu", "kw", "qu->kw", appliedRules)
        stream = applyReplacement(stream, "ck", "k", "ck->k", appliedRules)
        stream = applyReplacement(stream, "gh", "", "silent gh", appliedRules)

        // 4. Context-sensitive C, G, S, X, Z
        stream = normalizeConsonantContext(stream, appliedRules)

        // 5. Collapse consonant repeats only, normalize vowel digraphs (ee/oo/ea), then collapse all repeats
        val consonantCollapsed = collapseConsonantRepeats(stream)
        if (consonantCollapsed != stream) {
            appliedRules += "collapse consonant repeats"
            stream = consonantCollapsed
        }
        stream = normalizeVowels(stream, appliedRules)

        // 7. Build consonant skeleton & vowel anchors
        val initialVowelAnchor = if (cleaned.first() in VOWELS) mapVowelClass(cleaned.first()) else null
        val stressedVowelClass = findFirstVowelClass(stream)
        val consonantSkeleton = buildConsonantSkeleton(stream, initialVowelAnchor)
        val soundex = computeSoundex(cleaned)
        val fuzzySkeletons = buildFuzzySkeletons(consonantSkeleton, stream, cleaned)

        return PhoneticSignature(
            originalLower = cleaned,
            phoneticStream = stream,
            consonantSkeleton = consonantSkeleton,
            initialVowelAnchor = initialVowelAnchor,
            stressedVowelClass = stressedVowelClass,
            soundex = soundex,
            fuzzySkeletons = fuzzySkeletons,
            appliedRules = if (appliedRules.size > 1) appliedRules.distinct() else appliedRules
        )
    }

    private fun applyReplacement(
        input: String,
        target: String,
        replacement: String,
        ruleName: String,
        appliedRules: MutableList<String>
    ): String {
        if (!input.contains(target)) return input
        appliedRules += ruleName
        return input.replace(target, replacement)
    }

    private fun normalizeConsonantContext(input: String, appliedRules: MutableList<String>): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val next = input.getOrNull(i + 1)
            when {
                ch == 's' && next == 'c' && input.getOrNull(i + 2) in FRONT_VOWELS -> {
                    sb.append('s')
                    appliedRules += "sc(+e/i/y)->s"
                    i += 2
                    continue
                }
                ch == 'c' && next in FRONT_VOWELS -> {
                    sb.append('s')
                    appliedRules += "c(+e/i/y)->s"
                }
                ch == 'c' -> {
                    sb.append('k')
                    appliedRules += "c->k"
                }
                ch == 'q' -> {
                    sb.append('k')
                    appliedRules += "q->k"
                }
                ch == 'x' -> {
                    sb.append("ks")
                    appliedRules += "x->ks"
                }
                ch == 'z' -> {
                    sb.append('s')
                    appliedRules += "z->s"
                }
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun normalizeVowels(input: String, appliedRules: MutableList<String>): String {
        var s = input
        // Keep 'ai' distinct (nait/night, rait/right) and 'au' for /aʊ/ (haus/house); only 'eople'->'ipl'
        s = applyReplacement(s, "eople", "ipl", "eople->ipl", appliedRules)
        if (s.length > 3 && s.endsWith("ie")) {
            s = s.dropLast(2) + "i"
            appliedRules += "final ie->i"
        }
        s = applyReplacement(s, "ea", "i", "ea->i", appliedRules)
        s = applyReplacement(s, "ee", "i", "ee->i", appliedRules)
        s = applyReplacement(s, "ie", "e", "ie->e", appliedRules)
        s = applyReplacement(s, "oo", "u", "oo->u", appliedRules)
        s = applyReplacement(s, "ou", "au", "ou->au", appliedRules)
        s = applyReplacement(s, "ow", "o", "ow->o", appliedRules)
        s = applyReplacement(s, "aw", "o", "aw->o", appliedRules)
        s = applyReplacement(s, "ay", "ei", "ay->ei", appliedRules)
        s = applyReplacement(s, "ey", "ei", "ey->ei", appliedRules)
        s = applyReplacement(s, "oy", "oi", "oy->oi", appliedRules)

        // Trailing silent -e (for words > 3 chars)
        if (s.length > 3 && s.endsWith("e") && s[s.length - 2] !in VOWELS) {
            s = s.dropLast(1)
            appliedRules += "drop silent final -e"
        }
        // Final -y acts as vowel 'i'
        if (s.length > 2 && s.endsWith("y")) {
            s = s.dropLast(1) + "i"
            appliedRules += "final y->i"
        }
        // Syllabic -al / -el at end after consonant (tebal -> tebl, table -> tabl)
        if (s.length > 4 && (s.endsWith("al") || s.endsWith("el")) && s[s.length - 3] !in VOWELS) {
            s = s.dropLast(2) + "l"
            appliedRules += "syllabic -al/-el->l"
        }
        return collapseRepeats(s)
    }

    private fun collapseConsonantRepeats(s: String): String {
        if (s.length <= 1) return s
        val sb = StringBuilder(s.length)
        var prev = '\u0000'
        for (ch in s) {
            if (ch in VOWELS || ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }

    private fun collapseRepeats(s: String): String {
        if (s.length <= 1) return s
        val sb = StringBuilder(s.length)
        var prev = '\u0000'
        for (ch in s) {
            if (ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }

    private fun buildConsonantSkeleton(stream: String, initialVowelAnchor: Char?): String {
        val sb = StringBuilder()
        if (initialVowelAnchor != null) {
            sb.append(initialVowelAnchor)
        }
        for (i in stream.indices) {
            val ch = stream[i]
            val isConsonant = ch !in VOWELS && !(ch == 'y' && i > 0)
            if (isConsonant) {
                sb.append(ch)
            }
        }
        return if (sb.isEmpty()) stream.take(1).uppercase() else sb.toString()
    }

    private fun buildFuzzySkeletons(
        skeleton: String,
        stream: String,
        rawLower: String
    ): Set<String> {
        val variants = linkedSetOf<String>()
        variants += skeleton

        // 1. Single consonant drop
        if (skeleton.length >= 3) {
            for (i in 1 until skeleton.length) {
                variants += skeleton.removeRange(i, i + 1)
            }
        }

        // 2. Phonetic consonant equivalences
        for ((from, to) in CONSONANT_SWAPS) {
            if (skeleton.contains(from)) {
                variants += skeleton.replace(from, to)
            }
        }

        // 3. Silent initial 'h' (e.g. honest -> onest, hour -> our)
        if (rawLower.startsWith("h") && rawLower.length > 2 && rawLower[1] in VOWELS) {
            val droppedH = rawLower.substring(1)
            variants += buildConsonantSkeleton(
                collapseRepeats(droppedH),
                mapVowelClass(droppedH.first())
            )
        }

        // 4. Palatal initial /ju:/ glide (u <-> y, e.g. usually -> yujuali) and su -> j
        if (rawLower.startsWith("u") && skeleton.startsWith("U")) {
            val yVariant = "y" + skeleton.substring(1)
            variants += yVariant
            if (yVariant.contains("s")) {
                variants += yVariant.replace("s", "j")
            }
        } else if (rawLower.startsWith("y") && skeleton.startsWith("y")) {
            val uVariant = "U" + skeleton.substring(1)
            variants += uVariant
            if (uVariant.contains("j")) {
                variants += uVariant.replace("j", "s")
            }
        }

        // 5. Intervocalic rounded glide (o/u/w <-> v) for cases like "eone" -> "even"
        if (rawLower.length >= 3) {
            for (i in 1 until rawLower.length - 1) {
                val c = rawLower[i]
                if ((c == 'o' || c == 'u' || c == 'w') && rawLower[i - 1] in VOWELS) {
                    val mutated = rawLower.substring(0, i) + "v" + rawLower.substring(i + 1)
                    val mutatedSkel = buildConsonantSkeleton(
                        collapseRepeats(mutated),
                        if (mutated.first() in VOWELS) mapVowelClass(mutated.first()) else null
                    )
                    variants += mutatedSkel
                }
            }
        }

        // 6. Trimmed stream without final vowel
        val trimmedStream = stream.trimEnd { it in VOWELS }
        if (trimmedStream.length >= 2) {
            variants += trimmedStream
        }

        // 7. Initial vowel flexibility (reduced unstressed initial vowels)
        if (skeleton.isNotEmpty() && skeleton[0] in UPPER_VOWELS) {
            when (skeleton[0]) {
                'A' -> {
                    variants += 'E' + skeleton.substring(1)
                    variants += 'O' + skeleton.substring(1)
                    variants += 'U' + skeleton.substring(1)
                }
                'E' -> {
                    variants += 'I' + skeleton.substring(1)
                    variants += 'A' + skeleton.substring(1)
                }
                'I' -> variants += 'E' + skeleton.substring(1)
                'O' -> {
                    variants += 'U' + skeleton.substring(1)
                    variants += 'A' + skeleton.substring(1)
                }
                'U' -> {
                    variants += 'O' + skeleton.substring(1)
                    variants += 'A' + skeleton.substring(1)
                }
            }
        }

        return variants
    }

    private fun mapVowelClass(ch: Char): Char = when (ch) {
        'a' -> 'A'
        'e' -> 'E'
        'i', 'y' -> 'I'
        'o' -> 'O'
        'u' -> 'U'
        else -> 'A'
    }

    private fun findFirstVowelClass(stream: String): Char? {
        for (i in stream.indices) {
            val ch = stream[i]
            if (ch in VOWELS || (ch == 'y' && i > 0)) {
                return mapVowelClass(ch)
            }
        }
        return null
    }

    fun computeSoundex(word: String): String {
        val clean = word.lowercase().filter { it in 'a'..'z' }
        if (clean.isEmpty()) return "0000"

        fun codeOf(c: Char): Char = when (c) {
            'b', 'f', 'p', 'v' -> '1'
            'c', 'g', 'j', 'k', 'q', 's', 'x', 'z' -> '2'
            'd', 't' -> '3'
            'l' -> '4'
            'm', 'n' -> '5'
            'r' -> '6'
            else -> '0'
        }

        val result = StringBuilder(4)
        result.append(clean.first().uppercaseChar())
        var lastCode = codeOf(clean.first())

        for (i in 1 until clean.length) {
            val c = clean[i]
            val code = codeOf(c)
            if (code != '0' && code != lastCode) {
                result.append(code)
                if (result.length == 4) break
            }
            if (c != 'h' && c != 'w') {
                lastCode = code
            }
        }

        while (result.length < 4) {
            result.append('0')
        }
        return result.toString()
    }

    companion object {
        private val VOWELS = setOf('a', 'e', 'i', 'o', 'u')
        private val FRONT_VOWELS = setOf('e', 'i', 'y')
        private val UPPER_VOWELS = setOf('A', 'E', 'I', 'O', 'U')
        private val COMPOUND_ONE_WORDS = setOf("someone", "anyone", "everyone")
        private val CONSONANT_SWAPS = listOf(
            'v' to 'w', 'w' to 'v',
            'g' to 'j', 'j' to 'g',
            'T' to 't', 'T' to 'd',
            't' to 'T', 'd' to 'T',
            'S' to 's', 's' to 'S',
            'C' to 'S', 'S' to 'C',
            'C' to 't', 't' to 'C',
            'n' to 'm', 'm' to 'n',
            'p' to 'b', 'b' to 'p',
            'k' to 'g', 'g' to 'k',
            'f' to 'v', 'v' to 'f'
        )
        private val EMPTY_SIGNATURE = PhoneticSignature(
            originalLower = "",
            phoneticStream = "",
            consonantSkeleton = "",
            initialVowelAnchor = null,
            stressedVowelClass = null,
            soundex = "0000",
            fuzzySkeletons = emptySet(),
            appliedRules = emptyList()
        )
    }
}
