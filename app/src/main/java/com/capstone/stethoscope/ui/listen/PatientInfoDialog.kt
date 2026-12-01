package com.capstone.stethoscope.ui.listen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.capstone.stethoscope.R
import com.capstone.stethoscope.data.model.PatientDraft
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The Listen screen's entry point to patient details: a full-width card that says what
 * has been entered, or invites entering it. It replaced a collapsed "Patient info"
 * section that people did not notice was tappable.
 */
@Composable
fun PatientInfoButton(patient: PatientDraft, enabled: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(28.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.patient_info), style = MaterialTheme.typography.titleMedium)
                val summary = summary(patient)
                Text(
                    summary ?: stringResource(R.string.patient_info_add_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.patient_info_edit))
        }
    }
}

/** One line of what was entered, or null when nothing was. */
@Composable
private fun summary(p: PatientDraft): String? {
    val parts = listOfNotNull(
        p.name.takeIf { it.isNotBlank() },
        p.id.takeIf { it.isNotBlank() }?.let { "ID $it" },
        p.dob?.let { stringResource(R.string.patient_dob_short, formatDate(it)) },
        p.sex,
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun formatDate(d: LocalDate): String =
    d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/**
 * Optional patient details, in a popup with a close X. Every field writes straight
 * through [onChange] as it is edited, as the inline section did, so closing by X, Done
 * or tapping outside all keep what was typed.
 *
 * [onContinue] is Skip/Done, [onDismiss] is the X or a tap outside. They differ when the
 * popup was raised by Start Listening or Record: carrying on starts what was tapped,
 * while the X backs out of it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PatientInfoDialog(
    patient: PatientDraft,
    onChange: ((PatientDraft) -> PatientDraft) -> Unit,
    onDismiss: () -> Unit,
    onContinue: () -> Unit = onDismiss,
) {
    var pickingDob by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.patient_info),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = patient.name,
                        onValueChange = { v -> onChange { it.copy(name = v) } },
                        label = { Text(stringResource(R.string.patient_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = patient.id,
                        onValueChange = { v -> onChange { it.copy(id = v) } },
                        label = { Text(stringResource(R.string.patient_id)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // Read-only field that opens a date picker. The Box overlay takes the
                    // tap, because a read-only TextField swallows clicks itself.
                    Box {
                        OutlinedTextField(
                            value = patient.dob?.let(::formatDate).orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.patient_dob)) },
                            placeholder = { Text(stringResource(R.string.patient_dob_tap)) },
                            trailingIcon = {
                                if (patient.dob != null) {
                                    IconButton(onClick = { onChange { it.copy(dob = null) } }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.patient_dob_clear))
                                    }
                                } else {
                                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Box(
                            Modifier
                                .matchParentSize()
                                .padding(end = if (patient.dob != null) 48.dp else 0.dp)
                                .clickable { pickingDob = true },
                        )
                    }
                    Text(stringResource(R.string.patient_sex), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Male" to stringResource(R.string.sex_male),
                            "Female" to stringResource(R.string.sex_female),
                            "Other" to stringResource(R.string.sex_other),
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = patient.sex == value,
                                onClick = { onChange { it.copy(sex = if (it.sex == value) null else value) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = patient.notes,
                        onValueChange = { v -> onChange { it.copy(notes = v) } },
                        label = { Text(stringResource(R.string.patient_notes)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    // Skip and Done both just close: fields save as they are typed, so
                    // skipping after typing a name still keeps it.
                    if (!patient.hasDetails) {
                        TextButton(onClick = onContinue) { Text(stringResource(R.string.patient_info_skip)) }
                    }
                    Button(onClick = onContinue) { Text(stringResource(R.string.action_done)) }
                }
            }
        }
    }

    if (pickingDob) {
        // The picker works in UTC midnight millis; converting through UTC (not the phone's
        // zone) keeps the chosen calendar day from shifting by one.
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = patient.dob?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            yearRange = 1900..today.year,
            // Typing is faster than paging back decades of calendar months for a birth date.
            initialDisplayMode = DisplayMode.Input,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDob = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            onChange { it.copy(dob = d) }
                        }
                        pickingDob = false
                    },
                    enabled = state.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDob = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = state, title = {
                Text(stringResource(R.string.patient_dob), modifier = Modifier.padding(start = 24.dp, top = 16.dp))
            })
        }
    }
}
