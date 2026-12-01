package com.larvey.azuracastplayer.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.larvey.azuracastplayer.db.settings.SettingsViewModel
import com.larvey.azuracastplayer.db.settings.SettingsViewModel.SettingsModelProvider
import com.larvey.azuracastplayer.db.settings.ThemeTypes

private val lightScheme = lightColorScheme(
  primary = Color(0xFF6225DA),
  onPrimary = Color.White,
  secondary = Color(0xFF1C00FF),
  onSecondary = Color.White,
  tertiary = Color(0xFFF200FF),
  onTertiary = Color.White,
  background = Color(0xFFF4F0FF),
  onBackground = Color(0xFF171126),
  surface = Color(0xFFF8F6FF),
  onSurface = Color(0xFF171126),
  surfaceVariant = Color(0xFFE6DFFF),
  onSurfaceVariant = Color(0xFF51466A),
  outline = Color(0xFF8F7BAF),
  outlineVariant = Color(0xFFD4C8EB),
  surfaceContainerLowest = Color.White,
  surfaceContainerLow = Color(0xFFF1ECFA),
  surfaceContainer = Color(0xFFECE5F8),
  surfaceContainerHigh = Color(0xFFE2D9F2),
  surfaceContainerHighest = Color(0xFFD8CDEA)
)

private val darkScheme = darkColorScheme(
  primary = Color(0xFF00F7FF),
  onPrimary = Color(0xFF001719),
  primaryContainer = Color(0xFF004D55),
  onPrimaryContainer = Color(0xFFB7FBFF),
  secondary = Color(0xFF8EA0FF),
  onSecondary = Color(0xFF10144A),
  secondaryContainer = Color(0xFF1C00FF),
  onSecondaryContainer = Color.White,
  tertiary = Color(0xFFF200FF),
  onTertiary = Color(0xFF2C0031),
  tertiaryContainer = Color(0xFF6225DA),
  onTertiaryContainer = Color.White,
  background = Color(0xFF080712),
  onBackground = Color(0xFFF4F0FF),
  surface = Color(0xFF0D0B19),
  onSurface = Color(0xFFF4F0FF),
  surfaceVariant = Color(0xFF211A34),
  onSurfaceVariant = Color(0xFFD1C4E8),
  outline = Color(0xFF8D79B3),
  outlineVariant = Color(0xFF3B2D57),
  surfaceContainerLowest = Color(0xFF05040A),
  surfaceContainerLow = Color(0xFF100D1C),
  surfaceContainer = Color(0xFF151122),
  surfaceContainerHigh = Color(0xFF1D1730),
  surfaceContainerHighest = Color(0xFF281F3C)
)

@Composable
fun AzuraCastPlayerTheme(
  content: @Composable () -> Unit
) {
  val model: SettingsViewModel = viewModel(factory = SettingsModelProvider.Factory)
  val isDynamic = model.isDynamic.collectAsState().value
  val isDarkTheme = when (model.themeType.collectAsState().value) {
    ThemeTypes.SYSTEM -> isSystemInDarkTheme()
    ThemeTypes.LIGHT -> false
    ThemeTypes.DARK -> true
  }
  val colorScheme = when {
    isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (isDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }

    isDarkTheme -> darkScheme
    else -> lightScheme
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as Activity).window
      window.statusBarColor = Color.Transparent.toArgb()
      WindowCompat.getInsetsController(
        window,
        view
      ).isAppearanceLightStatusBars = !isDarkTheme
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content
  )
}