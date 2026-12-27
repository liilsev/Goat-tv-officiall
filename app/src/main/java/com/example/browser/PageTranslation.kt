package com.example.browser

import android.app.Activity
import android.app.AlertDialog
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

    fun attach(session: GeckoSession) {
        session.setTranslationsSessionDelegate(
            object : TranslationsController.SessionTranslation.Delegate {
                override fun onTranslationStateChange(
                    session: GeckoSession,
                    translationState: TranslationsController.SessionTranslation.TranslationState?,
                ) {
                    translationState?.detectedLanguages?.docLangTag?.let { detected[session] = it.substringBefore('-') }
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

    fun offer(activity: Activity, session: GeckoSession) {
        val translation = session.sessionTranslation ?: return
        fun say(message: String) = Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
        fun translate(from: String, to: String) {
            say("Translating… the first time downloads the language")
            translation.translate(from, to, null).accept(
                { },
                { activity.runOnUiThread { say("This language could not be translated") } },
            )
        }
        pick(activity, "Translate to", languages.map(::nameOf) + "Show original") { choice ->
            if (choice == languages.size) {
                translation.restoreOriginalPage()
                return@pick
            }
            val target = languages[choice]
            val source = detected[session]
            if (source != null && source != target) {
                translate(source, target)
            } else {
                val others = languages.filter { it != target }
                pick(activity, "The page is written in", others.map(::nameOf)) { translate(others[it], target) }
            }
        }
    }
}
