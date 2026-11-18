package com.ben.kolcalendar.voice

/**
 * Turns what he said for a new reminder into the reminder's text:
 * "תזכיר לי בדיקת דם בבקשה" → "בדיקת דם". Pure Kotlin, unit-tested.
 */
object MemoText {

    /** Openings people add that aren't part of the reminder itself. Longest first. */
    private val LEADING = listOf(
        "תזכיר לי", "תזכירי לי", "להזכיר לי", "תזכורת:", "תזכורת", "תרשום", "תרשמי", "לזכור",
    )
    private val TRAILING = listOf("בבקשה", "תודה")

    /** "תזכיר לי שאני צריך…" → "אני צריך…". Only these words: "שמן" (oil) must stay "שמן". */
    private val THAT_WORDS = listOf("שאני", "שאתה", "שצריך", "שיש", "שהוא", "שהיא")

    /** The first recognizer alternative that leaves real words after cleaning. */
    fun clean(alternatives: List<String>): String? = alternatives.firstNotNullOfOrNull { clean(it) }

    fun clean(text: String): String? {
        var t = text.trim().trim('.', ',', '!', '?', ':', ' ')
        LEADING.firstOrNull { t.startsWith("$it ") || t == it }?.let { t = t.removePrefix(it).trim() }
        if (THAT_WORDS.any { t.startsWith("$it ") }) t = t.drop(1)
        TRAILING.firstOrNull { t.endsWith(" $it") }?.let { t = t.removeSuffix(it).trim() }
        t = t.trim('.', ',', '!', '?', ':', ' ')
        return t.takeIf { s -> s.any { it.isLetterOrDigit() } }
    }
}
