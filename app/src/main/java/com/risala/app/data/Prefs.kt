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
    val codesAuto: Boolean = true,
    val codesHours: Int = 24,
    val adsAuto: Boolean = true,
    val adsDays: Int = 7,
    /** Lock screen: 0 name only, 1 name and text, 2 nothing */
    val lockScreen: Int = 0,
    val appLock: Boolean = false,
    val noShots: Boolean = false,
    val privateOn: Boolean = false,
    val sub: Int = -1,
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
        p.getBoolean("photos", d.photos), p.getBoolean("codesAuto", d.codesAuto), p.getInt("codesHours", d.codesHours), p.getBoolean("adsAuto", d.adsAuto),
        p.getInt("adsDays", d.adsDays), p.getInt("lockScreen", d.lockScreen), p.getBoolean("appLock", d.appLock), p.getBoolean("noShots", d.noShots),
        p.getBoolean("privateOn", d.privateOn), p.getInt("sub", d.sub),
    ) }

    fun set(f: (Settings) -> Settings) {
        val n = f(_s.value)
        p.edit().putBoolean("onboarded", n.onboarded).putInt("language", n.language).putInt("dates", n.dates).putInt("theme", n.theme)
            .putBoolean("photos", n.photos).putBoolean("codesAuto", n.codesAuto).putInt("codesHours", n.codesHours).putBoolean("adsAuto", n.adsAuto)
            .putInt("adsDays", n.adsDays).putInt("lockScreen", n.lockScreen).putBoolean("appLock", n.appLock).putBoolean("noShots", n.noShots)
            .putBoolean("privateOn", n.privateOn).putInt("sub", n.sub).apply()
        _s.value = n
    }

    /** True once every message on the phone has been copied into the index. */
    var indexed: Boolean get() = p.getBoolean("indexed", false); set(v) = p.edit().putBoolean("indexed", v).apply()

    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
