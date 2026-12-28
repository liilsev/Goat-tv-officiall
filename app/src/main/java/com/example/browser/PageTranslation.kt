package com.example.browser

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.widget.Toast
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.TranslationsController
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap

/** On-device page translation; the page text is not sent to a server. */
internal object PageTranslation {
    private val languages = listOf("en", "fr", "ar", "es", "de", "it", "pt", "tr", "ru")
    private val detected = Collections.synchronizedMap(WeakHashMap<GeckoSession, String>())

    private val waiting = Collections.synchronizedMap(WeakHashMap<GeckoSession, (String?) -> Unit>())

    fun attach(session: GeckoSession) {
        session.setTranslationsSessionDelegate(
            object : TranslationsController.SessionTranslation.Delegate {
                override fun onTranslationStateChange(
                    session: GeckoSession,
                    translationState: TranslationsController.SessionTranslation.TranslationState?,
                ) {
                    translationState?.detectedLanguages?.docLangTag?.let { detected[session] = it.substringBefore('-') }
                    // The engine reports download and translation problems here, after translate() has returned.
                    translationState?.error?.let { waiting.remove(session)?.invoke(it) }
                    if (translationState?.hasVisibleChange == true) waiting.remove(session)?.invoke(null)
                }
            },
        )
    }

    private fun nameOf(tag: String): String =
        Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { tag }

    private fun pick(activity: Activity, title: String, options: List<String>, onPick: (Int) -> Unit) {
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setItems(options.toTypedArray()) { _, which -> onPick(which) }
            .show()
    }

    /** Google's copy of the page, translated on their servers. Works where the phone cannot. */
    private fun onlineUrl(url: String, target: String): String =
        "https://translate.google.com/translate?sl=auto&tl=$target&u=" + Uri.encode(url)

    private fun failed(activity: Activity, session: GeckoSession, url: String, target: String, reason: String) {
        if (activity.isFinishing) return
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Could not translate on this phone")
            .setMessage("$reason\n\nTranslate with Google instead? Google will see the page address.")
            .setPositiveButton("Use Google") { _, _ -> session.loadUri(onlineUrl(url, target)) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun offer(activity: Activity, session: GeckoSession, url: String) {
        val translation = session.sessionTranslation ?: return
        fun say(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        fun translate(from: String, to: String) {
            say("Translating… the first time downloads the language")
            waiting[session] = { error ->
                if (error != null) activity.runOnUiThread { failed(activity, session, url, to, "Reason: $error") }
            }
            translation.translate(from, to, null).accept(
                { },
                { problem ->
                    waiting.remove(session)
                    activity.runOnUiThread { failed(activity, session, url, to, "Reason: ${problem?.message ?: "unknown"}") }
                },
            )
        }

        fun onPhone(target: String) {
            val source = detected[session]
            if (source != null && source != target) {
                translate(source, target)
            } else {
                val others = languages.filter { it != target }
                pick(activity, "The page is written in", others.map(::nameOf)) { translate(others[it], target) }
            }
        }

        pick(activity, "Translate to", languages.map(::nameOf) + "Show original") { choice ->
            if (choice == languages.size) {
                translation.restoreOriginalPage()
                return@pick
            }
            val target = languages[choice]
            pick(activity, "How?", listOf("On this phone (private)", "With Google (online)")) { how ->
                if (how == 1) {
                    session.loadUri(onlineUrl(url, target))
                    return@pick
                }
                TranslationsController.RuntimeTranslation.isTranslationsEngineSupported().accept(
                    { supported ->
                        activity.runOnUiThread {
                            if (supported == true) onPhone(target)
                            else failed(activity, session, url, target, "This phone does not support it.")
                        }
                    },
                    { activity.runOnUiThread { onPhone(target) } },
                )
            }
        }
    }
}
