package org.serviteur.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Pairing(val endpoint: String, val token: String) {
    fun valid(): Boolean = runCatching {
        val uri = URI(endpoint)
        uri.scheme == "wss" && !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null && uri.rawFragment == null && uri.rawQuery == null &&
            token.length >= 32 && token.all { it.code in 33..126 }
    }.getOrDefault(false)
}

/** Optional encrypted local pairing. Never included in backups or tool results. */
class PairingStore(context: Context) {
    private val prefs = context.getSharedPreferences("serviteur_pairing", Context.MODE_PRIVATE)
    private val alias = "serviteur_pairing_aes_v1"
    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(create: Boolean): SecretKey {
        val existing = keys().getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        check(create) { "Pairing key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build())
        }.generateKey()
    }
    fun save(pairing: Pairing) {
        require(pairing.valid())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        val plain = JSONObject().put("endpoint", pairing.endpoint).put("token", pairing.token).toString().toByteArray(Charsets.UTF_8)
        val encoded = try { cipher.doFinal(plain) } finally { plain.fill(0) }
        check(prefs.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ciphertext", Base64.encodeToString(encoded, Base64.NO_WRAP))
            .commit()) { "Unable to save pairing" }
    }
    fun load(): Pairing? {
        val encoded = prefs.getString("ciphertext", null) ?: return null
        val iv = Base64.decode(prefs.getString("iv", null) ?: error("Missing IV"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP))
        return try {
            val json = JSONObject(String(plain, Charsets.UTF_8))
            Pairing(json.getString("endpoint"), json.getString("token")).also { require(it.valid()) }
        } finally { plain.fill(0) }
    }
    fun clear() {
        check(prefs.edit().clear().commit()) { "Unable to remove saved pairing" }
        keys().deleteEntry(alias)
    }
}
