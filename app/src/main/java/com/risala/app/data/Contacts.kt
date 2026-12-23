package com.risala.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.util.LruCache
import com.risala.app.core.Norm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Person(val key: String, val name: String, val number: String, val photo: String?)

/** Names and pictures from the phone's contacts, read once and kept in memory. */
class Contacts private constructor(private val ctx: Context, private val scope: CoroutineScope) {
    private val _all = MutableStateFlow<Map<String, Person>>(emptyMap())
    val all: StateFlow<Map<String, Person>> = _all
    private val pics = LruCache<String, Bitmap>(120)
    private var watching = false
    var onChange: (suspend () -> Unit)? = null

    val allowed get() = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun load(): Unit = withContext(Dispatchers.IO) {
        if (!allowed) return@withContext
        val m = LinkedHashMap<String, Person>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI),
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val num = c.getString(0) ?: continue
                    val k = Norm.phoneKey(num)
                    if (k.length < 3 || k in m) continue
                    m[k] = Person(k, c.getString(1) ?: num, num, c.getString(2))
                }
            }
        }
        _all.value = m
        if (!watching) {
            watching = true
            ctx.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(self: Boolean) { scope.launch { pics.evictAll(); load(); this@Contacts.onChange?.invoke() } }
            })
        }
    }

    fun find(address: String): Person? = _all.value[Norm.phoneKey(address)]

    fun search(q: String, limit: Int = 30): List<Person> {
        val t = Norm.text(q).trim()
        if (t.isEmpty()) return emptyList()
        val d = t.filter { it.isDigit() }
        return _all.value.values.asSequence()
            .filter { p -> Norm.text(p.name).let { it.startsWith(t) || " $t" in it } || (d.length >= 3 && d in Norm.text(p.number).filter { c -> c.isDigit() }) }
            .take(limit).toList()
    }

    fun cached(photo: String): Bitmap? = pics.get(photo)
    suspend fun picture(photo: String): Bitmap? = pics.get(photo) ?: withContext(Dispatchers.IO) {
        runCatching { ctx.contentResolver.openInputStream(Uri.parse(photo))?.use { BitmapFactory.decodeStream(it) } }.getOrNull()?.also { pics.put(photo, it) }
    }

    companion object {
        @Volatile private var inst: Contacts? = null
        fun get(ctx: Context, scope: CoroutineScope): Contacts = inst ?: synchronized(this) { inst ?: Contacts(ctx.applicationContext, scope).also { inst = it } }
    }
}
