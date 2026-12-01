package com.nex.player

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Palet mengikuti tampilan MX Player acuan: terang, putih, aksen biru. */
object NexColors {
    val Ink = Color(0xFF262B40)
    val Muted = Color(0xFF9AA0B5)
    val Link = Color(0xFF1A56DB)
    val Accent = Color(0xFF3D8BF2)
    val Primary = Color(0xFF2E6FD8)
    val Badge = Color(0xFFF2395A)
    val Folder = Color(0xFFE3E6EC)
    val FolderSel = Color(0xFF8E9BB8)
    val RowSel = Color(0xFFEFEFEF)
    val Chip = Color(0xFFEEF0F4)
    val ChipSel = Color(0xFFDCE8FB)
    val SmallChip = Color(0xFFE9EDF5)
    val GradTop = Color(0xFFD6EAFB)
    val Divider = Color(0xFFE8EAF0)
    val IconDark = Color(0xFF3B4261)
    val Field = Color(0xFFF1F4FB)
}

private val NexScheme = lightColorScheme(
    primary = NexColors.Primary,
    onPrimary = Color.White,
    primaryContainer = NexColors.ChipSel,
    onPrimaryContainer = NexColors.Ink,
    secondary = NexColors.Accent,
    onSecondary = Color.White,
    background = Color.White,
    onBackground = NexColors.Ink,
    surface = Color.White,
    onSurface = NexColors.Ink,
    surfaceVariant = NexColors.Field,
    onSurfaceVariant = Color(0xFF8E94AB),
    outline = Color(0xFFB9BECC),
    outlineVariant = NexColors.Divider,
    surfaceTint = Color.White,
)

private val NexShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(6.dp),
)

@Composable
fun NexTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    // Tampilan acuan hanya terang; pemutar memakai latar hitam sendiri.
    MaterialTheme(colorScheme = NexScheme, shapes = NexShapes, content = content)
}

/** Ikon folder abu-abu bergaya MX. */
@Composable
fun FolderGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(h * 0.10f)
        drawRoundRect(color, topLeft = Offset(0f, 0f), size = Size(w * 0.42f, h * 0.40f), cornerRadius = r)
        drawRoundRect(color, topLeft = Offset(0f, h * 0.14f), size = Size(w, h * 0.86f), cornerRadius = r)
    }
}
