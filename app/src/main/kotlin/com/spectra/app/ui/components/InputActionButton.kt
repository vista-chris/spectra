package com.spectra.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.spectra.app.R
import com.spectra.designsystem.components.SpectraButton
import com.spectra.designsystem.components.SpectraButtonStyle
import com.spectra.model.EnginePhase
import com.spectra.model.EngineStatus

/**
 * One truthful primary action for every input state. Permission UI belongs to the caller; this
 * composable only describes what the next tap will do.
 */
@Composable
fun InputActionButton(
    engine: EngineStatus,
    permissionGranted: Boolean,
    permissionDenied: Boolean,
    onStartOrRequest: () -> Unit,
    onStop: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        engine.phase == EnginePhase.STARTING || engine.isRunning -> {
            SpectraButton(
                text = stringResource(R.string.action_stop_input),
                onClick = onStop,
                modifier = modifier,
                style = SpectraButtonStyle.Secondary,
            )
        }

        engine.phase == EnginePhase.UNAVAILABLE -> {
            SpectraButton(
                text = stringResource(R.string.action_engine_unavailable),
                onClick = {},
                modifier = modifier,
                style = SpectraButtonStyle.Secondary,
                enabled = false,
            )
        }

        !permissionGranted && permissionDenied -> {
            SpectraButton(
                text = stringResource(R.string.action_open_settings),
                onClick = onOpenAppSettings,
                modifier = modifier,
                style = SpectraButtonStyle.Secondary,
            )
        }

        !permissionGranted -> {
            SpectraButton(
                text = stringResource(R.string.action_enable_mic),
                onClick = onStartOrRequest,
                modifier = modifier,
            )
        }

        engine.phase == EnginePhase.ERROR -> {
            SpectraButton(
                text = stringResource(R.string.action_try_again),
                onClick = onStartOrRequest,
                modifier = modifier,
                style = SpectraButtonStyle.Secondary,
            )
        }

        else -> {
            SpectraButton(
                text = stringResource(R.string.action_start_input),
                onClick = onStartOrRequest,
                modifier = modifier,
            )
        }
    }
}
