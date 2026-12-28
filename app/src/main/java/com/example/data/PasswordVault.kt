package com.example.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Saved passwords as they travel to the Goat account: encrypted with a key made
 * from the user's backup password, which is never stored or uploaded.
 */
class PasswordVault(context: Context) {
    private val passwords = PasswordStore(context)
    private val store = context.applicationContext.getSharedPreferences("goat_vault", Context.MODE_PRIVATE)

    /** This phone knows the key, so passwords are being backed up. */
    val isOn: Boolean get() = key() != null

    /** The account already holds passwords that need the backup password to open. */
    val isLocked: Boolean get() = !isOn && store.contains(CLOUD)

    /** Forgets everything when a different account signs in. */
    fun use(account: String) {
        if (store.getString(ACCOUNT, null) != account) {
            store.edit().clear().putString(ACCOUNT, account).apply()
        }
    }

    /** Remembers what the account holds, so it is never overwritten with nothing. */
    fun remember(cloud: JSONObject?) {
        if (cloud != null) store.edit().putString(CLOUD, cloud.toString()).apply()
    }

    /** Changes only when the passwords do, unlike the ciphertext. */
    fun fingerprint(): String =
        if (isOn) passwords.all().sortedBy { it.guid }.joinToString { it.toString() } + store.getString(SALT, "") else ""

    fun export(): JSONObject? {
        val key = key() ?: return store.getString(CLOUD, null)?.let { JSONObject(it) }
        val salt = store.getString(SALT, null) ?: return null
        val array = JSONArray()
        passwords.all().forEach {
            array.put(
                JSONObject().put("guid", it.guid).put("origin", it.origin)
                    .put("formActionOrigin", it.formActionOrigin.orEmpty()).put("httpRealm", it.httpRealm.orEmpty())
                    .put("username", it.username).put("password", it.password),
            )
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val data = cipher.doFinal(array.toString().toByteArray())
        return JSONObject().put("salt", salt).put("iv", encode(cipher.iv)).put("data", encode(data))
    }

    /**
     * Turns password backup on, restoring what the account already holds.
     * False when the backup password does not open it. Slow: call off the main thread.
     */
    fun unlock(password: String): Boolean {
        val cloud = store.getString(CLOUD, null)?.let { JSONObject(it) }
        val salt = cloud?.let { decode(it.getString("salt")) } ?: ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)).encoded
        if (cloud != null) {
            val restored = runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, decode(cloud.getString("iv"))))
                JSONArray(cipher.doFinal(decode(cloud.getString("data"))).decodeToString())
            }.getOrNull() ?: return false
            val known = passwords.all().mapTo(HashSet()) { it.origin to it.username }
            for (index in 0 until restored.length()) {
                val item = restored.getJSONObject(index)
                if (!known.add(item.getString("origin") to item.optString("username"))) continue
                passwords.save(
                    SavedLogin(
                        guid = item.getString("guid"),
                        origin = item.getString("origin"),
                        formActionOrigin = item.optString("formActionOrigin").ifBlank { null },
                        httpRealm = item.optString("httpRealm").ifBlank { null },
                        username = item.optString("username"),
                        password = item.getString("password"),
                    ),
                )
            }
        }
        store.edit().putString(SALT, encode(salt)).putString(KEY, encode(passwords.seal(key))).apply()
        return true
    }

    /** For a forgotten backup password: the passwords in the account are replaced. */
    fun forgetCloud() {
        store.edit().remove(CLOUD).remove(KEY).remove(SALT).apply()
    }

    private fun key(): ByteArray? = store.getString(KEY, null)?.let { runCatching { passwords.open(decode(it)) }.getOrNull() }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val ACCOUNT = "account"
        const val CLOUD = "cloud"
        const val KEY = "key"
        const val SALT = "salt"
        const val ROUNDS = 210_000
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
