package com.spectra.app.navigation

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.spectra.app.R
import com.spectra.designsystem.icons.SpectraIcons

enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @StringRes val railLabelRes: Int,
) {
    HOME("home", R.string.nav_home, R.string.nav_home),
    MEASUREMENTS("measurements", R.string.nav_analyze, R.string.nav_analyze),
    SESSIONS("sessions", R.string.nav_sessions, R.string.nav_sessions),
    SETTINGS("settings", R.string.nav_settings, R.string.nav_settings),
    ;

    companion object {
        val routes: Set<String> = entries.mapTo(mutableSetOf()) { it.route }

        fun fromRoute(route: String?): TopLevelDestination? =
            entries.firstOrNull { it.route == route }
    }
}

@Composable
fun TopLevelDestination.icon(): ImageVector = when (this) {
    TopLevelDestination.HOME -> SpectraIcons.Home
    TopLevelDestination.MEASUREMENTS -> SpectraIcons.Analyze
    TopLevelDestination.SESSIONS -> SpectraIcons.Sessions
    TopLevelDestination.SETTINGS -> SpectraIcons.Settings
}
