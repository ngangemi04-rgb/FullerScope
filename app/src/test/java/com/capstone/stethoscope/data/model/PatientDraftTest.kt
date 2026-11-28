package com.capstone.stethoscope.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The report prints age at recording, worked out from the date of birth. */
class PatientDraftTest {

    private fun at(y: Int, m: Int, d: Int): Long =
        LocalDate.of(y, m, d).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `age turns over on the birthday, not before`() {
        val dob = LocalDate.of(1990, 11, 27)
        assertEquals(35, PatientDraft.ageOn(dob, at(2026, 11, 26)))
        assertEquals(36, PatientDraft.ageOn(dob, at(2026, 11, 27)))
    }

    @Test
    fun `29 February birthdays count in non-leap years`() {
        val dob = LocalDate.of(2000, 2, 29)
        assertEquals(25, PatientDraft.ageOn(dob, at(2026, 2, 28)))
        assertEquals(26, PatientDraft.ageOn(dob, at(2026, 3, 1)))
    }

    @Test
    fun `a date of birth after the recording is never a negative age`() {
        assertEquals(0, PatientDraft.ageOn(LocalDate.of(2030, 1, 1), at(2026, 1, 1)))
    }

    @Test
    fun `date of birth alone makes the draft non-empty`() {
        assertEquals(false, PatientDraft(dob = LocalDate.of(1990, 1, 1)).isEmpty)
    }
}
