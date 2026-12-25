package io.github.reehalrohit.ytmfloss.desktop

/**
 * Lightweight, zero-API-key on-device romanizer for Devanagari (Hindi), Gurmukhi (Punjabi),
 * and Hangul (Korean) lyrics.
 */
object DesktopLyricsRomanizer {
    private val DEVANAGARI_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'क़' to "q", 'ख़' to "kh", 'ग़' to "gh", 'ज़' to "z", 'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f"
    )
    private val DEVANAGARI_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऋ' to "ri"
    )
    private val DEVANAGARI_MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ृ' to "ri"
    )
    private val GURMUKHI_CONSONANTS = mapOf(
        'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਙ' to "ng",
        'ਚ' to "ch", 'ਛ' to "chh", 'ਜ' to "j", 'ਝ' to "jh", 'ਞ' to "ny",
        'ਟ' to "t", 'ਠ' to "th", 'ਡ' to "d", 'ਢ' to "dh", 'ਣ' to "n",
        'ਤ' to "t", 'ਥ' to "th", 'ਦ' to "d", 'ਧ' to "dh", 'ਨ' to "n",
        'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m",
        'ਯ' to "y", 'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v", 'ੜ' to "r",
        'ਸ' to "s", 'ਹ' to "h"
    )
    private val GURMUKHI_VOWELS = mapOf(
        'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "ee", 'ਉ' to "u", 'ਊ' to "oo",
        'ਏ' to "e", 'ਐ' to "ai", 'ਓ' to "o", 'ਔ' to "au"
    )
    private val GURMUKHI_MATRAS = mapOf(
        'ਾ' to "aa", 'ਿ' to "i", 'ੀ' to "ee", 'ੁ' to "u", 'ੂ' to "oo",
        'ੇ' to "e", 'ੈ' to "ai", 'ੋ' to "o", 'ੌ' to "au"
    )
    private val HANGUL_INITIAL = listOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val HANGUL_MEDIAL = listOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa",
        "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val HANGUL_FINAL = listOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l",
        "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"
    )

    fun hasNonLatinScript(text: String): Boolean = text.any { ch ->
        ch in '\u0900'..'\u097F' || ch in '\u0A00'..'\u0A7F' || ch in '\uAC00'..'\uD7A3'
    }

    fun romanize(text: String): String {
        val sb = StringBuilder(text.length * 2)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val next = text.getOrNull(i + 1)
            when {
                ch in '\uAC00'..'\uD7A3' -> {
                    val code = ch.code - 0xAC00
                    sb.append(HANGUL_INITIAL[code / 588])
                    sb.append(HANGUL_MEDIAL[(code % 588) / 28])
                    sb.append(HANGUL_FINAL[code % 28])
                }
                ch in DEVANAGARI_CONSONANTS -> {
                    sb.append(DEVANAGARI_CONSONANTS[ch])
                    when {
                        next == '्' -> i++
                        next in DEVANAGARI_MATRAS -> { sb.append(DEVANAGARI_MATRAS[next]); i++ }
                        else -> sb.append('a')
                    }
                }
                ch in DEVANAGARI_VOWELS -> sb.append(DEVANAGARI_VOWELS[ch])
                ch in DEVANAGARI_MATRAS -> sb.append(DEVANAGARI_MATRAS[ch])
                ch == 'ं' || ch == 'ँ' -> sb.append('n')
                ch in GURMUKHI_CONSONANTS -> {
                    var cons = GURMUKHI_CONSONANTS[ch]!!
                    if (next == '\u0A3C') {
                        cons = when (ch) {
                            'ਸ' -> "sh"; 'ਖ' -> "kh"; 'ਗ' -> "gh"; 'ਜ' -> "z"; 'ਫ' -> "f"; 'ਲ' -> "l"
                            else -> cons
                        }
                        i++
                    }
                    val after = text.getOrNull(i + 1)
                    sb.append(cons)
                    when {
                        after == '੍' -> i++
                        after in GURMUKHI_MATRAS -> { sb.append(GURMUKHI_MATRAS[after]); i++ }
                        else -> sb.append('a')
                    }
                }
                ch in GURMUKHI_VOWELS -> sb.append(GURMUKHI_VOWELS[ch])
                ch in GURMUKHI_MATRAS -> sb.append(GURMUKHI_MATRAS[ch])
                ch == 'ੰ' || ch == 'ਂ' -> sb.append('n')
                ch == 'ੱ' -> Unit
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString().replace(Regex(" {2,}"), " ").trim()
    }
}
