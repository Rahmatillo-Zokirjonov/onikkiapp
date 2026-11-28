package com.onikki.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import com.onikki.app.R
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The one face of the app: Inter (bundled, OFL) — Latin + Cyrillic, tabular digits. */
val OnIkkiFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

/** Titles use the same face, bold (no separate display serif any more). */
val OnIkkiDisplayFamily = OnIkkiFontFamily

/** Material components (text fields, chips, dialogs) use the same body face. */
val OnIkkiMaterialTypography: Typography = Typography().let { base ->
    base.copy(
        bodyLarge = base.bodyLarge.copy(fontFamily = OnIkkiFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = OnIkkiFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = OnIkkiFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = OnIkkiFontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = OnIkkiFontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = OnIkkiFontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = OnIkkiFontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = OnIkkiFontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = OnIkkiFontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = OnIkkiDisplayFamily)
    )
}

object OnIkkiType {
    val screenTitle = TextStyle(
        fontFamily = OnIkkiDisplayFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    )
    val greetingName = TextStyle(
        fontFamily = OnIkkiDisplayFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    )
    val sectionHeader = TextStyle(
        fontFamily = OnIkkiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp
    )
    val body = TextStyle(
        fontFamily = OnIkkiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp
    )
    val caption = TextStyle(
        fontFamily = OnIkkiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp
    )
    val kicker = TextStyle(
        fontFamily = OnIkkiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.06.em
    )
    val buttonLabel = TextStyle(
        fontFamily = OnIkkiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp
    )
    val amountLarge = TextStyle(
        fontFamily = OnIkkiFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = (-0.02).em
    )
}
