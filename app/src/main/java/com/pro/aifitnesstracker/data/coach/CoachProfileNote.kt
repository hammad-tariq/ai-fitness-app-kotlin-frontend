package com.pro.aifitnesstracker.data.coach

/**
 * A short summary of the user's profile, added to each message sent to the coach so
 * replies fit the user's goal and physical limitations. The chat API has
 * no field for it, so it travels in the message text and is stored with it on the server;
 * [strip] removes it again from everything the app shows or shares.
 */
object CoachProfileNote {
    private const val Opening = "[My profile, for tailoring your answers: "

    /** The whole note; one cut off inside its text (in a shortened title) has no "]". */
    private val Note = Regex("""\s*\[My profile, for tailoring your answers: [^\]]*(]|$)""")

    fun attach(message: String, summary: String): String {
        // Brackets in typed limitations would end the note early.
        val safe = summary.replace('[', '(').replace(']', ')')
        return "$message\n\n$Opening$safe]"
    }

    fun strip(text: String): String {
        val cleaned = text.replace(Note, "")
        // A title shortened inside the opening itself: "...for my goal [My profile, for tail…".
        val start = cleaned.lastIndexOf('[')
        if (start < 0) return cleaned
        val tail = cleaned.substring(start).trimEnd('…', '.', ' ')
        return if (Opening.startsWith(tail)) cleaned.substring(0, start).trimEnd() else cleaned
    }
}
