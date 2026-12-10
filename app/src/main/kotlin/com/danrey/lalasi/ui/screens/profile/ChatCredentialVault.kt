// ChatCredentialVault.kt
//
// Keeps each LALASI account's chat sign-in (username + password) so that switching accounts and coming back signs the chat in again by itself.
// Firebase Auth holds one signed-in user at a time, so the chat sign-in of the account being left is stored here, encrypted with an AES-GCM key
// that lives in the Android Keystore (the key never leaves the device and is never written to the DataStore). Nothing is stored in plain text.

package com.danrey.lalasi.ui.screens.profile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.danrey.lalasi.utils.dataStore
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object ChatCredentialVault {
    private const val KEY_ALIAS = "lalasi_chat_credentials_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    class Credentials(val username: String, val password: String)

    private fun prefKey(kind: AccountKind) = stringPreferencesKey("chatCredential_${kind.id}")

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(body, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String? {
        val parts = stored.split(":")
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val body = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(body), Charsets.UTF_8)
    }

    /** remembers the chat sign-in of [kind]; a failure to encrypt only means the chat has to be signed in by hand next time */
    suspend fun save(context: Context, kind: AccountKind, username: String, password: String) {
        runCatching {
            val blob = encrypt(org.json.JSONObject().put("u", username).put("p", password).toString())
            context.applicationContext.dataStore.edit { it[prefKey(kind)] = blob }
        }.onFailure { Timber.w(it, "Saving the chat sign-in failed") }
    }

    suspend fun load(context: Context, kind: AccountKind): Credentials? = runCatching {
        val blob = context.applicationContext.dataStore.data.first()[prefKey(kind)] ?: return@runCatching null
        val json = org.json.JSONObject(decrypt(blob) ?: return@runCatching null)
        Credentials(json.optString("u"), json.optString("p")).takeIf { it.username.isNotBlank() && it.password.isNotBlank() }
    }.onFailure { Timber.w(it, "Reading the chat sign-in failed") }.getOrNull()

    suspend fun has(context: Context, kind: AccountKind): Boolean = load(context, kind) != null

    suspend fun forget(context: Context, kind: AccountKind) {
        context.applicationContext.dataStore.edit { it.remove(prefKey(kind)) }
    }
}
