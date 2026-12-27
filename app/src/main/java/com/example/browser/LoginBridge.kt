package com.example.browser

import android.content.Context
import com.example.data.PasswordStore
import com.example.data.SavedLogin
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult

/** Gives the engine the saved passwords and takes new ones from it. */
internal class LoginBridge(context: Context) : Autocomplete.StorageDelegate {
    private val store = PasswordStore(context)

    private fun SavedLogin.entry(): Autocomplete.LoginEntry = Autocomplete.LoginEntry.Builder()
        .guid(guid)
        .origin(origin)
        .formActionOrigin(formActionOrigin)
        .httpRealm(httpRealm)
        .username(username)
        .password(password)
        .build()

    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
        val matching = store.all().filter { login ->
            val host = android.net.Uri.parse(login.origin).host.orEmpty()
            host == domain || host.endsWith(".$domain")
        }
        return GeckoResult.fromValue(matching.map { it.entry() }.toTypedArray())
    }

    override fun onLoginFetch(): GeckoResult<Array<Autocomplete.LoginEntry>> =
        GeckoResult.fromValue(store.all().map { it.entry() }.toTypedArray())

    override fun onLoginSave(login: Autocomplete.LoginEntry) {
        store.save(
            SavedLogin(
                guid = login.guid.orEmpty(),
                origin = login.origin,
                formActionOrigin = login.formActionOrigin,
                httpRealm = login.httpRealm,
                username = login.username,
                password = login.password,
            ),
        )
    }
}
