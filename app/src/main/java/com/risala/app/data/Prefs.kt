package com.risala.app.data

import android.content.Context
import android.content.SharedPreferences
import com.risala.app.core.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class Settings(
    val onboarded: Boolean = false,
    /** 0 the phone's language, 1 Arabic, 2 English */
    val language: Int = 0,
    /** 0 Hijri with Gregorian, 1 Hijri, 2 Gregorian */
    val dates: Int = 1,
    /** 0 as the phone, 1 light, 2 dark */
    val theme: Int = 0,
    val photos: Boolean = true,
    /** Automatic deletion is off until the user turns it on, and never reaches back before that moment. */
    val codesAuto: Boolean = false,
    val codesHours: Int = 24,
    val adsAuto: Boolean = false,
    val adsDays: Int = 7,
    /** Lock screen: 0 name only, 1 name and text, 2 nothing */
    val lockScreen: Int = 0,
    val appLock: Boolean = false,
    val noShots: Boolean = false,
    val privateOn: Boolean = false,
    val sub: Int = -1,
    val codesSince: Long = 0,
    val adsSince: Long = 0,
) {
    val arabic get() = when (language) { 1 -> true; 2 -> false; else -> Locale.getDefault().language == "ar" }
    val lang get() = Lang(arabic, dates != 2, dates == 0)
}

/** Settings, readable at once from anywhere (a message can arrive with no screen open). */
class Prefs private constructor(ctx: Context) {
    val p: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(read())
    val s: StateFlow<Settings> = _s
    val now get() = _s.value

    private fun read(): Settings { val d = Settings(); return Settings(
        p.getBoolean("onboarded", d.onboarded), p.getInt("language", d.language), p.getInt("dates", d.dates), p.getInt("theme", d.theme),
        p.getBoolean("photos", d.photos), p.getBoolean("codesDelete", d.codesAuto), p.getInt("codesHours", d.codesHours), p.getBoolean("adsDelete", d.adsAuto),
        p.getInt("adsDays", d.adsDays), p.getInt("lockScreen", d.lockScreen), p.getBoolean("appLock", d.appLock), p.getBoolean("noShots", d.noShots),
        p.getBoolean("privateOn", d.privateOn), p.getInt("sub", d.sub), p.getLong("codesSince", 0), p.getLong("adsSince", 0),
    ) }

    fun set(f: (Settings) -> Settings) {
        val old = _s.value; val now = System.currentTimeMillis()
        val n = f(old).let { it.copy(codesSince = if (it.codesAuto && !old.codesAuto) now else it.codesSince, adsSince = if (it.adsAuto && !old.adsAuto) now else it.adsSince) }
        p.edit().putBoolean("onboarded", n.onboarded).putInt("language", n.language).putInt("dates", n.dates).putInt("theme", n.theme)
            .putBoolean("photos", n.photos).putBoolean("codesDelete", n.codesAuto).putInt("codesHours", n.codesHours).putBoolean("adsDelete", n.adsAuto)
            .putInt("adsDays", n.adsDays).putInt("lockScreen", n.lockScreen).putBoolean("appLock", n.appLock).putBoolean("noShots", n.noShots)
            .putBoolean("privateOn", n.privateOn).putInt("sub", n.sub).putLong("codesSince", n.codesSince).putLong("adsSince", n.adsSince).apply()
        _s.value = n
    }

    /** Which sorting rules the messages in the index went through. */
    var sorting: Int get() = p.getInt("sorting", 1); set(v) = p.edit().putInt("sorting", v).apply()
    /** Which shape the list rows were last built in; an older one is built again. */
    var rows: Int get() = p.getInt("rows", 1); set(v) = p.edit().putInt("rows", v).apply()
    /** True once every message on the phone has been copied into the index. */
    var indexed: Boolean get() = p.getBoolean("indexed", false); set(v) = p.edit().putBoolean("indexed", v).apply()

    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
