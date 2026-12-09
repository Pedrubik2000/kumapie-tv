package io.github.pedrubik2000.kumapie.mobile

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import io.github.pedrubik2000.hachidori.Hachidori
import io.github.pedrubik2000.hachidori.HachidoriStoreProvider
import io.github.pedrubik2000.hachidori.LocalBackend
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object HachidoriMode {
    private const val RELEASE = "https://github.com/Pedrubik2000/hachidori/releases/download/android-0.5.2/hachidori-android-0.5.2.zip"
    private const val RELEASE_SHA = "feab1db1d566d6529967366f74c691f14f96cc7d1c73a27ab73c4123703eae4a"

    fun of(context: Context): Hachidori = Hachidori.get(context).also {
        if (it.backend == null) it.backend = LocalBackend.get(context, YomitanDictionaries.get(context).base)
    }

    fun on(context: Context): Boolean = Hachidori.get(context).let { it.enabled && it.extensions.current() != null }

    suspend fun install(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { of(context).extensions.let { if (it.current() == null) it.installFromUrl(RELEASE, RELEASE_SHA) }; Unit }
    }

    fun show(activity: Activity, segments: List<String>, seg: Int, word: androidx.compose.ui.geometry.Rect): Boolean {
        val sentence = segments.joinToString("")
        val offset = segments.take(seg).sumOf { it.length }
        if (offset !in sentence.indices || !attach(activity)) return false
        return of(activity).showPopup(sentence, offset, android.graphics.Rect(word.left.toInt(), word.top.toInt(), word.right.toInt(), word.bottom.toInt()), true)
    }

    fun attach(activity: Activity): Boolean =
        on(activity) && of(activity).attach(activity, activity.findViewById<ViewGroup>(android.R.id.content))
}

class HachidoriStore : HachidoriStoreProvider() {
    init { YomitanDictionaries.listLock = io.github.pedrubik2000.hachidori.DictionaryListLock }
    override val allowedCertificates = setOf("1ab292450fd9b9d6788c4315ff84f6ab6e17725dac069b06ebcd10f616d937c7")
}
