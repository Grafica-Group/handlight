package group.grafica.shakelight.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import group.grafica.shakelight.detect.ShakeDetector

/** What the calibration screen shows; MainActivity feeds the accelerometer to a Calibrator and fills it. */
data class CalibrationState(
    val phase: Phase = Phase.WAITING,
    val highestG: Double = 0.0,
    val thresholdG: Double = ShakeDetector.DEFAULT_THRESHOLD_G,
    val peaksG: Pair<Double, Double> = 0.0 to 0.0,
    val alreadyCalibrated: Boolean = false,
    /** This phone's floor, from SensorFit: 2.0 g, or lower on a narrow accelerometer (Commission 2440). */
    val floorG: Double = ShakeDetector.FLOOR_G,
) {
    enum class Phase { WAITING, ONE_STRIKE, NO_THRESHOLD, DONE, NO_SENSOR }
}

/** Below this the screen keeps saying «waiting»; above it and under the floor, «strike a little harder». */
private const val HARDER_FROM_G = 1.3

@Composable
fun CalibrationScreen(
    state: CalibrationState,
    onDone: () -> Unit,
    onAgain: () -> Unit,
    onSkip: () -> Unit,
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
            text = stringResource(R.string.calibrate_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.calibrate_instructions),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val status = when (state.phase) {
            CalibrationState.Phase.DONE -> stringResource(
                R.string.calibrate_done,
                g1(state.peaksG.first),
                g1(state.peaksG.second),
                g1(state.thresholdG),
            )
            CalibrationState.Phase.ONE_STRIKE -> stringResource(R.string.calibrate_one_strike)
            CalibrationState.Phase.NO_THRESHOLD -> stringResource(R.string.calibrate_no_threshold)
            CalibrationState.Phase.NO_SENSOR -> stringResource(R.string.calibrate_no_sensor)
            CalibrationState.Phase.WAITING ->
                if (state.highestG >= HARDER_FROM_G && state.highestG < state.floorG) {
                    stringResource(R.string.calibrate_harder, g1(state.highestG), g1(state.floorG))
                } else {
                    stringResource(R.string.calibrate_waiting)
                }
        }
        Text(
            text = status,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (state.phase == CalibrationState.Phase.DONE) {
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight)) {
                Text(stringResource(R.string.action_calibrate_done), style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(onClick = onAgain, modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight)) {
                Text(stringResource(R.string.action_calibrate_again), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            OutlinedButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().heightIn(min = TargetHeight)) {
                Text(
                    stringResource(if (state.alreadyCalibrated) R.string.action_calibrate_keep else R.string.action_calibrate_skip),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
