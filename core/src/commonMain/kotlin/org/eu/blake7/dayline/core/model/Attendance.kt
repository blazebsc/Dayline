package org.eu.blake7.dayline.core.model

/**
 * KAMAR's JULOP attendance codes (the base letters spell the system: Justified,
 * Unjustified, Late, Other, Present), as school.kiwi portals report per period.
 * Returns null for anything else; callers show the raw code.
 */
fun julopLabel(code: String): String? = when (code.uppercase()) {
    "P" -> "Present"
    "L" -> "Late"
    "J" -> "Justified absence"
    "U" -> "Unjustified absence"
    "O" -> "Other explained"
    else -> null
}

/** How many periods of one timetable week carry each attendance outcome. */
data class AttendanceSummary(
    val present: Int = 0,
    val late: Int = 0,
    val justified: Int = 0,
    val unjustified: Int = 0,
    val other: Int = 0,
    /** Codes outside JULOP ('.', school-specific letters), shown raw. */
    val unmarked: Int = 0,
) {
    val marked: Int get() = present + late + justified + unjustified + other
    val periods: Int get() = marked + unmarked

    /**
     * Share of marked periods attended (present or late), 0–100, or null when
     * nothing is marked yet. Unmarked periods stay out of both sides: they
     * mostly mean "not marked yet", not "absent".
     */
    val attendancePercent: Double?
        get() = if (marked == 0) null else (present + late) * 100.0 / marked

    operator fun plus(other: AttendanceSummary) = AttendanceSummary(
        present = present + other.present,
        late = late + other.late,
        justified = justified + other.justified,
        unjustified = unjustified + other.unjustified,
        other = this.other + other.other,
        unmarked = unmarked + other.unmarked,
    )

    companion object {
        fun ofWeek(week: TimetableWeek): AttendanceSummary {
            val codes = week.days.flatMap { day -> day.slots.mapNotNull { it.attendanceCode } }
            fun count(vararg letters: String) = codes.count { it.uppercase() in letters }
            val marked = count("P", "L", "J", "U", "O")
            return AttendanceSummary(
                present = count("P"),
                late = count("L"),
                justified = count("J"),
                unjustified = count("U"),
                other = count("O"),
                unmarked = codes.size - marked,
            )
        }
    }
}
