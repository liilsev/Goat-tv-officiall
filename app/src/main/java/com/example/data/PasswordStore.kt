package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SavedLogin(
    val guid: String,
    val origin: String,
    val formActionOrigin: String?,
    val httpRealm: String?,
    val username: String,
    val password: String,
)

/** Saved website passwords, encrypted with a key that never leaves this phone. */
class PasswordStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("goat_logins", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<SavedLogin> = runCatching {
        val stored = preferences.getString(KEY, null) ?: return emptyList()
        val array = JSONArray(open(Base64.decode(stored, Base64.NO_WRAP)).decodeToString())
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            SavedLogin(
                guid = item.getString("guid"),
                origin = item.getString("origin"),
                formActionOrigin = item.optString("formActionOrigin").ifBlank { null },
                httpRealm = item.optString("httpRealm").ifBlank { null },
                username = item.optString("username"),
                password = item.getString("password"),
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(login: SavedLogin) {
        val others = all().filterNot {
            it.guid == login.guid || (it.origin == login.origin && it.username == login.username)
        }
        write(others + login.copy(guid = login.guid.ifBlank { UUID.randomUUID().toString() }))
    }

    @Synchronized
    fun delete(guid: String) = write(all().filterNot { it.guid == guid })

    private fun write(logins: List<SavedLogin>) {
        val array = JSONArray()
        logins.forEach {
            array.put(
                JSONObject().put("guid", it.guid).put("origin", it.origin).put("formActionOrigin", it.formActionOrigin.orEmpty())
                    .put("httpRealm", it.httpRealm.orEmpty()).put("username", it.username).put("password", it.password),
            )
        }
        val bytes = seal(array.toString().toByteArray())
        preferences.edit().putString(KEY, Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    /** Encrypts with the phone-only key. */
    fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    fun open(sealed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_SIZE))
        return cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE)
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEY = "logins"
        const val ALIAS = "goat_browser_logins"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
