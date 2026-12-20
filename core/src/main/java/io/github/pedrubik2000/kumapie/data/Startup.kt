package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.update.Updater

enum class Gate { ONBOARDING, APP }

enum class RdGate(val mayFinish: Boolean) { NOT_ASKED(true), OK(true), UNCHECKED(true), MISSING(false), REJECTED(false), UNREACHABLE(false) }

object Startup {
    const val ONBOARDED = "onboarded"
    const val PROOF_ADDON = "http://10.0.2.2:8795/"
    const val RD_TRIES = 3

    fun gate(onboarded: Boolean): Gate = if (onboarded) Gate.APP else Gate.ONBOARDING

    fun onboarded(prefs: Map<String, *>): Boolean = prefs[ONBOARDED] == true

    fun onboard(prefs: android.content.SharedPreferences) =
        prefs.edit().putBoolean(ONBOARDED, true).remove(Onboarding.DONE).remove(Onboarding.COPIED).remove(Onboarding.HUB).remove("onb_code").apply()

    fun rdKey(token: String, addons: List<String>): String = token.ifEmpty {
        addons.firstNotNullOfOrNull { Regex("realdebrid=([^/|%]+)").find(it)?.groupValues?.get(1) }.orEmpty()
    }

    fun rdGate(proof: Boolean, key: String, check: String?, failed: Int, torrents: Boolean = false): RdGate = when {
        proof -> RdGate.NOT_ASKED
        key.isBlank() -> if (torrents) RdGate.NOT_ASKED else RdGate.MISSING
        check == null -> RdGate.UNREACHABLE
        check == "ok" -> RdGate.OK
        check == "rejected" -> RdGate.REJECTED
        failed + 1 >= RD_TRIES -> RdGate.UNCHECKED
        else -> RdGate.UNREACHABLE
    }

    fun proof(addons: List<String>) = addons.any { it.startsWith(PROOF_ADDON) }

    fun rdMissing(settings: Settings): Boolean = rdGate(proof(settings.addons),
        rdKey(settings.rdToken, settings.addons), null, 0, settings.torrents) == RdGate.MISSING

    suspend fun rdCheck(settings: Settings, failed: Int, check: suspend (String) -> String = { checkKey(KeyService.REAL_DEBRID, it) }): RdGate {
        val proof = proof(settings.addons)
        val key = rdKey(settings.rdToken, settings.addons)
        if (proof || key.isBlank()) return rdGate(proof, key, null, failed, settings.torrents)
        return rdGate(false, key, check(key), failed)
    }

    suspend fun jimakuRejected(settings: Settings, check: suspend (String) -> String = { checkKey(KeyService.JIMAKU, it) }): Boolean =
        !proof(settings.addons) && settings.jimakuKey.isNotBlank() && check(settings.jimakuKey) == "rejected"

    fun jimakuSay(): String = tr("%1\$s didn't accept this key. Copy it again from %2\$s.", KeyService.JIMAKU.label, KeyService.JIMAKU.where)

    fun rdSay(g: RdGate): String = when (g) {
        RdGate.MISSING -> tr("Real-Debrid key missing: no video will play. Get yours at real-debrid.com/apitoken.")
        RdGate.REJECTED -> tr("%1\$s didn't accept this key. Copy it again from %2\$s.", KeyService.REAL_DEBRID.label, KeyService.REAL_DEBRID.where)
        RdGate.UNREACHABLE -> tr("Couldn't reach Real-Debrid to check the key: is this device online? Next tries again; the 3rd time it goes on.")
        else -> ""
    }

    fun updates(repo: String, version: String, asset: String) {
        Updater.repo = repo
        Updater.version = version
        Updater.asset = asset
    }

    suspend fun update(debug: Boolean, newer: suspend () -> Updater.Release? = { Updater.newer() }): Updater.Release? =
        if (debug) null else runCatching { newer() }.getOrNull()
}
