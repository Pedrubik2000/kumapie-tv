package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Settings

class LangKit private constructor(context: Context, settings: Settings) {
    val yomitan: YomitanDictionaries = YomitanDictionaries.get(context)
    val languages = Languages(context, settings, yomitan)
    val miner by lazy { Miner(context, languages) { settings.server } }

    companion object {
        @Volatile private var kit: LangKit? = null

        fun get(context: Context, settings: Settings): LangKit =
            kit ?: synchronized(this) { kit ?: LangKit(context.applicationContext, settings).also { kit = it } }
    }
}
