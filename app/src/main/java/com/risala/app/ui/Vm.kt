package com.risala.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.cachedIn
import com.risala.app.data.CleanKind
import com.risala.app.data.Conv
import com.risala.app.data.Find
import com.risala.app.data.Msg
import com.risala.app.data.Store
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

enum class Tab { CHATS, SERVICES, CODES, ADS, PRIVATE }

/** A page opened over the tabs. [list] pages take the list's place on wide screens; the others open beside it. */
data class Page(val kind: Kind, val id: Long = 0, val a: String = "", val b: String = "") {
    enum class Kind(val list: Boolean) { THREAD(false), NEW(false), SEARCH(true), CLEAN(true), CLEAN_LIST(false), SETTINGS(true), GUIDE(false), GUIDE_PRIVATE(false), PRIVACY(false), BLOCKED(false), PRIVATE_THREAD(false) }
}

class AppVm(app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)
    var tab by mutableStateOf(Tab.CHATS)
    val stack = mutableStateListOf<Page>()
    /** The app lock and the private chats are open until the app leaves the screen. */
    var appOpen by mutableStateOf(false)
    var privateOpen by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    /** False when another app has become the phone's messaging app. */
    var isDefault by mutableStateOf(true)
    fun resumed() { isDefault = store.isDefault; if (store.prefs.now.onboarded) resync() }

    fun open(p: Page, wide: Boolean = false) {
        // Beside a list, a new page takes the place of the one shown there.
        if (wide && !p.kind.list && stack.lastOrNull()?.kind?.list == false && (p.kind == Page.Kind.THREAD || p.kind == Page.Kind.NEW || p.kind == Page.Kind.PRIVATE_THREAD)) stack.removeAt(stack.lastIndex)
        if (stack.lastOrNull() != p) stack.add(p)
    }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun pick(t: Tab) { if (tab == Tab.PRIVATE && t != Tab.PRIVATE) lockPrivate(); tab = t; stack.clear() }
    fun lockPrivate() { privateOpen = false; store.vault.lock(); stack.removeAll { it.kind == Page.Kind.PRIVATE_THREAD } }

    private fun <T : Any> pages(size: Int = 40, holes: Boolean = false, src: () -> PagingSource<Int, T>): Flow<PagingData<T>> =
        Pager(PagingConfig(pageSize = size, prefetchDistance = size, initialLoadSize = size * 2, enablePlaceholders = holes, jumpThreshold = if (holes) size * 4 else Int.MIN_VALUE), pagingSourceFactory = src).flow.cachedIn(viewModelScope)

    /** 0 all, 1 unread, 2 not in the contacts */
    val chatFilter = MutableStateFlow(0)
    @OptIn(ExperimentalCoroutinesApi::class)
    val chats: Flow<PagingData<Conv>> = chatFilter.flatMapLatest { f -> pages { when (f) { 1 -> store.dao.convsUnread(0); 2 -> store.dao.convsUnknown(0); else -> store.dao.convs(0) } } }.cachedIn(viewModelScope)
    val services: Flow<PagingData<Conv>> = pages { store.dao.convs(1) }
    private val opened = System.currentTimeMillis()
    val codes: Flow<PagingData<Msg>> = pages { store.dao.codesNow(opened - Store.DAY) }
    val ads: Flow<PagingData<Msg>> = pages { store.dao.adsNow(opened - 7 * Store.DAY) }
    val bad: Flow<PagingData<Msg>> by lazy { pages { store.dao.bad() } }

    private val threads = LinkedHashMap<Long, Flow<PagingData<Msg>>>()
    fun thread(id: Long): Flow<PagingData<Msg>> = threads.getOrPut(id) {
        if (threads.size > 6) threads.remove(threads.keys.first())
        pages(60, holes = true) { store.dao.thread(id) }
    }

    val find = MutableStateFlow(Find())
    @OptIn(ExperimentalCoroutinesApi::class)
    val found: Flow<PagingData<Msg>> = find.flatMapLatest { f -> pages { store.search(if (f.empty) f.copy(cats = emptyList()) else f) } }.cachedIn(viewModelScope)

    /** One clean-up list; [before] is fixed when it opens, so nothing joins it while the user chooses. */
    inner class Cleaning(val kind: CleanKind) {
        val before = store.cleanBefore(kind)
        val rows: Flow<PagingData<Msg>> = pages(50) { store.cleanList(kind, before) }
        var all by mutableStateOf(true)
        val except = mutableStateListOf<Long>()
    }
    private var cleaning: Cleaning? = null
    fun cleaning(k: CleanKind): Cleaning = cleaning?.takeIf { it.kind == k } ?: Cleaning(k).also { cleaning = it }
    fun endCleaning() { cleaning = null }

    init { viewModelScope.launch { if (store.prefs.now.onboarded) { store.sync(); store.autoClean() } } }
    fun resync() { viewModelScope.launch { store.sync() } }
}
