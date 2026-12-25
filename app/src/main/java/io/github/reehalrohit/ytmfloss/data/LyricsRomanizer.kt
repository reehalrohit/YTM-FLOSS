package io.github.reehalrohit.ytmfloss.data

/**
 * Zero-API-key, pure-Kotlin romanizer/transliterator for common non-Latin lyric scripts:
 * - **Devanagari** (Hindi, Marathi, Sanskrit)
 * - **Gurmukhi** (Punjabi)
 * - **Hangul** (Korean — Revised Romanization via algorithmic syllable decomposition)
 */
object LyricsRomanizer {

    fun hasNonLatinScript(text: String): Boolean = text.any { ch ->
        val code = ch.code
        code in 0x0900..0x097F || // Devanagari
            code in 0x0A00..0x0A7F || // Gurmukhi
            code in 0xAC00..0xD7AF // Hangul Syllables
    }

    fun romanize(line: String): String {
        if (!hasNonLatinScript(line)) return line
        val sb = StringBuilder(line.length * 2)
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            val code = ch.code
            when {
                code in 0xAC00..0xD7AF -> {
                    sb.append(romanizeHangulSyllable(code))
                    i++
                }
                code in 0x0900..0x097F -> {
                    val consumed = appendIndic(sb, line, i, DEVANAGARI_CONSONANTS, DEVANAGARI_VOWELS, DEVANAGARI_MATRAS, '\u094D', '\u0902', '\u0901', '\u0903', '\u093C')
                    i += consumed
                }
                code in 0x0A00..0x0A7F -> {
                    val consumed = appendIndic(sb, line, i, GURMUKHI_CONSONANTS, GURMUKHI_VOWELS, GURMUKHI_MATRAS, '\u0A4D', '\u0A02', '\u0A70', '\u0A03', '\u0A3C')
                    i += consumed
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString().replace(Regex("[ ]{2,}"), " ").trim()
    }

    private fun appendIndic(
        sb: StringBuilder,
        text: String,
        index: Int,
        consonants: Map<Char, String>,
        vowels: Map<Char, String>,
        matras: Map<Char, String>,
        virama: Char,
        anusvara: Char,
        chandrabindu: Char,
        visarga: Char,
        nukta: Char
    ): Int {
        val ch = text[index]
        consonants[ch]?.let { base ->
            var nextIdx = index + 1
            var glyph = base
            if (nextIdx < text.length && text[nextIdx] == nukta) {
                glyph = NUKTA_OVERRIDES[ch] ?: base
                nextIdx++
            }
            sb.append(glyph)
            if (nextIdx < text.length) {
                val follow = text[nextIdx]
                when {
                    follow == virama -> return (nextIdx - index) + 1
                    matras.containsKey(follow) -> {
                        sb.append(matras[follow])
                        return (nextIdx - index) + 1
                    }
                    follow == anusvara || follow == chandrabindu -> {
                        sb.append("an")
                        return (nextIdx - index) + 1
                    }
                    follow == visarga -> {
                        sb.append("ah")
                        return (nextIdx - index) + 1
                    }
                    // Suppress inherent trailing schwa at word end
                    isWordBoundary(follow) -> return nextIdx - index
                    else -> sb.append('a')
                }
            }
            return nextIdx - index
        }
        vowels[ch]?.let { sb.append(it); return 1 }
        matras[ch]?.let { sb.append(it); return 1 }
        when (ch) {
            anusvara, chandrabindu -> sb.append('n')
            visarga -> sb.append('h')
            virama, nukta -> Unit
            '\u0964', '\u0965' -> sb.append('.')
            else -> sb.append(ch)
        }
        return 1
    }

    private fun isWordBoundary(ch: Char): Boolean =
        ch.isWhitespace() || ch in ".,!?;:'\"()-–—|/\u0964\u0965"

    private fun romanizeHangulSyllable(code: Int): String {
        val sIndex = code - 0xAC00
        val lIndex = sIndex / 588
        val vIndex = (sIndex % 588) / 28
        val tIndex = sIndex % 28
        return HANGUL_INITIAL[lIndex] + HANGUL_MEDIAL[vIndex] + HANGUL_FINAL[tIndex]
    }

    private val HANGUL_INITIAL = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s",
        "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val HANGUL_MEDIAL = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa",
        "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val HANGUL_FINAL = arrayOf(
        "", "k", "k", "ks", "n", "nj", "nh", "t", "l", "lk",
        "lm", "lb", "ls", "lt", "lp", "lh", "m", "p", "bs", "t",
        "ss", "ng", "t", "t", "k", "t", "p", "h"
    )

    private val NUKTA_OVERRIDES = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z", 'ड' to "r", 'ढ' to "rh", 'फ' to "f",
        'ਖ' to "kh", 'ਗ' to "gh", 'ਜ' to "z", 'ਫ' to "f", 'ਲ' to "l", 'ਸ' to "sh"
    )

    private val DEVANAGARI_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"
    )
    private val DEVANAGARI_MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au"
    )
    private val DEVANAGARI_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l"
    )

    private val GURMUKHI_VOWELS = mapOf(
        'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "ee", 'ਉ' to "u", 'ਊ' to "oo",
        'ਏ' to "e", 'ਐ' to "ai", 'ਓ' to "o", 'ਔ' to "au"
    )
    private val GURMUKHI_MATRAS = mapOf(
        'ਾ' to "aa", 'ਿ' to "i", 'ੀ' to "ee", 'ੁ' to "u", 'ੂ' to "oo",
        'ੇ' to "e", 'ੈ' to "ai", 'ੋ' to "o", 'ੌ' to "au"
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
}
