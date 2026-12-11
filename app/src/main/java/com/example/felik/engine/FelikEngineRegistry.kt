package com.example.felik.engine

import android.content.Context
import java.io.File

/**
 * Shared process-local holder so both the Felik app UI and [com.example.felik.ime.FelikInputMethodService]
 * operate against the same offline [CorrectionEngine] and persistent [LocalPersonalizer].
 */
object FelikEngineRegistry {
    @Volatile
    private var sharedEngine: CorrectionEngine? = null

    fun getEngine(context: Context): CorrectionEngine {
        sharedEngine?.let { return it }
        synchronized(this) {
            sharedEngine?.let { return it }
            val appCtx = context.applicationContext
            val storageFile = File(appCtx.filesDir, "felik_personalization.json")
            val personalizer = LocalPersonalizer(FilePersonalizationStorage(storageFile))
            val engine = CorrectionEngine(personalizer = personalizer)
            sharedEngine = engine
            return engine
        }
    }
}
