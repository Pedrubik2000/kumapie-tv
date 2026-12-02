package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.accentPreset
import io.github.pedrubik2000.kumapie.ui.block

/**
 * The app's look (DESIGN.md, 2026-11-30): true black, light blocks (the text colour at low opacity) instead of outlines,
 * square corners, one accent the user picks ([Colors.accent], stored in Settings). The name [Glass] stays because
 * ~70 screen call sites read it: they recolour from here; [Glass.line] is transparent so their borders and dividers
 * show nothing until each screen's own stage. Subtitle word colours are not touched.
 */
object Glass {
    val page = Color.Black
    val fill get() = block(6)
    val line = Color.Transparent
    val accent get() = Colors.accent
    val dim get() = Colors.dim
    val solid = Color.Black
}

/** Kept so screens that provide it still compile: a see-through blurred panel is not part of the look any more. */
val LocalHaze = androidx.compose.runtime.staticCompositionLocalOf<dev.chrisbanes.haze.HazeState?> { null }

fun Modifier.glass(shape: Shape = RectangleShape, percent: Int = 6) = clip(shape).background(block(percent))

private val Sq = androidx.compose.foundation.shape.RoundedCornerShape(0.dp)

private val LookType = Typography().run {
    fun TextStyle.r() = copy(fontFamily = LookFonts.ui)
    Typography(displayLarge.r(), displayMedium.r(), displaySmall.r(), headlineLarge.r(), headlineMedium.r(), headlineSmall.r(),
        titleLarge.r(), titleMedium.r(), titleSmall.r(), bodyLarge.r(), bodyMedium.r(), bodySmall.r(), labelLarge.r(), labelMedium.r(), labelSmall.r())
}

@Composable
fun MobileTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember(context) { Colors.accent = accentPreset(io.github.pedrubik2000.kumapie.data.Settings(context).accent).color }
    Colors.text = Color(0xFFF2F2EF)
    Colors.dim = Color(0xFF8D8D88)
    Colors.levelOne = Color(0xFFE8C547)
    io.github.pedrubik2000.kumapie.ui.uiFont = LookFonts.ui
    Colors.background = Glass.page
    Colors.surface = Glass.solid
    Colors.pickedSoft = true
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Colors.accent,
            onPrimary = Color.Black,
            primaryContainer = Colors.accent,
            onPrimaryContainer = Color.Black,
            secondary = Colors.accent,
            onSecondary = Color.Black,
            background = Color.Transparent,
            onBackground = Colors.text,
            surface = Color.Transparent,
            onSurface = Colors.text,
            surfaceContainer = Glass.solid,
            surfaceContainerHigh = Glass.solid,
            surfaceContainerHighest = block(14),
            surfaceContainerLow = Glass.solid,
            onSurfaceVariant = Glass.dim,
            secondaryContainer = Colors.accent,
            onSecondaryContainer = Color.Black,
            outline = block(30),
            outlineVariant = Color.Transparent,
            surfaceVariant = block(8),
        ),
        shapes = androidx.compose.material3.Shapes(Sq, Sq, Sq, Sq, Sq),
        typography = LookType,
        content = content,
    )
}

@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, icon: ImageVector? = null) {
    val ink = if (primary) Color.Black else Colors.text
    Row(modifier.height(48.dp).background(if (primary) Colors.accent else block(14))
        .clickable(onClick = onClick).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        icon?.let { Icon(it, null, tint = ink, modifier = Modifier.size(24.dp)) }
        Text(text.uppercase(), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(text, color = if (selected) Color.Black else Colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.background(if (selected) Colors.accent else block(10))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp))
}

@Composable
fun StatChip(value: String, label: String, accent: Boolean = false, onClick: () -> Unit) =
    Column(Modifier.glass().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(value, color = Colors.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Glass.dim, fontSize = 13.sp)
    }

@Composable
fun RoundButton(icon: ImageVector, label: String, selected: Boolean = false, badge: Int = 0, onClick: () -> Unit) {
    Box(Modifier.size(54.dp).background(if (selected) Colors.accent else block(10)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        BadgedBox(badge = { if (badge > 0) Badge(containerColor = Colors.accent, contentColor = Color.Black) { Text("$badge") } }) {
            Icon(icon, label, tint = if (selected) Color.Black else Colors.text, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).background(block(12))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(Colors.accent))
    }
}

/** "24 min", "1 h 5 min". */
fun minutes(seconds: Double): String = io.github.pedrubik2000.kumapie.data.hoursMinutes(seconds) // shared with the TV

/** Every bottom sheet: dark system bars under it (Material's sheet followed the system's light theme: a white bar). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal val DarkSheet = androidx.compose.material3.ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = false)
