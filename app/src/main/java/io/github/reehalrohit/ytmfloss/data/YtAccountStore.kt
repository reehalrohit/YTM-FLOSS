package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AccountState(
    val isSignedIn: Boolean = false,
    val name: String? = null,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val lastSyncedMs: Long = 0L
)

/**
 * Stores YouTube Music session cookies encrypted via Android Keystore AES-256-GCM
 * strictly on-device in app-private storage (zero third-party servers or plaintext cookies).
 */
class YtAccountStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _accountState = MutableStateFlow(readState())
    val accountState: StateFlow<AccountState> = _accountState.asStateFlow()

    private fun readState(): AccountState {
        val hasCookies = !getCookieHeader().isNullOrBlank()
        return AccountState(
            isSignedIn = hasCookies,
            name = prefs.getString(KEY_NAME, null),
            handle = prefs.getString(KEY_HANDLE, null),
            avatarUrl = prefs.getString(KEY_AVATAR, null),
            lastSyncedMs = prefs.getLong(KEY_LAST_SYNCED, 0L)
        )
    }

    fun getCookieHeader(): String? {
        val encoded = prefs.getString(KEY_COOKIES_ENC, null) ?: return null
        return runCatching { decrypt(encoded) }.getOrNull()?.takeIf { hasAuthCookies(it) }
    }

    fun saveCookies(rawCookieHeader: String): Boolean {
        val cleaned = sanitizeCookieHeader(rawCookieHeader)
        if (!hasAuthCookies(cleaned)) return false
        val encrypted = encrypt(cleaned)
        prefs.edit { putString(KEY_COOKIES_ENC, encrypted) }
        _accountState.value = _accountState.value.copy(isSignedIn = true)
        return true
    }

    fun updateProfile(
        name: String?,
        handle: String?,
        avatarUrl: String?,
        lastSyncedMs: Long
    ) {
        prefs.edit {
            putString(KEY_NAME, name)
            putString(KEY_HANDLE, handle)
            putString(KEY_AVATAR, avatarUrl)
            putLong(KEY_LAST_SYNCED, lastSyncedMs)
        }
        _accountState.value = _accountState.value.copy(
            isSignedIn = !getCookieHeader().isNullOrBlank(),
            name = name ?: _accountState.value.name,
            handle = handle ?: _accountState.value.handle,
            avatarUrl = avatarUrl ?: _accountState.value.avatarUrl,
            lastSyncedMs = lastSyncedMs
        )
    }

    fun signOut() {
        prefs.edit { clear() }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
        _accountState.value = AccountState()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivSize = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivSize)
        val ciphertext = combined.copyOfRange(1 + ivSize, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "ytm_floss_cookie_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "ytm_floss_account_enc"
        private const val KEY_COOKIES_ENC = "cookies_enc"
        private const val KEY_NAME = "account_name"
        private const val KEY_HANDLE = "account_handle"
        private const val KEY_AVATAR = "account_avatar"
        private const val KEY_LAST_SYNCED = "last_synced_ms"

        @Volatile
        private var instance: YtAccountStore? = null

        fun getInstance(context: Context): YtAccountStore =
            instance ?: synchronized(this) {
                instance ?: YtAccountStore(context).also { instance = it }
            }

        internal fun sanitizeCookieHeader(raw: String): String = raw
            .replace("\r", "")
            .replace("\n", "")
            .trim()

        internal fun extractCookieValue(cookieHeader: String, name: String): String? {
            return cookieHeader.split(";")
                .asSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("$name=") }
                ?.substringAfter("=", "")
                ?.takeIf { it.isNotBlank() }
        }

        internal fun extractSapiSid(cookieHeader: String): String? =
            extractCookieValue(cookieHeader, "__Secure-3PAPISID")
                ?: extractCookieValue(cookieHeader, "SAPISID")
                ?: extractCookieValue(cookieHeader, "__Secure-1PAPISID")

        internal fun hasAuthCookies(cookieHeader: String): Boolean =
            extractSapiSid(cookieHeader) != null

        internal fun buildSapiSidHash(
            sapisid: String,
            origin: String = "https://music.youtube.com",
            timestampSeconds: Long = System.currentTimeMillis() / 1000L
        ): String {
            val payload = "$timestampSeconds $sapisid $origin"
            val sha1 = MessageDigest.getInstance("SHA-1")
                .digest(payload.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return "SAPISIDHASH ${timestampSeconds}_$sha1"
        }

        internal fun extractVideoIdFromUrl(url: String): String? {
            val patterns = listOf(
                Regex("[?&]v=([A-Za-z0-9_-]{11})"),
                Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
                Regex("/shorts/([A-Za-z0-9_-]{11})")
            )
            return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
        }
    }
}
