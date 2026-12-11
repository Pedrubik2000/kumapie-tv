package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import androidx.compose.runtime.snapshotFlow
import io.github.pedrubik2000.kumapie.desktop.Japanese
import kotlinx.coroutines.flow.Flow

@Suppress("UNUSED_PARAMETER")
internal fun downloadJapaneseModel(context: Context, name: String) = Japanese.fetchInBackground()

@Suppress("UNUSED_PARAMETER")
internal fun japaneseModelState(context: Context, name: String): Flow<String?> = snapshotFlow { Japanese.status }
