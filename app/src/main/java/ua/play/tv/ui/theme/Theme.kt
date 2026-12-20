package ua.play.tv.ui.theme

import android.app.UiModeManager
import android.content.res.Configuration
import android.content.pm.PackageManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object UaColors {
    val Bg = Color(0xFF0E141C)
    val Sidebar = Color(0xFF101821)
    val Surface = Color(0xFF1B2838)
    val SurfaceHi = Color(0xFF22364D)
    val Accent = Color(0xFF22D3EE)
    val OnAccent = Color(0xFF0E141C)
    val Text = Color(0xFFF3F5FA)
    val TextDim = Color(0xFFA3ABBE)
    val Good = Color(0xFF7DE3A6)
    val Star = Color(0xFFFFDD00)
    val FlagBlue = Color(0xFF0057B8)
    val FlagYellow = Color(0xFFFFDD00)
    val Scrim = Color(0xCC0E141C)
}

/** ТВ керується пультом, планшет і телефон дотиком. Від цього залежить розмітка. */
enum class FormFactor(val textScale: Float, val sizeScale: Float) {
    TV(1.25f, 1.25f),
    TABLET(0.85f, 0.85f),
    PHONE(0.9f, 0.9f),
}

val LocalFormFactor = compositionLocalOf { FormFactor.PHONE }

@Composable
fun rememberFormFactor(): FormFactor {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    return remember(config) {
        val uiMode = context.getSystemService(UiModeManager::class.java)
        val isTv = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        when {
            isTv -> FormFactor.TV
            config.smallestScreenWidthDp >= 600 -> FormFactor.TABLET
            else -> FormFactor.PHONE
        }
    }
}

/** Розмір шрифту з урахуванням пристрою. */
@Composable
fun fs(base: Float): TextUnit = (base * LocalFormFactor.current.textScale).sp

/** Розмір елементів з урахуванням пристрою. */
@Composable
fun sz(base: Float): Dp = (base * LocalFormFactor.current.sizeScale).dp

val FormFactor.isTv: Boolean get() = this == FormFactor.TV

@Composable
fun UaTheme(content: @Composable () -> Unit) {
    val form = rememberFormFactor()
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = UaColors.Accent,
            onPrimary = UaColors.OnAccent,
            background = UaColors.Bg,
            onBackground = UaColors.Text,
            surface = UaColors.Surface,
            onSurface = UaColors.Text,
            surfaceVariant = UaColors.SurfaceHi,
            onSurfaceVariant = UaColors.TextDim,
        ),
    ) {
        CompositionLocalProvider(LocalFormFactor provides form, content = content)
    }
}
