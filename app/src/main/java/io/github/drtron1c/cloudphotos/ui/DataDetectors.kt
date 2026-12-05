package io.github.drtron1c.cloudphotos.ui

/**
 * Live Text's data detectors, as on iPhone: links, email addresses and phone numbers found in the
 * text of a photo, each with the action it offers. Plain text in, worked out on the device.
 */
internal object DataDetectors {
    enum class Kind { Link, Email, Phone }

    /** One thing found: [value] is what the action uses (a full URL, an address, digits to dial). */
    data class Found(val kind: Kind, val text: String, val value: String, val start: Int, val end: Int) {
        /** The button's words ("Open apple.com", "Call 020 7946 0018", "Email anna@example.com"). */
        val label: String
            get() = when (kind) {
                Kind.Link -> "Open " + text.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
                Kind.Email -> "Email $text"
                Kind.Phone -> "Call $text"
            }
    }

    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val tlds = "com|org|net|edu|gov|io|co|uk|de|fr|it|es|nl|be|ch|at|se|no|dk|fi|ie|pt|pl|cz|ru|jp|cn|kr|in|au|nz|ca|us|app|dev|info|biz|me|tv|ly|gg|ai|xyz|shop|store|online|site|tech|blog|news|eu|br|mx|ar|za|sg|hk|tw"
    private val link = Regex(
        """(?i)\b(?:https?://[^\s<>"]+|www\.[^\s<>"]+|[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)*\.(?:$tlds)\b(?:/[^\s<>"]*)?)""",
    )
    // +44 20 7946 0018, (020) 7946 0018, 020-7946-0018, 555 123 4567…: 7 to 15 digits in total.
    private val phone = Regex("""(?<!\w)(?<!\d\.)\+?\(?\d[\d\s().-]{5,18}\d(?!\w)(?!\.\d)""")

    fun find(text: String): List<Found> {
        val out = ArrayList<Found>()
        val taken = BooleanArray(text.length)
        fun free(r: IntRange) = r.none { taken[it] }
        fun take(r: IntRange) = r.forEach { taken[it] = true }
        for (m in email.findAll(text)) {
            out += Found(Kind.Email, m.value, m.value, m.range.first, m.range.last + 1)
            take(m.range)
        }
        for (m in link.findAll(text)) {
            if (!free(m.range)) continue
            val t = m.value.trimEnd('.', ',', ')', ';', ':', '!', '?')
            if (t.isEmpty()) continue
            // "3.5" or "v1.2" aren't links.
            if (!t.contains("://") && !t.startsWith("www.", true) && t.count { it == '.' } == 1 && t.substringAfterLast('.').all { it.isDigit() }) continue
            val url = if (t.contains("://")) t else "https://$t"
            out += Found(Kind.Link, t, url, m.range.first, m.range.first + t.length)
            take(m.range.first until m.range.first + t.length)
        }
        for (m in phone.findAll(text)) {
            if (!free(m.range)) continue
            val t = m.value.trim()
            val digits = t.count { it.isDigit() }
            if (digits < 7 || digits > 15) continue
            // Dates and times aren't phone numbers.
            if (Regex("""^\d{1,4}[./-]\d{1,2}[./-]\d{1,4}$""").matches(t) || Regex("""^\d{1,2}:\d{2}""").containsMatchIn(t)) continue
            val dial = (if (t.startsWith("+")) "+" else "") + t.filter { it.isDigit() }
            val start = m.range.first + (m.value.length - m.value.trimStart().length)
            out += Found(Kind.Phone, t, dial, start, start + t.length)
            take(m.range)
        }
        return out.sortedBy { it.start }
    }
}
