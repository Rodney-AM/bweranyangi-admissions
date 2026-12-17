package ug.bweranyangi.shared.model

import ug.bweranyangi.shared.school.School

/**
 * Every SMS the school sends is kept to ONE SMS: at most 160 characters of the standard SMS alphabet (GSM 7-bit).
 * A longer message, or one with a character outside that alphabet (curly quotes, long dashes, emoji), is split
 * and billed as two or more SMS, so the texts are written to fit and are checked here before they go.
 */
object Sms {
    /** The one-SMS threshold for every outgoing SMS */
    const val LIMIT = 160

    /** How every SMS to a parent starts */
    const val SIGN = "${School.SHORT_NAME}:"

    private const val BASIC =
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"

    /** Characters that take two places in an SMS */
    private const val EXTENDED = "^{}\\[~]|€"

    private val replacements = mapOf(
        '‘' to "'", '’' to "'", '‚' to "'", '`' to "'", '´' to "'",
        '“' to "\"", '”' to "\"", '„' to "\"",
        '–' to "-", '—' to "-", '‒' to "-", '―' to "-", '−' to "-",
        '…' to "...", '•' to "-", '·' to "-",
        ' ' to " ", ' ' to " ", ' ' to " ", '\t' to " ",
        'á' to "a", 'â' to "a", 'ã' to "a", 'ê' to "e", 'ë' to "e", 'í' to "i", 'î' to "i", 'ï' to "i",
        'ó' to "o", 'ô' to "o", 'õ' to "o", 'ú' to "u", 'û' to "u", 'ç' to "c", 'Á' to "A", 'È' to "E", 'Í' to "I",
        'Ó' to "O", 'Ú' to "U",
    )

    /** The text in the SMS alphabet, on one line, with single spaces */
    fun clean(text: String): String = buildString {
        text.forEach { c ->
            when {
                c == '\n' || c == '\r' -> append(' ')
                c in BASIC || c in EXTENDED -> append(c)
                else -> replacements[c]?.let { append(it) }
            }
        }
    }.replace(Regex(" {2,}"), " ").replace(" .", ".").replace(" ,", ",").trim()

    /** Places the text takes in an SMS (characters such as € and [ ] take two) */
    fun length(text: String): Int = text.length + text.count { it in EXTENDED }

    fun fits(text: String): Boolean = length(clean(text)) <= LIMIT

    /** The first wording that fits in one SMS (write them from the fullest to the shortest) */
    fun fit(vararg wordings: String): String = wordings.map(::clean).firstOrNull { length(it) <= LIMIT } ?: limit(wordings.last())

    /**
     * The last check before any SMS is sent: cleaned, and cut at a word with "..." if it is still too long.
     * The templates are written so this never has to cut; a message typed by the office is checked when written.
     */
    fun limit(text: String): String {
        val t = clean(text)
        if (length(t) <= LIMIT) return t
        var cut = t
        while (length(cut) > LIMIT - 3) cut = cut.dropLast(1)
        val space = cut.lastIndexOf(' ')
        if (space > LIMIT / 2) cut = cut.substring(0, space)
        return cut.trimEnd(',', ';', ':', '-', ' ') + "..."
    }

    /** A shorter form of a learner's name for a tight SMS: the first two names ("NAMUKASA Gloria") */
    fun shortName(fullName: String): String = fullName.trim().split(Regex("\\s+")).take(2).joinToString(" ")

    /**
     * One SMS about a person: each wording (fullest first) is tried with the full name, then with the first two
     * names, so a long name is shortened before any detail is left out.
     */
    fun fitNamed(fullName: String, wordings: (name: String) -> List<String>): String {
        val full = fullName.trim().replace(Regex("\\s+"), " ")
        val byName = listOf(full, shortName(full)).distinct().map(wordings)
        val count = byName.maxOf { it.size }
        return fit(*(0 until count).flatMap { i -> byName.mapNotNull { it.getOrNull(i) } }.toTypedArray())
    }
}
