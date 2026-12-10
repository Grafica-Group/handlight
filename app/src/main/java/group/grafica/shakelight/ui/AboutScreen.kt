package group.grafica.shakelight.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import group.grafica.shakelight.R

/** One line of res/raw/open_source_licences.tsv. */
data class Licence(val component: String, val licence: String)

/** The test-trace recorder's state, shown in About's «For testers» section. */
sealed interface TraceState {
    data object Idle : TraceState
    data class Recording(val secondsLeft: Int) : TraceState
    data class Recorded(val samples: Int, val perSecond: Int, val peakG: Double) : TraceState
    data object Saved : TraceState
    data object NotSaved : TraceState
}

data class AboutState(
    val versionName: String = "",
    val versionCode: Int = 0,
    val licences: List<Licence> = emptyList(),
    val testerTools: Boolean = true,
    val trace: TraceState = TraceState.Idle,
)

@Composable
fun AboutScreen(
    state: AboutState,
    onBack: () -> Unit,
    onReadLicence: () -> Unit,
    onBatterySettings: () -> Unit,
    onRecord: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LinkRow("‹ " + stringResource(R.string.action_back), onBack, chevron = false)
        Text(
            text = stringResource(R.string.about_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Body(stringResource(R.string.about_version, state.versionName, state.versionCode))

        Section(stringResource(R.string.about_how_title))
        Body(stringResource(R.string.about_how))
        Body(stringResource(R.string.about_keep_running))
        OutlinedButton(onClick = onBatterySettings, modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight)) {
            Text(stringResource(R.string.action_battery_settings), style = MaterialTheme.typography.titleMedium)
        }

        Section(stringResource(R.string.about_privacy_title))
        Body(stringResource(R.string.about_privacy))

        Section(stringResource(R.string.about_credits_title))
        Body(stringResource(R.string.about_credits))

        Section(stringResource(R.string.about_licences_title))
        Body(stringResource(R.string.about_licences_intro))
        state.licences.forEach { Body("${it.component}: ${it.licence}") }
        LinkRow(stringResource(R.string.action_read_licence), onReadLicence)

        if (state.testerTools) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Section(stringResource(R.string.about_testers_title))
            Body(stringResource(R.string.about_testers))
            val trace = state.trace
            OutlinedButton(
                onClick = onRecord,
                enabled = trace !is TraceState.Recording,
                modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight),
            ) {
                Text(stringResource(R.string.action_record_trace), style = MaterialTheme.typography.titleMedium)
            }
            val status = when (trace) {
                TraceState.Idle -> null
                is TraceState.Recording -> stringResource(R.string.trace_recording, trace.secondsLeft)
                is TraceState.Recorded -> stringResource(R.string.trace_recorded, trace.samples, trace.perSecond, g1(trace.peakG))
                TraceState.Saved -> stringResource(R.string.trace_saved)
                TraceState.NotSaved -> stringResource(R.string.trace_not_saved)
            }
            if (status != null) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (trace is TraceState.Recorded) {
                OutlinedButton(onClick = onSave, modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight)) {
                    Text(stringResource(R.string.action_save_trace), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun LicenceScreen(text: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LinkRow("‹ " + stringResource(R.string.action_back), onBack, chevron = false)
        Text(
            text = stringResource(R.string.licence_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Body(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
