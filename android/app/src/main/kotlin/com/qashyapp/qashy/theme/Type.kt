package com.qashyapp.qashy.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R

/** Text. */
val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

/** Headings and numbers. */
val Bricolage = FontFamily(
    Font(R.font.bricolage_semibold, FontWeight.SemiBold),
    Font(R.font.bricolage_bold, FontWeight.Bold),
    Font(R.font.bricolage_extrabold, FontWeight.ExtraBold),
)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Figtree, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val plain = Typography()

private fun TextStyle.heading() = copy(fontFamily = Bricolage)

private fun TextStyle.small() = copy(fontFamily = Figtree)

/** Every style is set, so nothing of Material's own, such as a dialog, shows the phone's font. */
val QashyTypography = Typography(
    displayLarge = plain.displayLarge.heading(),
    displayMedium = plain.displayMedium.heading(),
    displaySmall = plain.displaySmall.heading(),
    headlineLarge = plain.headlineLarge.heading(),
    headlineMedium = plain.headlineMedium.heading(),
    headlineSmall = plain.headlineSmall.heading(),
    titleSmall = plain.titleSmall.small(),
    labelMedium = plain.labelMedium.small(),
    bodyLarge = text(15, 20),
    bodyMedium = text(14, 19),
    bodySmall = text(13, 18),
    labelLarge = text(15, 20, FontWeight.Bold),
    labelSmall = text(12, 16),
    titleMedium = text(16, 22, FontWeight.SemiBold),
    titleLarge = text(18, 24, FontWeight.Bold),
)

object QashyText {
    val title = TextStyle(
        fontFamily = Bricolage,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.01).em,
    )
    val number = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
}
