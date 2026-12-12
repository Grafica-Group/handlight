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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import group.grafica.shakelight.R
import group.grafica.shakelight.shakelog.ShakeLog
import group.grafica.shakelight.shakelog.ShakeLogEntry
import java.text.SimpleDateFormat
import java.util.Date

/** What the export did, for the screen. */
enum class ExportState { IDLE, SAVED, NOT_SAVED }

/** How many of the newest rows the screen lists; the export carries them all. */
internal const val LOG_ROWS_SHOWN = 50

/**
 * The on-phone shake log (Commission 2440): a summary, the newest detections first, and «Export as CSV», which
 * goes through the system's file picker to wherever the user chooses.
 */
@Composable
fun ShakeLogScreen(
    entries: List<ShakeLogEntry>,
    export: ExportState,
    onExport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = ShakeLog.summary(entries)
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(locale) { SimpleDateFormat("d MMM HH:mm:ss", locale) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LinkRow("‹ " + stringResource(R.string.action_back), onBack, chevron = false)
        Text(
            text = stringResource(R.string.log_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.log_summary, s.fires, s.toggled, s.notAShake, s.refused),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(R.string.log_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onExport,
            enabled = entries.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight),
        ) {
            Text(stringResource(R.string.action_export_log), style = MaterialTheme.typography.titleMedium)
        }
        when (export) {
            ExportState.SAVED -> Text(stringResource(R.string.log_exported), color = MaterialTheme.colorScheme.onBackground)
            ExportState.NOT_SAVED -> Text(stringResource(R.string.log_not_exported), color = MaterialTheme.colorScheme.onBackground)
            ExportState.IDLE -> Unit
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.log_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        entries.asReversed().take(LOG_ROWS_SHOWN).forEach { e ->
            val what = when {
                e.kind == ShakeLogEntry.REFUSED -> stringResource(R.string.log_row_refused)
                e.notAShake -> stringResource(R.string.log_row_not_a_shake)
                e.toggled && e.torchOn == true -> stringResource(R.string.notification_last_on)
                e.toggled -> stringResource(R.string.notification_last_off)
                else -> stringResource(R.string.notification_last_not_toggled)
            }
            Text(
                text = stringResource(R.string.log_row, time.format(Date(e.timeMillis)), g1(e.peakG), what),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
