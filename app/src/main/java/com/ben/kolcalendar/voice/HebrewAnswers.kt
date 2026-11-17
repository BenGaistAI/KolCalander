package com.ben.kolcalendar.voice

/**
 * Understands short spoken Hebrew answers. The recognizer returns several alternatives;
 * we accept if any of them matches.
 */
object HebrewAnswers {

    /** Words that mean "I heard the reminder" when an alarm is ringing. */
    private val CONFIRM = setOf(
        "אישרתי", "אישור", "מאשר", "מאשרת", "בסדר", "הבנתי", "שמעתי", "תודה",
        "אוקיי", "אוקי", "אוקה", "כן", "טוב", "ok", "okay",
    )
    private val YES = setOf("כן", "נכון", "בדיוק", "בסדר", "אישור", "מאשר", "מאשרת", "טוב", "אוקיי", "אוקי", "ok", "okay")
    private val NO = setOf("לא", "טעות", "שגוי", "ביטול", "בטל")

    /** "לא שמעתי" must not confirm, so a "no" answer wins. */
    fun isConfirm(alternatives: List<String>): Boolean =
        !isNo(alternatives) && alternatives.any { alt -> words(alt).any { it in CONFIRM } }

    /** "לא נכון" contains "נכון", so "no" words are checked first. */
    fun isNo(alternatives: List<String>): Boolean =
        alternatives.firstOrNull()?.let { alt -> words(alt).any { it in NO } } ?: false

    fun isYes(alternatives: List<String>): Boolean =
        !isNo(alternatives) && alternatives.any { alt -> words(alt).any { it in YES } }

    /** Lowercases, strips niqqud/cantillation and punctuation, splits into words. */
    fun words(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[\\u0591-\\u05C7]"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }
}
