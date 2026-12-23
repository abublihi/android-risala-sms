package com.risala.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.risala.app.sms.Notifier
import com.risala.app.sms.Sender
import com.risala.app.ui.AppVm
import com.risala.app.ui.Page
import com.risala.app.ui.RisalaApp
import com.risala.app.ui.Tab
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val vm: AppVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        lifecycleScope.launch { vm.store.prefs.s.collect { s -> if (s.noShots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } }
        Notifier.channels(vm.store)
        vm.store.launch { Sender.sendDue(vm.store) }
        setContent { RisalaApp(vm) }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    override fun onResume() { super.onResume(); vm.resumed() }

    override fun onStop() {
        super.onStop()
        // Turning or folding the phone is not leaving it.
        if (!isChangingConfigurations) { vm.appOpen = false; if (vm.privateOpen) vm.lockPrivate() }
    }

    private fun handle(i: Intent?) {
        when (i?.action) {
            "com.risala.app.OPEN" -> {
                val p = i.data?.pathSegments ?: return
                if (p.firstOrNull() == "codes") vm.pick(Tab.CODES)
                else { vm.stack.clear(); vm.open(Page(Page.Kind.THREAD, p.getOrNull(1)?.toLongOrNull() ?: return, i.getStringExtra("address") ?: "")) }
            }
            Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> {
                val to = i.data?.schemeSpecificPart?.substringBefore('?')?.let(Uri::decode).orEmpty()
                val body = i.getStringExtra("sms_body") ?: i.getStringExtra(Intent.EXTRA_TEXT) ?: i.data?.schemeSpecificPart?.substringAfter("body=", "")?.substringBefore('&')?.let(Uri::decode).orEmpty()
                vm.stack.clear(); vm.open(Page(Page.Kind.NEW, a = to, b = body))
            }
            Intent.ACTION_SEND -> if (i.type == "text/plain") { vm.stack.clear(); vm.open(Page(Page.Kind.NEW, b = i.getStringExtra(Intent.EXTRA_TEXT).orEmpty())) }
        }
    }
}
