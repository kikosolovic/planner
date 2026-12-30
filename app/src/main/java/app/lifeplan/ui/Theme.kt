package app.lifeplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lifeplan.R

/** The only six colours in the app. */
object Palette {
    val Black = Color(0xFF000000)
    val Iron = Color(0xFF333333)
    val Steel = Color(0xFF757575)
    val Ash = Color(0xFFA8A8A8)
    val Light = Color(0xFFEDEDED)
    val Yellow = Color(0xFFFFD400)
}

val Barlow = FontFamily(
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private fun style(size: TextUnit, bold: Boolean, color: Color = Palette.Light, tnum: Boolean = false) = TextStyle(
    fontFamily = Barlow,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
    fontSize = size,
    color = color,
    fontFeatureSettings = if (tnum) "tnum" else null,
)

object Type {
    val GoalPercent = style(84.sp, true, Palette.Yellow, tnum = true).copy(lineHeight = 88.sp)
    val MapPercent = style(40.sp, true, Palette.Yellow, tnum = true)
    val Title = style(30.sp, true).copy(lineHeight = 36.sp)
    val Heading = style(18.sp, true).copy(lineHeight = 24.sp)
    val Input = style(18.sp, false).copy(lineHeight = 24.sp)
    val Body = style(16.sp, false).copy(lineHeight = 22.sp)
    val BodyBold = style(16.sp, true).copy(lineHeight = 22.sp)
    val Small = style(14.sp, false, Palette.Ash).copy(lineHeight = 20.sp)
    val SmallBold = style(14.sp, true).copy(lineHeight = 20.sp)
    val Percent = style(18.sp, true, tnum = true)
}

/** Edge spacing: 20 dp free at the left and right. */
val Edge = 20.dp

/** A press target with no ripple or tint, and at least 48 by 48 dp. */
@Composable
fun Modifier.press(label: String? = null, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    this
        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .clickable(interactionSource = null, indication = null, onClickLabel = label, role = role, onClick = onClick)
