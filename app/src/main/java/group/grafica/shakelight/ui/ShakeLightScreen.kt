package group.grafica.shakelight.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import group.grafica.shakelight.detect.Sensitivity
import group.grafica.shakelight.ui.theme.ShakeLightTheme

data class ScreenState(
    val detecting: Boolean = false,
    val torchOn: Boolean = false,
    val hasFlash: Boolean = true,
    val hasProximity: Boolean = true,
    val sensitivity: Sensitivity = Sensitivity.DEFAULT,
    val pocketGuard: Boolean = true,
    val notificationsDenied: Boolean = false,
)

/** Every target is at least 56 dp high, above the 48 dp minimum; the instrumented test checks it. */
private val TargetHeight = 56.dp

@Composable
fun ShakeLightScreen(
    state: ScreenState,
    onToggleDetection: () -> Unit,
    onToggleTorch: () -> Unit,
    onSensitivity: (Sensitivity) -> Unit,
    onPocketGuard: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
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

        // The screen's two calls to action, no more (the checklist's "max of two mobile CTAs").
        Button(
            onClick = onToggleDetection,
            modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight),
        ) {
            Text(
                stringResource(if (state.detecting) R.string.action_stop_detection else R.string.action_start_detection),
                style = MaterialTheme.typography.titleMedium,
            )
        }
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

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Text(
            text = stringResource(R.string.sensitivity_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Column(Modifier.selectableGroup()) {
            Sensitivity.entries.forEach { level ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TargetHeight)
                        .selectable(
                            selected = state.sensitivity == level,
                            onClick = { onSensitivity(level) },
                            role = Role.RadioButton,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.sensitivity == level, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(level.label()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TargetHeight)
                .toggleable(
                    value = state.pocketGuard && state.hasProximity,
                    enabled = state.hasProximity,
                    onValueChange = onPocketGuard,
                    role = Role.Switch,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = stringResource(R.string.pocket_guard_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(
                        if (state.hasProximity) R.string.pocket_guard_description else R.string.pocket_guard_unavailable,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.pocketGuard && state.hasProximity,
                onCheckedChange = null,
                enabled = state.hasProximity,
            )
        }
    }
}

private fun Sensitivity.label(): Int = when (this) {
    Sensitivity.LOW -> R.string.sensitivity_low
    Sensitivity.MEDIUM -> R.string.sensitivity_medium
    Sensitivity.HIGH -> R.string.sensitivity_high
    Sensitivity.VERY_HIGH -> R.string.sensitivity_very_high
}

@Preview(showBackground = true)
@Composable
private fun ScreenPreview() {
    ShakeLightTheme(dark = true) {
        ShakeLightScreen(ScreenState(), {}, {}, {}, {})
    }
}
