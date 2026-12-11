package com.example.felik.engine

import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executor

/**
 * Offline persistence contract for [LocalPersonalizer].
 */
interface PersonalizationStorage {
    fun loadJson(): String?
    fun saveJson(json: String)
    fun clear()
}

/**
 * In-memory storage for deterministic offline unit tests.
 */
class InMemoryPersonalizationStorage : PersonalizationStorage {
    private var payload: String? = null
    override fun loadJson(): String? = payload
    override fun saveJson(json: String) {
        payload = json
    }
    override fun clear() {
        payload = null
    }
}

/**
 * File-backed storage in app-private filesDir so IME and app share learned preferences offline.
 * When [executor] is provided, writes are dispatched off the calling (IME main) thread.
 */
class FilePersonalizationStorage(
    private val file: File,
    private val executor: Executor? = null
) : PersonalizationStorage {

    private val writeLock = Any()

    override fun loadJson(): String? = synchronized(writeLock) {
        try {
            if (file.exists()) file.readText(Charsets.UTF_8) else null
        } catch (_: Exception) {
            null
        }
    }

    override fun saveJson(json: String) {
        val task = Runnable {
            synchronized(writeLock) {
                try {
                    file.parentFile?.mkdirs()
                    file.writeText(json, Charsets.UTF_8)
                } catch (_: Exception) {
                    // Best-effort offline write; never crash IME keystrokes
                }
            }
        }
        if (executor != null) {
            try {
                executor.execute(task)
            } catch (_: Exception) {
                // Ignore if shutting down
            }
        } else {
            task.run()
        }
    }

    override fun clear() {
        val task = Runnable {
            synchronized(writeLock) {
                try {
                    if (file.exists()) file.delete()
                } catch (_: Exception) {
                }
            }
        }
        if (executor != null) {
            try {
                executor.execute(task)
            } catch (_: Exception) {
            }
        } else {
            task.run()
        }
    }
}

data class PersonalizationSnapshot(
    val customWords: Set<String>,
    val rejectedMappings: Map<String, Int>,
    val preferredMappings: Map<String, String>,
    val personalBigramsCount: Int,
    val totalAcceptedCorrections: Int
)

/**
 * Stage 4: Completely offline local learning & personalization.
 *
 * Learns from user keyboard behavior without sending any data off-device:
 * - Accepted suggestions / typed words increase personal frequency prior.
 * - Undone auto-corrections (e.g., Backspace immediately after auto-correct) suppress that
 *   correction after repeated rejections and protect the user's intended spelling.
 * - Explicitly kept or repeated custom words are added to the personal protected dictionary.
 * - Frequent consecutive word pairs build personal bigram context boosts.
 */
class LocalPersonalizer(
    private val storage: PersonalizationStorage = InMemoryPersonalizationStorage()
) {
    private val customWords = linkedSetOf<String>()
    private val wordUsageCounts = linkedMapOf<String, Int>()
    private val rejectedCorrections = linkedMapOf<String, Int>() // "rawLower->correctedLower" -> count
    private val preferredMappings = linkedMapOf<String, MutableMap<String, Int>>() // rawLower -> (target -> count)
    private val personalBigrams = linkedMapOf<String, MutableMap<String, Int>>() // prevLower -> (nextLower -> count)
    private var totalAcceptedCorrections = 0

    init {
        loadFromStorage()
    }

    @Synchronized
    fun isCustomProtectedWord(wordLower: String): Boolean = wordLower in customWords

    @Synchronized
    fun isCorrectionSuppressed(rawLower: String, candidateLower: String): Boolean {
        val key = "$rawLower->$candidateLower"
        return (rejectedCorrections[key] ?: 0) >= 2
    }

    @Synchronized
    fun candidatePersonalBoost(
        rawLower: String,
        candidateLower: String,
        previousWordLower: String?
    ): Double {
        var boost = 0.0

        // Preferred mapping learned from user selecting a suggestion chip
        val mappingCount = preferredMappings[rawLower]?.get(candidateLower) ?: 0
        if (mappingCount >= 1) {
            boost += (0.08 * mappingCount).coerceAtMost(0.22)
        }

        // General personal word frequency boost
        val usage = wordUsageCounts[candidateLower] ?: 0
        if (usage >= 2) {
            boost += (0.015 * (usage - 1)).coerceAtMost(0.08)
        }

        // Personal bigram boost from user's own typing history
        if (!previousWordLower.isNullOrEmpty()) {
            val bigramCount = personalBigrams[previousWordLower]?.get(candidateLower) ?: 0
            if (bigramCount >= 1) {
                boost += (0.05 * bigramCount).coerceAtMost(0.14)
            }
        }

        return boost.coerceIn(0.0, 0.30)
    }

    @Synchronized
    fun recordCommittedWord(word: String, previousWord: String? = null) {
        val clean = word.lowercase().filter { it in 'a'..'z' || it == '\'' }
        if (clean.length < 2) return
        val nextCount = (wordUsageCounts[clean] ?: 0) + 1
        wordUsageCounts[clean] = nextCount

        if (!previousWord.isNullOrBlank()) {
            val prevClean = previousWord.lowercase().filter { it in 'a'..'z' || it == '\'' }
            if (prevClean.length >= 2 || prevClean == "a" || prevClean == "i") {
                val map = personalBigrams.getOrPut(prevClean) { linkedMapOf() }
                map[clean] = (map[clean] ?: 0) + 1
            }
        }
        persist()
    }

    @Synchronized
    fun addCustomWord(word: String) {
        val clean = word.lowercase().filter { it in 'a'..'z' || it == '\'' }
        if (clean.length < 2) return
        customWords.add(clean)
        wordUsageCounts[clean] = (wordUsageCounts[clean] ?: 0) + 1
        persist()
    }

    @Synchronized
    fun recordCorrectionAccepted(rawToken: String, chosenWord: String, previousWord: String? = null) {
        val rawLower = rawToken.lowercase().filter { it in 'a'..'z' }
        val chosenLower = chosenWord.lowercase().filter { it in 'a'..'z' }
        if (rawLower.isEmpty() || chosenLower.isEmpty()) return

        val map = preferredMappings.getOrPut(rawLower) { linkedMapOf() }
        map[chosenLower] = (map[chosenLower] ?: 0) + 1
        totalAcceptedCorrections++
        recordCommittedWord(chosenLower, previousWord)
    }

    @Synchronized
    fun recordCorrectionRejected(rawToken: String, autoCorrectedWord: String) {
        val rawLower = rawToken.lowercase().filter { it in 'a'..'z' }
        val corrLower = autoCorrectedWord.lowercase().filter { it in 'a'..'z' }
        if (rawLower.isEmpty() || corrLower.isEmpty()) return

        val key = "$rawLower->$corrLower"
        val newRejectCount = (rejectedCorrections[key] ?: 0) + 1
        rejectedCorrections[key] = newRejectCount

        // If user rejects auto-correction on this spelling twice, learn it as intentional custom word
        if (newRejectCount >= 2) {
            customWords.add(rawLower)
        }
        persist()
    }

    @Synchronized
    fun snapshot(): PersonalizationSnapshot {
        val topMappings = preferredMappings.mapValuesNotNull { (_, targets) ->
            targets.maxByOrNull { it.value }?.key
        }
        return PersonalizationSnapshot(
            customWords = customWords.toSet(),
            rejectedMappings = rejectedCorrections.toMap(),
            preferredMappings = topMappings,
            personalBigramsCount = personalBigrams.values.sumOf { it.size },
            totalAcceptedCorrections = totalAcceptedCorrections
        )
    }

    @Synchronized
    fun clearAll() {
        customWords.clear()
        wordUsageCounts.clear()
        rejectedCorrections.clear()
        preferredMappings.clear()
        personalBigrams.clear()
        totalAcceptedCorrections = 0
        storage.clear()
    }

    private inline fun <K, V, R : Any> Map<K, V>.mapValuesNotNull(transform: (Map.Entry<K, V>) -> R?): Map<K, R> {
        val out = linkedMapOf<K, R>()
        for (entry in this) {
            val v = transform(entry)
            if (v != null) out[entry.key] = v
        }
        return out
    }

    private fun persist() {
        val root = JSONObject()
        root.put("totalAccepted", totalAcceptedCorrections)

        val customArr = org.json.JSONArray()
        customWords.forEach { customArr.put(it) }
        root.put("customWords", customArr)

        val usageObj = JSONObject()
        wordUsageCounts.forEach { (k, v) -> usageObj.put(k, v) }
        root.put("usageCounts", usageObj)

        val rejObj = JSONObject()
        rejectedCorrections.forEach { (k, v) -> rejObj.put(k, v) }
        root.put("rejected", rejObj)

        val prefObj = JSONObject()
        preferredMappings.forEach { (raw, targets) ->
            val tObj = JSONObject()
            targets.forEach { (t, c) -> tObj.put(t, c) }
            prefObj.put(raw, tObj)
        }
        root.put("preferred", prefObj)

        val bgObj = JSONObject()
        personalBigrams.forEach { (prev, nexts) ->
            val nObj = JSONObject()
            nexts.forEach { (n, c) -> nObj.put(n, c) }
            bgObj.put(prev, nObj)
        }
        root.put("bigrams", bgObj)

        storage.saveJson(root.toString())
    }

    private fun loadFromStorage() {
        val rawJson = storage.loadJson() ?: return
        try {
            val root = JSONObject(rawJson)
            totalAcceptedCorrections = root.optInt("totalAccepted", 0)

            root.optJSONArray("customWords")?.let { arr ->
                for (i in 0 until arr.length()) {
                    customWords.add(arr.optString(i))
                }
            }
            root.optJSONObject("usageCounts")?.let { obj ->
                obj.keys().forEach { k -> wordUsageCounts[k] = obj.optInt(k, 1) }
            }
            root.optJSONObject("rejected")?.let { obj ->
                obj.keys().forEach { k -> rejectedCorrections[k] = obj.optInt(k, 1) }
            }
            root.optJSONObject("preferred")?.let { obj ->
                obj.keys().forEach { raw ->
                    val tObj = obj.optJSONObject(raw) ?: return@forEach
                    val map = linkedMapOf<String, Int>()
                    tObj.keys().forEach { t -> map[t] = tObj.optInt(t, 1) }
                    preferredMappings[raw] = map
                }
            }
            root.optJSONObject("bigrams")?.let { obj ->
                obj.keys().forEach { prev ->
                    val nObj = obj.optJSONObject(prev) ?: return@forEach
                    val map = linkedMapOf<String, Int>()
                    nObj.keys().forEach { n -> map[n] = nObj.optInt(n, 1) }
                    personalBigrams[prev] = map
                }
            }
        } catch (_: Exception) {
            // Corrupted file fallback: start fresh without crashing
        }
    }
}
