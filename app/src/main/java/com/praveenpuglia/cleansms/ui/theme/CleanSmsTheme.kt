package com.praveenpuglia.cleansms.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.praveenpuglia.cleansms.AppSettings
import com.praveenpuglia.cleansms.R

@Composable
fun CleanSmsTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Material You is always available on minSdk 33.
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val fontFamily = when (AppSettings.getFontFamily(context)) {
        AppSettings.FontFamily.SANS_SERIF -> GoogleSansFlex
        AppSettings.FontFamily.MONOSPACE -> GoogleSansCode
        AppSettings.FontFamily.SYSTEM -> FontFamily.SansSerif
    }

    MaterialExpressiveTheme(
        colorScheme = colors,
        // Springy, slightly overshooting motion for every component and for our own animations
        motionScheme = MotionScheme.expressive(),
        shapes = Shapes(),
        typography = Typography().withEmphasis().withFontFamily(fontFamily),
        content = content,
    )
}

/**
 * Both bundled fonts are variable (a wght axis). One Font per weight drives that axis, so Medium and Bold
 * render as the real weights instead of Android synthesizing bold from the regular glyphs.
 */
private fun variableFamily(resId: Int, weights: IntRange) = FontFamily(
    (weights step 100).map { weight ->
        Font(resId, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    },
)

val GoogleSansFlex = variableFamily(R.font.google_sans_flex, 100..900)
val GoogleSansCode = variableFamily(R.font.google_sans_code, 300..800)

/**
 * Defines every emphasized style from its regular one. A passed-in Typography() keeps emphasized styles equal to
 * the regular ones (the expressive weights live only in the theme's own default typography), so without this
 * "emphasized" text renders at regular weight. Weights here sit a step above Material's (Google Sans Flex's
 * Medium reads close to regular): Bold for display, headline, title and label, SemiBold for body.
 */
private fun Typography.withEmphasis(): Typography {
    fun androidx.compose.ui.text.TextStyle.w(weight: FontWeight) = copy(fontWeight = weight)
    val bold = FontWeight.Bold
    val semiBold = FontWeight.SemiBold
    return copy(
        displayLargeEmphasized = displayLarge.w(bold), displayMediumEmphasized = displayMedium.w(bold),
        displaySmallEmphasized = displaySmall.w(bold),
        headlineLargeEmphasized = headlineLarge.w(bold), headlineMediumEmphasized = headlineMedium.w(bold),
        headlineSmallEmphasized = headlineSmall.w(bold),
        titleLargeEmphasized = titleLarge.w(bold), titleMediumEmphasized = titleMedium.w(bold),
        titleSmallEmphasized = titleSmall.w(bold),
        bodyLargeEmphasized = bodyLarge.w(semiBold), bodyMediumEmphasized = bodyMedium.w(semiBold),
        bodySmallEmphasized = bodySmall.w(semiBold),
        labelLargeEmphasized = labelLarge.w(bold), labelMediumEmphasized = labelMedium.w(bold),
        labelSmallEmphasized = labelSmall.w(bold),
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography {
    fun androidx.compose.ui.text.TextStyle.f() = copy(fontFamily = fontFamily)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
        displayLargeEmphasized = displayLargeEmphasized.f(), displayMediumEmphasized = displayMediumEmphasized.f(),
        displaySmallEmphasized = displaySmallEmphasized.f(),
        headlineLargeEmphasized = headlineLargeEmphasized.f(), headlineMediumEmphasized = headlineMediumEmphasized.f(),
        headlineSmallEmphasized = headlineSmallEmphasized.f(),
        titleLargeEmphasized = titleLargeEmphasized.f(), titleMediumEmphasized = titleMediumEmphasized.f(),
        titleSmallEmphasized = titleSmallEmphasized.f(),
        bodyLargeEmphasized = bodyLargeEmphasized.f(), bodyMediumEmphasized = bodyMediumEmphasized.f(),
        bodySmallEmphasized = bodySmallEmphasized.f(),
        labelLargeEmphasized = labelLargeEmphasized.f(), labelMediumEmphasized = labelMediumEmphasized.f(),
        labelSmallEmphasized = labelSmallEmphasized.f(),
    )
}
