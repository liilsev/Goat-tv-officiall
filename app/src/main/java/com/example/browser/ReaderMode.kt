package com.example.browser

import android.util.Log
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import java.util.Collections
import java.util.WeakHashMap

/** Talks to the built-in page script that draws reader mode. */
internal object ReaderMode {
    private const val ID = "page-tools@goatbrowser.app"
    private const val APP = "goat_reader"
    private var extension: WebExtension? = null
    private val ports = Collections.synchronizedMap(WeakHashMap<GeckoSession, WebExtension.Port>())
    private val waiting = mutableListOf<GeckoSession>()

    fun install(runtime: GeckoRuntime) {
        runtime.webExtensionController
            .ensureBuiltIn("resource://android/assets/page_tools/", ID)
            .accept(
                { installed ->
                    extension = installed
                    waiting.forEach { attach(it) }
                    waiting.clear()
                },
                { error -> Log.w("ReaderMode", "Reader mode could not be installed", error) },
            )
    }

    /** Call for every tab, before it loads a page. */
    fun attach(session: GeckoSession) {
        val installed = extension
        if (installed == null) {
            waiting += session
            return
        }
        session.webExtensionController.setMessageDelegate(
            installed,
            object : WebExtension.MessageDelegate {
                override fun onConnect(port: WebExtension.Port) {
                    ports[session] = port
                    port.setDelegate(object : WebExtension.PortDelegate {
                        override fun onDisconnect(port: WebExtension.Port) {
                            if (ports[session] === port) ports.remove(session)
                        }
                    })
                }
            },
            APP,
        )
    }

    /** False when the page has no reader script, such as the home or an error page. */
    fun toggle(session: GeckoSession): Boolean {
        val port = ports[session] ?: return false
        return runCatching { port.postMessage(JSONObject().put("type", "toggle")) }.isSuccess
    }
}
