package com.capstone.stethoscope.data

import com.capstone.stethoscope.data.model.PatientDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory state shared across the linear Listen → Record flow. Currently holds
 * the patient draft entered on the Listen screen so it can be attached to the
 * recording that follows. Reset after a recording is saved.
 */
class SessionStore {

    private val _patient = MutableStateFlow(PatientDraft())
    val patient: StateFlow<PatientDraft> = _patient.asStateFlow()

    fun updatePatient(draft: PatientDraft) {
        _patient.value = draft
    }

    /**
     * True once the patient popup has been shown and closed (filled in or skipped) for the
     * current patient, so it does not keep reappearing. Cleared by [reset], i.e. when the
     * clinician finishes with this patient and the next one starts.
     */
    private val _patientPromptHandled = MutableStateFlow(false)
    val patientPromptHandled: StateFlow<Boolean> = _patientPromptHandled.asStateFlow()

    fun markPatientPromptHandled() {
        _patientPromptHandled.value = true
    }

    fun reset() {
        _patient.value = PatientDraft()
        _patientPromptHandled.value = false
    }
}
