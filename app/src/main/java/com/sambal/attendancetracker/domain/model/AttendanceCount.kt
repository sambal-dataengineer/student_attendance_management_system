package com.sambal.attendancetracker.domain.model

data class AttendanceCount(
    val attended: Int,
    val total: Int,
) {
    init {
        require(attended >= 0) { "Attended periods must be >= 0, got $attended." }
        require(attended <= total) {
            "Attended periods ($attended) cannot exceed total periods ($total)."
        }
    }

    /** Combines two period counts so opening balances and check-ins aggregate uniformly. */
    operator fun plus(other: AttendanceCount): AttendanceCount =
        AttendanceCount(
            attended = attended + other.attended,
            total = total + other.total,
        )

    companion object {
        val ZERO = AttendanceCount(attended = 0, total = 0)
    }
}
