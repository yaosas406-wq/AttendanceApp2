package com.attendance.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** هوية المؤسسة (من الشعار): الأحمر والرمادي على الأبيض */
object Brand {
    const val NAME = "مؤسسة عبدالله صالح الذفيف"
    val Red = Color(0xFFCE2127)
    val RedDeep = Color(0xFFA3161B)
    val Dark = Color(0xFF58595B)
    val Darker = Color(0xFF2F3032)
    val Bg = Color(0xFFF5F5F6)
    val Ok = Color(0xFF1E8E5A)
    val Warn = Color(0xFFE08A00)
    val Bad = Color(0xFFC62828)
    val Muted = Color(0xFF6E6F72)
}

/** لون لكل مكان عمل: المخزن، الفرع الأول، الفرع الثاني */
val PlaceColors = listOf(Color(0xFF58595B), Color(0xFF1B7F79), Color(0xFF9A6700))

val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold)
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val t = Typography()
    val typo = Typography(
        headlineMedium = t.headlineMedium.copy(fontFamily = Tajawal),
        headlineSmall = t.headlineSmall.copy(fontFamily = Tajawal),
        titleLarge = t.titleLarge.copy(fontFamily = Tajawal),
        titleMedium = t.titleMedium.copy(fontFamily = Tajawal),
        titleSmall = t.titleSmall.copy(fontFamily = Tajawal),
        bodyLarge = t.bodyLarge.copy(fontFamily = Tajawal),
        bodyMedium = t.bodyMedium.copy(fontFamily = Tajawal),
        bodySmall = t.bodySmall.copy(fontFamily = Tajawal),
        labelLarge = t.labelLarge.copy(fontFamily = Tajawal),
        labelMedium = t.labelMedium.copy(fontFamily = Tajawal),
        labelSmall = t.labelSmall.copy(fontFamily = Tajawal)
    )
    val colors = lightColorScheme(
        primary = Brand.Red, onPrimary = Color.White,
        secondary = Brand.Dark, onSecondary = Color.White,
        background = Brand.Bg, surface = Color.White,
        surfaceVariant = Color(0xFFECECED), onSurface = Brand.Darker
    )
    MaterialTheme(colorScheme = colors, typography = typo, content = content)
}
