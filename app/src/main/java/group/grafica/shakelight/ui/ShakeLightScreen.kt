package group.grafica.shakelight.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import group.grafica.shakelight.R
import group.grafica.shakelight.detect.ShakeDetector
import group.grafica.shakelight.ui.theme.ShakeLightTheme
import java.util.Locale

data class ScreenState(
    val detecting: Boolean = false,
    val torchOn: Boolean = false,
    val hasFlash: Boolean = true,
    val hasProximity: Boolean = true,
    val thresholdG: Double = ShakeDetector.DEFAULT_THRESHOLD_G,
    val calibrated: Boolean = false,
    val pocketGuard: Boolean = true,
    val notificationsDenied: Boolean = false,
    /** False while Android may stop or not restart detection to save battery (Commission 2440). */
    val batteryExempt: Boolean = true,
)

/** Every target is at least 56 dp high, above the 48 dp minimum; the instrumented test checks it. */
internal val TargetHeight = 56.dp

internal fun g1(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

@Composable
fun ShakeLightScreen(
    state: ScreenState,
    onToggleDetection: () -> Unit,
    onToggleTorch: () -> Unit,
    onCalibrate: () -> Unit,
    onAbout: () -> Unit,
    onPocketGuard: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onBattery: () -> Unit = {},
    onLog: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )

        Column(
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(if (state.detecting) R.string.status_detecting_on else R.string.status_detecting_off),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(
                    when {
                        !state.hasFlash -> R.string.status_no_flash
                        state.torchOn -> R.string.status_torch_on
                        else -> R.string.status_torch_off
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = stringResource(R.string.how_it_works),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Detection is a switch (Commission 2440): the first launch's one button started it, so here it is on or off.
        SwitchRow(
            title = stringResource(R.string.detection_switch),
            description = null,
            checked = state.detecting,
            enabled = true,
            onChange = { onToggleDetection() },
        )
        // The screen's one call to action ("max of two mobile CTAs" in the checklist).
        OutlinedButton(
            onClick = onToggleTorch,
            enabled = state.hasFlash,
            modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight),
        ) {
            Text(
                stringResource(if (state.torchOn) R.string.action_torch_off else R.string.action_torch_on),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (state.notificationsDenied) {
            Text(
                text = stringResource(R.string.notifications_denied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!state.batteryExempt) {
            Text(
                text = stringResource(R.string.battery_not_exempt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinkRow(stringResource(R.string.action_battery_allow), onBattery)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Text(
            text = stringResource(
                if (state.calibrated) R.string.calibrated_at else R.string.calibrated_default,
                g1(state.thresholdG),
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        LinkRow(stringResource(R.string.action_calibrate), onCalibrate)

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        SwitchRow(
            title = stringResource(R.string.pocket_guard_title),
            description = stringResource(
                if (state.hasProximity) R.string.pocket_guard_description else R.string.pocket_guard_unavailable,
            ),
            checked = state.pocketGuard && state.hasProximity,
            enabled = state.hasProximity,
            onChange = onPocketGuard,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        LinkRow(stringResource(R.string.action_shake_log), onLog)
        LinkRow(stringResource(R.string.action_about), onAbout)
    }
}

/** A full-width row that is one switch: the whole row toggles, and TalkBack reads it as a switch. */
@Composable
internal fun SwitchRow(title: String, description: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TargetHeight)
            .toggleable(value = checked, enabled = enabled, onValueChange = onChange, role = Role.Switch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A full-width row that opens another screen: a list item, not a call to action. */
@Composable
internal fun LinkRow(text: String, onClick: () -> Unit, chevron: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TargetHeight)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (chevron) Text(text = "›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Preview(showBackground = true)
@Composable
private fun ScreenPreview() {
    ShakeLightTheme(dark = true) {
        ShakeLightScreen(ScreenState(), {}, {}, {}, {}, {})
    }
}
