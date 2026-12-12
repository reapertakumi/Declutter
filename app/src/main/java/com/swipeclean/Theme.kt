package com.swipeclean

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// "Light table" palette: sorting prints with a grease pencil.
object Ink {
    val Lighttable = Color(0xFFE8EDF1)  // cool backlit surface
    val Ink = Color(0xFF17233B)         // primary text
    val Print = Color(0xFFFFFFFF)       // photo print border
    val Grease = Color(0xFFD7263D)      // delete mark
    val Pick = Color(0xFF1F7A5A)        // keep mark
    val Graphite = Color(0xFF5C6676)    // secondary text
    val Rule = Color(0xFFCBD3DB)        // separators, empty frames
}

val Grotesk = FontFamily(
    Font(R.font.familjen_regular, FontWeight.Normal),
    Font(R.font.familjen_semibold, FontWeight.SemiBold),
    Font(R.font.familjen_bold, FontWeight.Bold),
)
val Marker = FontFamily(Font(R.font.permanent_marker))

// Type scale built on a 4:3 ratio from a 16sp body.
private val typography = Typography(
    displaySmall = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 40.sp, letterSpacing = (-1).sp),
    headlineSmall = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.5).sp),
    titleMedium = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 26.sp),
    bodyLarge = TextStyle(fontFamily = Grotesk, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Grotesk, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    labelMedium = TextStyle(fontFamily = Grotesk, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun DeclutterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink.Ink, onPrimary = Ink.Print,
            background = Ink.Lighttable, onBackground = Ink.Ink,
            surface = Ink.Print, onSurface = Ink.Ink,
            surfaceContainerLow = Ink.Print,
            error = Ink.Grease,
        ),
        typography = typography,
        content = content,
    )
}
