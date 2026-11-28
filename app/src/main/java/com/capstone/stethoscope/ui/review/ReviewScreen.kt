package com.capstone.stethoscope.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.capstone.stethoscope.R
import com.capstone.stethoscope.data.model.AuscultationSite
import com.capstone.stethoscope.data.model.Recording
import com.capstone.stethoscope.ui.components.ChestDiagram
import com.capstone.stethoscope.ui.components.detail
import com.capstone.stethoscope.ui.components.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    recordingId: Long,
    onRetake: () -> Unit,
    onAnalyze: () -> Unit,
    onBack: () -> Unit,
    vm: ReviewViewModel = viewModel(factory = ReviewViewModel.Factory),
) {
    val recording by vm.recording.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val playbackError by vm.playbackError.collectAsState()

    // The site picker opens by itself once, as soon as the recording has loaded without a
    // site: as an inline card it was too easy to scroll past and forget. Saveable, so a
    // rotation does not pop it open again after it was skipped.
    var pickingSite by rememberSaveable { mutableStateOf(false) }
    var sitePromptShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(recording?.id) {
        val rec = recording ?: return@LaunchedEffect
        if (!sitePromptShown) {
            sitePromptShown = true
            if (rec.auscultationSite == null && vm.autoPopups) pickingSite = true
        }
    }

    // Leaving by Back is easy to do by accident, and the recording silently stays behind
    // in the Library. Say so, and offer to delete it instead.
    var confirmingLeave by rememberSaveable { mutableStateOf(false) }
    BackHandler { confirmingLeave = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.review_title)) },
                navigationIcon = {
                    IconButton(onClick = { confirmingLeave = true }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = recording?.label ?: "",
                style = MaterialTheme.typography.headlineSmall,
            )
            recording?.let {
                Text(
                    text = stringResource(R.string.review_meta, it.durationMs / 1000, it.sampleRate),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(8.dp))

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.review_playback_hint))
                    Button(
                        onClick = vm::togglePlayback,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Icon(
                            if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.action_stop_playback else R.string.action_play
                            ),
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    playbackError?.let {
                        Text(
                            stringResource(R.string.review_playback_failed, it),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            SiteSummary(recording, onClick = { pickingSite = true })

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedButton(
                    onClick = { vm.retake(onRetake) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.btn_retake))
                }
                Button(
                    onClick = onAnalyze,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(),
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.btn_analyze))
                }
            }
        }
    }

    if (pickingSite) {
        SitePickerDialog(
            recording = recording,
            onSelect = vm::setSite,
            onNote = vm::setSiteNote,
            onDismiss = { pickingSite = false },
        )
    }

    if (confirmingLeave) {
        AlertDialog(
            onDismissRequest = { confirmingLeave = false },
            title = { Text(stringResource(R.string.review_leave_title)) },
            text = { Text(stringResource(R.string.review_leave_body)) },
            confirmButton = {
                TextButton(onClick = { confirmingLeave = false; onBack() }) {
                    Text(stringResource(R.string.review_leave_keep))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmingLeave = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = { confirmingLeave = false; vm.retake(onRetake) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.review_leave_delete)) }
                }
            },
        )
    }
}

/** One tappable line saying where this was recorded, opening the picker to change it. */
@Composable
private fun SiteSummary(recording: Recording?, onClick: () -> Unit) {
    val site = recording?.auscultationSite
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (site == null) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.review_site_row_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    site?.label() ?: stringResource(R.string.review_site_none_tap),
                    style = MaterialTheme.typography.bodyMedium,
                )
                recording?.siteNote?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.review_site_change))
        }
    }
}

/**
 * Where did you record from? Asked after the recording rather than before, because now
 * the clinician knows where they actually put the bell. Each tap saves immediately.
 */
@Composable
private fun SitePickerDialog(
    recording: Recording?,
    onSelect: (AuscultationSite) -> Unit,
    onNote: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val site = recording?.auscultationSite
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.review_site_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                Text(
                    stringResource(R.string.review_site_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChestDiagram(
                    selected = site,
                    onSelect = onSelect,
                    patientSex = recording?.patientSex,
                    labelFor = { it.label() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = site?.let { stringResource(R.string.review_site_chosen, it.label()) }
                        ?: stringResource(R.string.review_site_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (site == null) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                )
                site?.let {
                    Text(
                        it.detail(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The apex sits beneath the left breast, so the landmark alone does not say
                // how to reach it. Listening through breast tissue muffles S1.
                if (site == AuscultationSite.MITRAL && recording?.patientSex == "Female") {
                    Text(
                        stringResource(R.string.site_mitral_female_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = recording?.siteNote.orEmpty(),
                    onValueChange = onNote,
                    label = { Text(stringResource(R.string.review_site_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (site == null) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.review_site_skip)) }
                    }
                    Button(onClick = onDismiss, enabled = site != null) {
                        Text(stringResource(R.string.action_done))
                    }
                }
            }
        }
    }
}
