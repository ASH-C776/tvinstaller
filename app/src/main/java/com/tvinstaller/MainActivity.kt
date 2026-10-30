package com.tvinstaller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.tvinstaller.ui.install.InstallScreen
import com.tvinstaller.ui.screens.HomeScreen
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.TVInstallerTheme

private enum class ScreenName { HOME, INSTALL }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TVInstallerTheme(ThemeMode.from(AppGraph.prefs.themeMode)) {
                var screen by rememberSaveable { mutableStateOf(ScreenName.HOME) }
                when (screen) {
                    ScreenName.HOME -> HomeScreen(
                        onOpenInstall = { screen = ScreenName.INSTALL },
                    )
                    ScreenName.INSTALL -> InstallScreen(
                        onBack = { screen = ScreenName.HOME },
                    )
                }
            }
        }
    }
}
