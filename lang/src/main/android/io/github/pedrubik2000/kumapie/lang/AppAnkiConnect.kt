package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Lang
import java.io.File

fun AppAnkiConnect(context: Context, added: (Long, Map<String, String>) -> Unit = { _, _ -> }, browse: (Long) -> Unit = {}) = AnkiConnect(object : AnkiConnect.Store {
    private val srs get() = Cards.get(context).srs
    private fun search(nids: List<Long>?) = nids?.let { "nid:${it.joinToString(",")}" } ?: "deck:${Lang.JAPANESE.deck}"
    override fun notes(nids: List<Long>?) = srs.notes(SrsCards.PKG, search(nids)).map { AnkiConnect.Note(it.id, it.fields, it.tags) }
    override fun cards(nids: List<Long>?) = srs.cards(SrsCards.PKG, search(nids)).map { AnkiConnect.Card(it.id, it.noteId, it.stability, it.due, it.reps, it.lapses) }
    override fun existing(f: Map<String, String>) = srs.existing(Lang.JAPANESE, f)
    override fun mine(f: Map<String, String>, tags: String) = srs.mine(Lang.JAPANESE, f, tags)
    override fun update(nid: Long, f: Map<String, String>) = srs.update(nid, f, null)
    override fun addMedia(file: File, name: String) = srs.addMedia(SrsCards.PKG, file, name)
    override fun mediaNames() = CardMedia.dir(context).list().orEmpty().toList()
    override val tmp: File get() = context.cacheDir
    override fun plain(html: String) = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
}, added, browse)
