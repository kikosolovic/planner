package app.lifeplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.Serializable

@Serializable
enum class Tab(val word: String) { Timeline("Timeline"), Map("Map"), Tasks("Tasks"), More("More") }

@Composable
fun BottomBar(current: Tab, overdue: Int, onTab: (Tab) -> Unit, onPlus: () -> Unit) {
    // The bar keeps to one line even with the largest font: its words grow at most 30%.
    val density = LocalDensity.current
    val scale = minOf(density.fontScale, 1.3f) / density.fontScale
    val size = (14 * scale).sp
    Column(Modifier.fillMaxWidth().background(Palette.Black)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Iron))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            BarWord(Tab.Timeline, current, 0, size, onTab)
            BarWord(Tab.Map, current, 0, size, onTab)
            Box(
                Modifier
                    .size(56.dp, 48.dp)
                    .background(Palette.Yellow)
                    .press("Add", onClick = onPlus)
                    .semantics { contentDescription = "Add" },
                contentAlignment = Alignment.Center,
            ) { IconMark(Icon.Plus, Palette.Black, size = 24.dp, stroke = 2.5.dp) }
            BarWord(Tab.Tasks, current, overdue, size, onTab)
            BarWord(Tab.More, current, 0, size, onTab)
        }
    }
}

@Composable
private fun RowScope.BarWord(tab: Tab, current: Tab, count: Int, size: androidx.compose.ui.unit.TextUnit, onTab: (Tab) -> Unit) {
    val chosen = tab == current
    Box(
        Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .press(role = Role.Tab) { onTab(tab) }
            .semantics {
                selected = chosen
                contentDescription = if (count > 0) "${tab.word}, $count overdue" else tab.word
            },
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) {
            Canvas(Modifier.align(Alignment.TopCenter).width(48.dp).height(3.dp)) {
                drawRect(Palette.Yellow)
            }
        }
        val text = buildAnnotatedString {
            append(tab.word)
            if (count > 0) {
                append(" ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Palette.Light)) { append(count.toString()) }
            }
        }
        BasicText(
            text,
            style = Type.Small.copy(
                fontSize = size,
                color = if (chosen) Palette.Light else Palette.Ash,
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            softWrap = false,
            // On a narrow screen with large text, the word shrinks rather than being cut.
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = size, stepSize = 0.5.sp),
        )
    }
}
