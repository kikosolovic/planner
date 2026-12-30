package app.lifeplan.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskType
import java.time.LocalDate

/** Something pressable that is a word. */
@Composable
fun Word(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.BodyBold,
    color: Color = Palette.Light,
    label: String? = null,
    onClick: () -> Unit,
) {
    Box(modifier.press(label) { onClick() }, contentAlignment = Alignment.CenterStart) {
        BasicText(text, style = style.copy(color = color))
    }
}

/** The one yellow block with square corners: the main button of a screen. */
@Composable
fun YellowButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .background(Palette.Yellow)
            .press(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Type.BodyBold.copy(color = Palette.Black, textAlign = TextAlign.Center))
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Palette.Iron))
}

@Composable
fun ScreenTitle(text: String, under: String? = null, modifier: Modifier = Modifier, onUnder: (() -> Unit)? = null) {
    Column(modifier.padding(horizontal = Edge).padding(top = 28.dp, bottom = 8.dp)) {
        BasicText(text, Modifier.semantics { heading() }, style = Type.Title)
        if (under != null) {
            val m = if (onUnder != null) Modifier.press(onClick = onUnder) else Modifier
            Box(m, contentAlignment = Alignment.CenterStart) {
                BasicText(under, Modifier.padding(top = 4.dp), style = Type.Body.copy(color = Palette.Ash))
            }
        }
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier.semantics { heading() }, style = Type.Heading)
}

/** A row of words; the chosen one is light and bold with a yellow line under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(options: List<T>, chosen: T?, word: (T) -> String, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        for (o in options) {
            val on = o == chosen
            Box(
                Modifier
                    .press(role = Role.RadioButton) { onChoose(o) }
                    .semantics { selected = on },
                contentAlignment = Alignment.CenterStart,
            ) {
                Column(Modifier.width(IntrinsicSize.Max)) {
                    BasicText(
                        word(o),
                        style = Type.Body.copy(
                            color = if (on) Palette.Light else Palette.Ash,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) Palette.Yellow else Palette.Black))
                }
            }
        }
    }
}

/** A label, a text field and the line under it. Mistakes are explained under the line. */
@Composable
fun TextInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    number: Boolean = false,
    singleLine: Boolean = true,
    max: Int = Int.MAX_VALUE,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    capitalize: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        BasicText(label, style = Type.Small)
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.take(max)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp, bottom = 8.dp)
                .semantics { contentDescription = label },
            textStyle = Type.Input,
            singleLine = singleLine,
            cursorBrush = SolidColor(Palette.Yellow),
            interactionSource = source,
            keyboardOptions = KeyboardOptions(
                capitalization = if (capitalize && !number) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onGo = { onDone?.invoke() }),
        )
        Box(Modifier.fillMaxWidth().height(if (focused) 2.dp else 1.dp).background(if (focused) Palette.Yellow else Palette.Iron))
        if (error != null) BasicText(error, Modifier.padding(top = 6.dp), style = Type.SmallBold.copy(color = Palette.Light))
    }
}

/** A field that opens a chooser when pressed. */
@Composable
fun ChooseField(label: String, value: String, modifier: Modifier = Modifier, error: String? = null, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        BasicText(label, style = Type.Small)
        Box(
            Modifier.fillMaxWidth().press(label) { onClick() }.padding(vertical = 8.dp)
                .semantics { contentDescription = "$label, ${value.ifEmpty { "none" }}" },
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(value.ifEmpty { "Choose" }, style = Type.Input.copy(color = if (value.isEmpty()) Palette.Ash else Palette.Light))
        }
        Divider()
        if (error != null) BasicText(error, Modifier.padding(top = 6.dp), style = Type.SmallBold.copy(color = Palette.Light))
    }
}

/** A progress line: steel for the whole, yellow from the start for the finished share, and a light mark at the due share. */
@Composable
fun ProgressLine(share: Double, thickness: Dp, modifier: Modifier = Modifier, due: Double? = null) {
    val animated by animateFloatAsState(share.toFloat().coerceIn(0f, 1f), tween(300), label = "line")
    Canvas(modifier.fillMaxWidth().height(if (due != null && due > 0) 18.dp else thickness)) {
        val y = size.height / 2
        val w = thickness.toPx()
        drawLine(Palette.Steel, Offset(0f, y), Offset(size.width, y), w, StrokeCap.Butt)
        if (animated > 0f) drawLine(Palette.Yellow, Offset(0f, y), Offset(size.width * animated, y), w, StrokeCap.Butt)
        if (due != null && due > 0) {
            val x = (size.width * due.toFloat().coerceIn(0f, 1f)).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawLine(Palette.Light, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Butt)
        }
    }
}

enum class CircleLook { Open, Done, Overdue }

fun circleLook(t: Task, today: LocalDate) = when {
    t.finished -> CircleLook.Done
    Dates.isOverdue(t, today) -> CircleLook.Overdue
    else -> CircleLook.Open
}

/** A task's circle as a list row shows it: 24 dp, a ring, a disc with a tick, or a light ring when overdue. */
fun DrawScope.drawTaskCircle(t: Task, today: LocalDate, center: Offset, diameter: Float, share: Float, ring: Float, bigOverdue: Float) {
    val r = diameter / 2
    when (circleLook(t, today)) {
        CircleLook.Done -> {
            drawCircle(Palette.Yellow, r, center)
            drawIcon(Icon.Tick, Palette.Black, ring * 1.2f, center, diameter * 0.75f)
        }
        CircleLook.Overdue -> drawCircle(Palette.Light, r - bigOverdue / 2, center, style = Stroke(bigOverdue))
        CircleLook.Open -> drawCircle(Palette.Steel, r - ring / 2, center, style = Stroke(ring))
    }
    if (t.type == TaskType.Number && !t.finished) {
        if (share > 0f) {
            drawArc(
                Palette.Yellow, -90f, 360f * share, false,
                topLeft = Offset(center.x - r + ring / 2, center.y - r + ring / 2),
                size = Size(diameter - ring, diameter - ring), style = Stroke(ring, cap = StrokeCap.Butt),
            )
        }
        drawIcon(Icon.Plus, if (circleLook(t, today) == CircleLook.Overdue) Palette.Light else Palette.Ash, ring * 0.8f, center, diameter * 0.45f)
    }
}

@Composable
fun TaskCircle(t: Task, today: LocalDate, label: String, onClick: () -> Unit) {
    val share = if (t.type == TaskType.Number && t.target > 0) (t.value / t.target).toFloat().coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .size(48.dp)
            .press(label, role = if (t.type == TaskType.Once) Role.Checkbox else Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = if (t.finished) "done" else "not done"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            drawTaskCircle(t, today, center, size.minDimension, share, 2.dp.toPx(), 3.dp.toPx())
        }
    }
}

/** One light vibration when a task is ticked. */
fun View.tickFeedback() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP)
}

@Composable
fun TopIcons(left: Icon, leftLabel: String, onLeft: () -> Unit, right: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = Edge, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).press(leftLabel, onClick = onLeft).semantics { contentDescription = leftLabel }, contentAlignment = Alignment.Center) {
            IconMark(left, Palette.Light, size = 24.dp)
        }
        Spacer(Modifier.weight(1f))
        right()
    }
}
