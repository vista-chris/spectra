package com.spectra.designsystem.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.spectra.designsystem.R

/**
 * Minimal icon vocabulary (Lucide, ISC): five primary destinations plus the back affordance.
 * Tool and information regions use typography and colour, not pictograms.
 */
object SpectraIcons {
    val Home: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_home)
    val Measurements: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_measurements)
    val Analyze: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_analyze)
    val Play: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_play)
    val Stop: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_stop)
    val Tools: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_tools)
    val Sessions: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_sessions)
    val Settings: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_settings)
    val ArrowLeft: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_left)
}
