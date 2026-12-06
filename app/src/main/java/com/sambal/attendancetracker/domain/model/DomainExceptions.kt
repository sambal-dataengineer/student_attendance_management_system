package com.sambal.attendancetracker.domain.model

import com.sambal.attendancetracker.domain.schedule.SlotRange

class DuplicateSubjectException(
    val cleanedName: String,
) : IllegalStateException("An active subject named '$cleanedName' already exists in this semester.")

class SubjectLimitExceededException(
    val maxSubjects: Int,
) : IllegalStateException("Cannot have more than $maxSubjects active subjects in a semester.")

class SlotOverlapException(
    val conflictingSlot: SlotRange,
) : IllegalStateException(
        "Overlaps with ${conflictingSlot.subjectLabel} " +
            "(${conflictingSlot.range.start}-${conflictingSlot.range.end}).",
    )

class SlotLimitExceededException(
    message: String,
) : IllegalStateException(message)
