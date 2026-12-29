package io.github.reehalrohit.ytmfloss.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class DesktopAccountState(
    val isSignedIn: Boolean = false,
    val name: String? = null,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val lastSyncedMs: Long = 0L
)

/**
 * Local-only encrypted YouTube Music session cookie store for Desktop.
 *
 * Encrypts session cookies with AES-256-GCM using a randomly generated 256-bit key stored in
 * `~/.ytm-floss/.account.key` (POSIX mode 600 where supported) and writes encrypted session
 * data to `~/.ytm-floss/account.json` — kept completely separate from library backups.
 */
class DesktopAccountStore(
    private val dataFile: File = File(System.getProperty("user.home"), ".ytm-floss/account.json"),
    private val keyFile: File = File(System.getProperty("user.home"), ".ytm-floss/.account.key")
) {
    private val _accountState = MutableStateFlow(readState())
    val accountState: StateFlow<DesktopAccountState> = _accountState.asStateFlow()

    private fun readJson(): JSONObject = runCatching {
        if (!dataFile.isFile) JSONObject() else JSONObject(dataFile.readText(Charsets.UTF_8))
    }.getOrDefault(JSONObject())

    private fun writeJson(obj: JSONObject) {
        dataFile.parentFile?.mkdirs()
        dataFile.writeText(obj.toString(2), Charsets.UTF_8)
        applyOwnerOnlyPermissions(dataFile)
    }

    private fun readState(): DesktopAccountState {
        val obj = readJson()
        val hasCookies = !getCookieHeader().isNullOrBlank()
        return DesktopAccountState(
            isSignedIn = hasCookies,
            name = obj.optString("name", "").takeIf { it.isNotBlank() },
            handle = obj.optString("handle", "").takeIf { it.isNotBlank() },
            avatarUrl = obj.optString("avatarUrl", "").takeIf { it.isNotBlank() },
            lastSyncedMs = obj.optLong("lastSyncedMs", 0L).coerceAtLeast(0L)
        )
    }

    fun getCookieHeader(): String? {
        val obj = readJson()
        val encoded = obj.optString("cookiesEnc", "").takeIf { it.isNotBlank() } ?: return null
        return runCatching { decrypt(encoded) }.getOrNull()?.takeIf { hasAuthCookies(it) }
    }

    fun saveCookies(rawInput: String): Boolean {
        val cleaned = normalizeCookieInput(rawInput)
        if (!hasAuthCookies(cleaned)) return false
        val encrypted = encrypt(cleaned)
        val obj = readJson().apply {
            put("cookiesEnc", encrypted)
        }
        writeJson(obj)
        _accountState.value = _accountState.value.copy(isSignedIn = true)
        return true
    }

    fun updateProfile(
        name: String?,
        handle: String?,
        avatarUrl: String?,
        lastSyncedMs: Long
    ) {
        val cur = _accountState.value
        val nextName = name?.takeIf { it.isNotBlank() } ?: cur.name
        val nextHandle = handle?.takeIf { it.isNotBlank() } ?: cur.handle
        val nextAvatar = avatarUrl?.takeIf { it.isNotBlank() } ?: cur.avatarUrl
        val obj = readJson().apply {
            if (!nextName.isNullOrBlank()) put("name", nextName)
            if (!nextHandle.isNullOrBlank()) put("handle", nextHandle)
            if (!nextAvatar.isNullOrBlank()) put("avatarUrl", nextAvatar)
            put("lastSyncedMs", lastSyncedMs.coerceAtLeast(0L))
        }
        writeJson(obj)
        _accountState.value = cur.copy(
            isSignedIn = !getCookieHeader().isNullOrBlank(),
            name = nextName,
            handle = nextHandle,
            avatarUrl = nextAvatar,
            lastSyncedMs = lastSyncedMs.coerceAtLeast(0L)
        )
    }

    fun signOut() {
        runCatching { if (dataFile.exists()) dataFile.delete() }
        runCatching { if (keyFile.exists()) keyFile.delete() }
        _accountState.value = DesktopAccountState()
    }

    private fun getOrCreateKey(): SecretKey {
        if (keyFile.isFile) {
            val raw = runCatching {
                Base64.getDecoder().decode(keyFile.readText(Charsets.UTF_8).trim())
            }.getOrNull()
            if (raw != null && raw.size == 32) {
                return SecretKeySpec(raw, "AES")
            }
        }
        val key = KeyGenerator.getInstance("AES").apply {
            init(256, SecureRandom())
        }.generateKey()
        keyFile.parentFile?.mkdirs()
        keyFile.writeText(Base64.getEncoder().encodeToString(key.encoded), Charsets.UTF_8)
        applyOwnerOnlyPermissions(keyFile)
        return key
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
        return Base64.getEncoder().encodeToString(combined)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.getDecoder().decode(encoded)
        val ivSize = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivSize)
        val ciphertext = combined.copyOfRange(1 + ivSize, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun applyOwnerOnlyPermissions(file: File) {
        runCatching {
            val perms = PosixFilePermissions.fromString("rw-------")
            Files.setPosixFilePermissions(file.toPath(), perms)
        }
    }

    companion object {
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        /**
         * Accepts any of:
         * 1. Raw HTTP `Cookie:` header string (with or without leading `Cookie:`).
         * 2. Netscape `cookies.txt` format (from browser export extensions).
         * 3. Cookie-Editor JSON array format (`[{"domain": "...", "name": "...", "value": "..."}]`).
         */
        fun normalizeCookieInput(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""

            if (trimmed.startsWith("[")) {
                parseJsonCookieArray(trimmed)?.let { return it }
            }

            if (trimmed.lines().any { it.startsWith("# Netscape", ignoreCase = true) || it.count { ch -> ch == '\t' } >= 6 }) {
                parseNetscapeCookies(trimmed)?.let { return it }
            }

            return sanitizeCookieHeader(trimmed)
        }

        internal fun sanitizeCookieHeader(raw: String): String {
            var cleaned = raw.replace("\r", "").replace("\n", "").trim()
            if (cleaned.startsWith("Cookie:", ignoreCase = true)) {
                cleaned = cleaned.substringAfter(":").trim()
            }
            return cleaned
        }

        private fun isGoogleOrYouTubeDomain(domain: String): Boolean {
            val d = domain.lowercase().trimStart('.')
            return d == "youtube.com" ||
                d.endsWith(".youtube.com") ||
                d == "google.com" ||
                d.endsWith(".google.com")
        }

        internal fun parseNetscapeCookies(text: String): String? {
            val pairs = LinkedHashMap<String, String>()
            for (rawLine in text.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) continue
                val cleanLine = line.removePrefix("#HttpOnly_")
                val parts = cleanLine.split('\t')
                if (parts.size < 7) continue
                val domain = parts[0].trim()
                if (!isGoogleOrYouTubeDomain(domain)) continue
                val name = parts[5].trim()
                val value = parts[6].trim()
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    pairs[name] = value
                }
            }
            return pairs.takeIf { it.isNotEmpty() }
                ?.entries
                ?.joinToString("; ") { "${it.key}=${it.value}" }
        }

        internal fun parseJsonCookieArray(text: String): String? = runCatching {
            val arr = JSONArray(text)
            val pairs = LinkedHashMap<String, String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val domain = obj.optString("domain", "")
                if (domain.isNotBlank() && !isGoogleOrYouTubeDomain(domain)) continue
                val name = obj.optString("name", "").trim()
                val value = obj.optString("value", "").trim()
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    pairs[name] = value
                }
            }
            pairs.takeIf { it.isNotEmpty() }
                ?.entries
                ?.joinToString("; ") { "${it.key}=${it.value}" }
        }.getOrNull()

        fun extractCookieValue(cookieHeader: String, name: String): String? =
            cookieHeader.split(";")
                .asSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("$name=") }
                ?.substringAfter("=", "")
                ?.takeIf { it.isNotBlank() }

        fun extractSapiSid(cookieHeader: String): String? =
            extractCookieValue(cookieHeader, "__Secure-3PAPISID")
                ?: extractCookieValue(cookieHeader, "SAPISID")
                ?: extractCookieValue(cookieHeader, "__Secure-1PAPISID")

        fun hasAuthCookies(cookieHeader: String): Boolean =
            extractSapiSid(cookieHeader) != null

        fun buildSapiSidHash(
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

        fun extractVideoIdFromUrl(url: String): String? {
            val patterns = listOf(
                Regex("[?&]v=([A-Za-z0-9_-]{11})"),
                Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
                Regex("/shorts/([A-Za-z0-9_-]{11})")
            )
            return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
        }
    }
}
