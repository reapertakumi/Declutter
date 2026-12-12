package com.swipeclean

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Tone {
    val Night = Color(0xFF141418)   // background
    val Slate = Color(0xFF1E1E24)   // surfaces
    val Raise = Color(0xFF2A2A32)   // tracks, chips
    val Lilac = Color(0xFFC9C6FF)   // primary action, progress
    val LilacInk = Color(0xFF23214A) // text on lilac
    val Mist = Color(0xFFF3F3F6)    // primary text
    val Fog = Color(0xFF9A9AA6)     // secondary text
    val Grease = Color(0xFFFF5C61)  // delete mark
    val Pick = Color(0xFF45D98F)    // keep mark
}

/** Only for the hand-drawn swipe marks. */
val Marker = FontFamily(Font(R.font.permanent_marker))

private val Sans = FontFamily.Default
private val type = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1.2).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun DeclutterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Tone.Lilac, onPrimary = Tone.LilacInk,
            background = Tone.Night, onBackground = Tone.Mist,
            surface = Tone.Night, onSurface = Tone.Mist, onSurfaceVariant = Tone.Fog,
            surfaceContainerLow = Tone.Slate, surfaceContainer = Tone.Slate,
            surfaceContainerHigh = Tone.Slate, surfaceContainerHighest = Tone.Raise,
            error = Tone.Grease,
        ),
        typography = type,
        content = content,
    )
}
