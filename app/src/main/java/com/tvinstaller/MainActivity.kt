package com.tvinstaller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.tvinstaller.ui.screens.HomeScreen
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.TVInstallerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TVInstallerTheme(ThemeMode.from(AppGraph.prefs.themeMode)) {
                HomeScreen()
            }
        }
    }
}
