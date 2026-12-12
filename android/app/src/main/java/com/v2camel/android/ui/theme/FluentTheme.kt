package com.v2camel.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2camel.android.data.model.ThemePreference

@Immutable
data class FluentColorTokens(
    val isDark: Boolean,
    val neutralBackground1: Color,
    val neutralBackground2: Color,
    val neutralBackground3: Color,
    val neutralBackground4: Color,
    val neutralForeground1: Color,
    val neutralForeground2: Color,
    val neutralForeground3: Color,
    val neutralForegroundDisabled: Color,
    val neutralStroke1: Color,
    val neutralStroke2: Color,
    val brandBackground1: Color,
    val brandBackgroundPressed: Color,
    val brandTintBackground: Color,
    val brandForeground1: Color,
    val brandForegroundOnBrand: Color,
    val statusSuccessBg: Color,
    val statusSuccessFg: Color,
    val statusWarningBg: Color,
    val statusWarningFg: Color,
    val statusDangerBg: Color,
    val statusDangerFg: Color,
    val connectedCardBg: Color,
    val connectedCardBorder: Color,
    val telemetryDownload: Color,
    val telemetryUpload: Color,
    val telemetryDirect: Color,
    val telemetryBlocked: Color,
    val camelBodyConnected: Color,
    val camelBodyConnecting: Color,
    val camelBodyIdle: Color,
    val camelDuneTint: Color,
)

val LightFluentColors = FluentColorTokens(
    isDark = false,
    neutralBackground1 = Color(0xFFFFFFFF),
    neutralBackground2 = Color(0xFFF7F8FA),
    neutralBackground3 = Color(0xFFF0F2F5),
    neutralBackground4 = Color(0xFFE6E9EE),
    neutralForeground1 = Color(0xFF1F2328),
    neutralForeground2 = Color(0xFF424A53),
    neutralForeground3 = Color(0xFF656D76),
    neutralForegroundDisabled = Color(0xFFBDBDBD),
    neutralStroke1 = Color(0xFFD0D7DE),
    neutralStroke2 = Color(0xFFE4E8EE),
    brandBackground1 = Color(0xFF0078D4),
    brandBackgroundPressed = Color(0xFF005A9E),
    brandTintBackground = Color(0xFFEBF5FF),
    brandForeground1 = Color(0xFF0067B8),
    brandForegroundOnBrand = Color(0xFFFFFFFF),
    statusSuccessBg = Color(0xFFECF9EE),
    statusSuccessFg = Color(0xFF107C10),
    statusWarningBg = Color(0xFFFFF6EB),
    statusWarningFg = Color(0xFFBC4B09),
    statusDangerBg = Color(0xFFFDF1F2),
    statusDangerFg = Color(0xFFC50F1F),
    connectedCardBg = Color(0xFFF1FBF2),
    connectedCardBorder = Color(0xFFB7E4BD),
    telemetryDownload = Color(0xFF0078D4),
    telemetryUpload = Color(0xFF038387),
    telemetryDirect = Color(0xFF8764B8),
    telemetryBlocked = Color(0xFFC50F1F),
    camelBodyConnected = Color(0xFF0078D4),
    camelBodyConnecting = Color(0xFFD97706),
    camelBodyIdle = Color(0xFF8C7A6B),
    camelDuneTint = Color(0xFFEAE3D9),
)

val DarkFluentColors = FluentColorTokens(
    isDark = true,
    neutralBackground1 = Color(0xFF1F2124),
    neutralBackground2 = Color(0xFF141618),
    neutralBackground3 = Color(0xFF282B30),
    neutralBackground4 = Color(0xFF33373D),
    neutralForeground1 = Color(0xFFF5F7FA),
    neutralForeground2 = Color(0xFFD0D5DC),
    neutralForeground3 = Color(0xFF9AA2AC),
    neutralForegroundDisabled = Color(0xFF5C636B),
    neutralStroke1 = Color(0xFF4A5058),
    neutralStroke2 = Color(0xFF31363D),
    brandBackground1 = Color(0xFF2886DE),
    brandBackgroundPressed = Color(0xFF1A6BB8),
    brandTintBackground = Color(0xFF132C44),
    brandForeground1 = Color(0xFF62AEFA),
    brandForegroundOnBrand = Color(0xFFFFFFFF),
    statusSuccessBg = Color(0xFF112C15),
    statusSuccessFg = Color(0xFF54C75C),
    statusWarningBg = Color(0xFF33200B),
    statusWarningFg = Color(0xFFF59E0B),
    statusDangerBg = Color(0xFF3A1217),
    statusDangerFg = Color(0xFFF87171),
    connectedCardBg = Color(0xFF17271B),
    connectedCardBorder = Color(0xFF284D30),
    telemetryDownload = Color(0xFF479EF5),
    telemetryUpload = Color(0xFF4FD1C5),
    telemetryDirect = Color(0xFFB4A0FF),
    telemetryBlocked = Color(0xFFF87171),
    camelBodyConnected = Color(0xFF479EF5),
    camelBodyConnecting = Color(0xFFF59E0B),
    camelBodyIdle = Color(0xFF9C8D7E),
    camelDuneTint = Color(0xFF272A30),
)

/**
 * "Shotori" — Warm Desert & Camel Fluent 2 palette inspired by golden dunes,
 * camel-saddle terracotta, and oasis green.
 */
val ShotoriFluentColors = FluentColorTokens(
    isDark = false,
    neutralBackground1 = Color(0xFFFFFDF8),
    neutralBackground2 = Color(0xFFF9F2E7),
    neutralBackground3 = Color(0xFFF1E5D3),
    neutralBackground4 = Color(0xFFE7D6BE),
    neutralForeground1 = Color(0xFF2D1E12),
    neutralForeground2 = Color(0xFF57402D),
    neutralForeground3 = Color(0xFF7D634B),
    neutralForegroundDisabled = Color(0xFFC2B29F),
    neutralStroke1 = Color(0xFFD5BF9F),
    neutralStroke2 = Color(0xFFE7D8C2),
    brandBackground1 = Color(0xFFB86B28),
    brandBackgroundPressed = Color(0xFF94521A),
    brandTintBackground = Color(0xFFF8EBDD),
    brandForeground1 = Color(0xFF9E561B),
    brandForegroundOnBrand = Color(0xFFFFFBF5),
    statusSuccessBg = Color(0xFFEAF5EB),
    statusSuccessFg = Color(0xFF237A32),
    statusWarningBg = Color(0xFFFFF2DF),
    statusWarningFg = Color(0xFFC2640A),
    statusDangerBg = Color(0xFFFCEEEB),
    statusDangerFg = Color(0xFFB83227),
    connectedCardBg = Color(0xFFEEF7EC),
    connectedCardBorder = Color(0xFFB5DBB4),
    telemetryDownload = Color(0xFFB86B28),
    telemetryUpload = Color(0xFF2E7D6F),
    telemetryDirect = Color(0xFF8C5A3C),
    telemetryBlocked = Color(0xFFB83227),
    camelBodyConnected = Color(0xFF2E7D32),
    camelBodyConnecting = Color(0xFFD4801E),
    camelBodyIdle = Color(0xFFC18A46),
    camelDuneTint = Color(0xFFE5CFAF),
)

@Immutable
data class FluentTypographyTokens(
    val display: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp
    ),
    val title1: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp
    ),
    val title2: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp
    ),
    val subtitle1: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp
    ),
    val body1Strong: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp
    ),
    val body1: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp
    ),
    val caption1Strong: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp
    ),
    val caption1: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp
    ),
    val caption2: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp
    ),
    val numericLarge: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    ),
    val numericSmall: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
)

val LocalFluentColors = staticCompositionLocalOf { LightFluentColors }
val LocalFluentTypography = staticCompositionLocalOf { FluentTypographyTokens() }

object FluentTheme {
    val colors: FluentColorTokens
        @Composable @ReadOnlyComposable get() = LocalFluentColors.current

    val typography: FluentTypographyTokens
        @Composable @ReadOnlyComposable get() = LocalFluentTypography.current
}

@Composable
fun V2CamelFluentTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit,
) {
    val fluentColors = when (themePreference) {
        ThemePreference.SYSTEM -> if (isSystemInDarkTheme()) DarkFluentColors else LightFluentColors
        ThemePreference.DARK -> DarkFluentColors
        ThemePreference.LIGHT -> LightFluentColors
        ThemePreference.SHOTORI -> ShotoriFluentColors
    }
    val fluentTypo = FluentTypographyTokens()

    val materialColors = if (fluentColors.isDark) {
        darkColorScheme(
            primary = fluentColors.brandBackground1,
            onPrimary = fluentColors.brandForegroundOnBrand,
            background = fluentColors.neutralBackground2,
            onBackground = fluentColors.neutralForeground1,
            surface = fluentColors.neutralBackground1,
            onSurface = fluentColors.neutralForeground1,
            surfaceVariant = fluentColors.neutralBackground3,
            onSurfaceVariant = fluentColors.neutralForeground2,
            outline = fluentColors.neutralStroke1,
            error = fluentColors.statusDangerFg,
        )
    } else {
        lightColorScheme(
            primary = fluentColors.brandBackground1,
            onPrimary = fluentColors.brandForegroundOnBrand,
            background = fluentColors.neutralBackground2,
            onBackground = fluentColors.neutralForeground1,
            surface = fluentColors.neutralBackground1,
            onSurface = fluentColors.neutralForeground1,
            surfaceVariant = fluentColors.neutralBackground3,
            onSurfaceVariant = fluentColors.neutralForeground2,
            outline = fluentColors.neutralStroke1,
            error = fluentColors.statusDangerFg,
        )
    }

    CompositionLocalProvider(
        LocalFluentColors provides fluentColors,
        LocalFluentTypography provides fluentTypo,
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = Typography(
                titleLarge = fluentTypo.title1,
                titleMedium = fluentTypo.title2,
                bodyLarge = fluentTypo.body1,
                bodyMedium = fluentTypo.body1,
                labelMedium = fluentTypo.caption1Strong,
            ),
            shapes = Shapes(
                small = RoundedCornerShape(4.dp),
                medium = RoundedCornerShape(8.dp),
                large = RoundedCornerShape(12.dp),
            ),
            content = content,
        )
    }
}
