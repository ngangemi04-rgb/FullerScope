package com.capstone.stethoscope.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/**
 * Light, optional patient details entered before recording. Carried through the
 * session and stored on the [Recording], then passed to the diagnostic algorithm.
 */
data class PatientDraft(
    val name: String = "",
    val id: String = "",
    /**
     * Date of birth rather than a typed age: an age is only true on the day it is typed,
     * and a date lets the report state the age at the moment of recording.
     */
    val dob: LocalDate? = null,
    val sex: String? = null,   // "Male" / "Female" / "Other" / null
    val notes: String = "",
    /**
     * Where on the chest the recording was taken.
     *
     * Unlike the rest of this class it is not filled in beforehand: the clinician picks
     * it on the Review screen, after the recording exists, because that is when they know
     * where they actually put the bell rather than where they meant to.
     */
    val site: AuscultationSite? = null,
    /** Free-text refinement of [site], e.g. "2 cm lateral, patient leaning forward". */
    val siteNote: String = "",
) {
    /** True once anything about the patient has been entered (the chest site does not count). */
    val hasDetails: Boolean
        get() = name.isNotBlank() || id.isNotBlank() || dob != null || sex != null || notes.isNotBlank()

    val isEmpty: Boolean
        get() = name.isBlank() && id.isBlank() && dob == null && sex == null &&
            notes.isBlank() && site == null && siteNote.isBlank()

    companion object {
        /** Whole years between [dob] and the moment [atMillis], in the phone's time zone. */
        fun ageOn(dob: LocalDate, atMillis: Long): Int {
            val day = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            return Period.between(dob, day).years.coerceAtLeast(0)
        }
    }
}
