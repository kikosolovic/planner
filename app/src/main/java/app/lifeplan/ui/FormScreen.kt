package app.lifeplan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lifeplan.rules.AreaTitleMax
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Edits
import app.lifeplan.rules.Plan
import app.lifeplan.rules.TitleMax
import app.lifeplan.rules.UnitMax
import app.lifeplan.rules.WhyMax
import app.lifeplan.rules.Words
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun FormScreen(
    f: FormState,
    plan: Plan,
    today: LocalDate,
    onChange: (FormState) -> Unit,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    if (f.picker != Picker.None) {
        BackHandler { onChange(f.copy(picker = Picker.None)) }
        PickerScreen(f, plan, today, onChange)
        return
    }
    BackHandler { onClose() }
    val errors = if (f.tried) f.errors(plan) else emptyMap()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = Edge, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).press("Close", onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                IconMark(Icon.Close, Palette.Light)
            }
            Spacer(Modifier.width(8.dp))
            BasicText(f.title, Modifier.weight(1f).semantics { heading() }, style = Type.Heading)
            YellowButton(if (f.isNew) "Add" else "Save", onClick = onSave)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Edge).padding(bottom = 32.dp),
        ) {
            if (f.isNew && f.kind != Kind.Area) {
                Spacer(Modifier.height(16.dp))
                Choice(listOf(Kind.Task, Kind.Sub, Kind.Goal), f.kind, { it.word }) { k ->
                    onChange(f.copy(kind = k, tried = false).withGoalEnd(plan))
                }
            }
            val nameMax = if (f.kind == Kind.Area) AreaTitleMax else TitleMax
            TextInput("Name", f.name, { onChange(f.copy(name = it)) }, error = errors["name"], max = nameMax)
            when (f.kind) {
                Kind.Task -> TaskFields(f, plan, today, errors, onChange)
                Kind.Sub -> SubFields(f, plan, errors, onChange)
                Kind.Goal -> GoalFields(f, plan, errors, onChange)
                Kind.Area -> {}
            }
            if (!f.isNew) {
                Spacer(Modifier.height(32.dp))
                if (f.kind == Kind.Area && !Edits.canDeleteArea(plan, f.editId!!)) {
                    BasicText("A part of life can be deleted once it has no goals.", style = Type.Small)
                } else {
                    Word(f.deleteWords(), onClick = onDelete)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskFields(f: FormState, plan: Plan, today: LocalDate, errors: Map<String, String>, onChange: (FormState) -> Unit) {
    ChooseField("Sub-goal", plan.sub(f.sub)?.title ?: "", error = errors["sub"]) { onChange(f.copy(picker = Picker.Sub)) }
    Spacer(Modifier.height(16.dp))
    BasicText("How to track it", style = Type.Small)
    Spacer(Modifier.height(4.dp))
    Choice(listOf(false, true), f.number, { if (it) "Reach a number" else "Tick it off" }) { onChange(f.copy(number = it)) }
    if (f.number) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TextInput("Target", f.target, { onChange(f.copy(target = it)) }, Modifier.weight(1f), errors["target"], number = true)
            TextInput("Unit", f.unit, { onChange(f.copy(unit = it)) }, Modifier.weight(1f), max = UnitMax, capitalize = false)
        }
        if (!f.isNew) TextInput("Reached so far", f.reached, { onChange(f.copy(reached = it)) }, error = errors["reached"], number = true)
    }
    val due = f.dueDate
    ChooseField("Due date", due?.let { Words.dateStart(it, today) } ?: "No date") {
        onChange(f.copy(picker = Picker.Due, pickerMonth = YearMonth.from(due ?: today).toString()))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Word("Tomorrow", style = Type.Body, color = Palette.Ash) { onChange(f.copy(due = today.plusDays(1).toString())) }
        Word("In a week", style = Type.Body, color = Palette.Ash) { onChange(f.copy(due = today.plusWeeks(1).toString())) }
        Word("End of month", style = Type.Body, color = Palette.Ash) { onChange(f.copy(due = Dates.endOfMonth(today).toString())) }
        Word("No date", style = Type.Body, color = Palette.Ash) { onChange(f.copy(due = "")) }
    }
}

@Composable
private fun SubFields(f: FormState, plan: Plan, errors: Map<String, String>, onChange: (FormState) -> Unit) {
    ChooseField("Goal", plan.goal(f.goal)?.title ?: "", error = errors["goal"]) { onChange(f.copy(picker = Picker.Goal)) }
    PeriodFields(f, plan, errors, onChange)
    Spacer(Modifier.height(16.dp))
    BasicText("Weight", style = Type.Small)
    Spacer(Modifier.height(4.dp))
    Choice((1..5).toList(), f.weight, { it.toString() }) { onChange(f.copy(weight = it)) }
    BasicText("A sub-goal with weight 2 counts twice as much as one with weight 1.", Modifier.padding(top = 4.dp), style = Type.Small)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalFields(f: FormState, plan: Plan, errors: Map<String, String>, onChange: (FormState) -> Unit) {
    TextInput("Part of life", f.area, { onChange(f.copy(area = it)) }, error = errors["area"], max = AreaTitleMax)
    val typed = f.area.trim()
    val suggestions = plan.sortedAreas().map { it.title }.filter { it != typed && (typed.isEmpty() || it.contains(typed, ignoreCase = true)) }
    if (suggestions.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            for (s in suggestions) Word(s, style = Type.Body, color = Palette.Ash) { onChange(f.copy(area = s)) }
        }
    }
    PeriodFields(f, plan, errors, onChange)
    TextInput("Why it matters", f.why, { onChange(f.copy(why = it)) }, singleLine = false, max = WhyMax, imeAction = ImeAction.Default)
}

@Composable
private fun PeriodFields(f: FormState, plan: Plan, errors: Map<String, String>, onChange: (FormState) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        ChooseField("Start", f.startMonth?.let(Words::monthYear) ?: "", Modifier.weight(1f)) {
            onChange(f.copy(picker = Picker.Start, pickerMonth = f.start))
        }
        ChooseField("End", f.endMonth?.let(Words::monthYear) ?: "", Modifier.weight(1f), errors["end"]) {
            onChange(f.copy(picker = Picker.End, pickerMonth = f.end))
        }
    }
    if (!f.isNew && f.startMoved(plan)) {
        Spacer(Modifier.height(16.dp))
        Choice(listOf(true, false), f.moveInside, { if (it) "Move everything inside it by the same amount" else "Leave what is inside" }) {
            onChange(f.copy(moveInside = it))
        }
    }
}

// ---- Choosers ----

@Composable
private fun PickerScreen(f: FormState, plan: Plan, today: LocalDate, onChange: (FormState) -> Unit) {
    val close = { onChange(f.copy(picker = Picker.None)) }
    val title = when (f.picker) {
        Picker.Sub -> "Sub-goal"; Picker.Goal -> "Goal"; Picker.Start -> "Start"; Picker.End -> "End"; Picker.Due -> "Due date"; Picker.None -> ""
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = Edge, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).press("Close", onClick = close).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                IconMark(Icon.Close, Palette.Light)
            }
            Spacer(Modifier.width(8.dp))
            BasicText(title, Modifier.semantics { heading() }, style = Type.Heading)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Edge).padding(bottom = 32.dp)) {
            when (f.picker) {
                Picker.Sub -> SubList(f, plan, onChange)
                Picker.Goal -> GoalList(f, plan, onChange)
                Picker.Start, Picker.End -> MonthGrid(f, plan, onChange)
                Picker.Due -> DayGrid(f, today, onChange)
                Picker.None -> {}
            }
        }
    }
}

@Composable
private fun ChosenWord(text: String, chosen: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().press { onClick() }.semantics { selected = chosen }, contentAlignment = Alignment.CenterStart) {
        BasicText(
            text,
            style = Type.Body.copy(
                color = if (chosen) Palette.Yellow else Palette.Light,
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun SubList(f: FormState, plan: Plan, onChange: (FormState) -> Unit) {
    val goals = plan.sortedGoals().filter { plan.subsOf(it.id).isNotEmpty() }
    if (goals.isEmpty()) {
        BasicText("There are no sub-goals yet. Switch to Sub-goal to add one first.", Modifier.padding(top = 16.dp), style = Type.Body.copy(color = Palette.Ash))
    }
    for (g in goals) {
        BasicText(g.title, Modifier.padding(top = 24.dp, bottom = 4.dp).semantics { heading() }, style = Type.Small)
        for (s in plan.subsOf(g.id)) ChosenWord(s.title, s.id == f.sub) {
            onChange(f.copy(sub = s.id, goal = g.id, picker = Picker.None))
        }
    }
}

@Composable
private fun GoalList(f: FormState, plan: Plan, onChange: (FormState) -> Unit) {
    if (plan.goals.isEmpty()) {
        BasicText("There are no goals yet. Switch to Goal to add one first.", Modifier.padding(top = 16.dp), style = Type.Body.copy(color = Palette.Ash))
    }
    val groups = plan.sortedAreas().map { it.title } + ""
    for (area in groups) {
        val goals = plan.goalsIn(area)
        if (goals.isEmpty()) continue
        BasicText(area.ifEmpty { "No part of life" }, Modifier.padding(top = 24.dp, bottom = 4.dp).semantics { heading() }, style = Type.Small)
        for (g in goals) ChosenWord(g.title, g.id == f.goal) {
            onChange(f.copy(goal = g.id, picker = Picker.None).withGoalEnd(plan))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthGrid(f: FormState, plan: Plan, onChange: (FormState) -> Unit) {
    val shown = (if (f.picker == Picker.Start) f.startMonth else f.endMonth) ?: YearMonth.now()
    val year = YearMonth.parse(f.pickerMonth.ifEmpty { shown.toString() }).year
    val chosen = if (f.picker == Picker.Start) f.startMonth else f.endMonth
    Spacer(Modifier.height(16.dp))
    BasicText("Year", style = Type.Small)
    val years = (minOf(year, shown.year) - 3..maxOf(year, shown.year) + 10).toList()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        for (y in years) {
            val on = y == year
            Word(
                y.toString(), style = Type.Body.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                color = if (on) Palette.Light else Palette.Ash,
            ) { onChange(f.copy(pickerMonth = YearMonth.of(y, 1).toString())) }
        }
    }
    Spacer(Modifier.height(16.dp))
    BasicText("Month in $year", style = Type.Small)
    for (row in 0 until 6) {
        Row(Modifier.fillMaxWidth()) {
            for (col in 0 until 2) {
                val m = row * 2 + col + 1
                val ym = YearMonth.of(year, m)
                Box(Modifier.weight(1f)) {
                    ChosenWord(Words.monthName(m), ym == chosen) {
                        val next = if (f.picker == Picker.Start) f.withStart(ym, plan)
                        else f.copy(end = ym.toString(), endTouched = true)
                        onChange(next.copy(picker = Picker.None))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayGrid(f: FormState, today: LocalDate, onChange: (FormState) -> Unit) {
    val month = runCatching { YearMonth.parse(f.pickerMonth) }.getOrDefault(YearMonth.from(today))
    val chosen = f.dueDate
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(Words.monthYear(month), Modifier.weight(1f), style = Type.Heading)
        Word("Earlier", style = Type.Body, color = Palette.Ash) { onChange(f.copy(pickerMonth = month.minusMonths(1).toString())) }
        Spacer(Modifier.width(24.dp))
        Word("Later", style = Type.Body, color = Palette.Ash) { onChange(f.copy(pickerMonth = month.plusMonths(1).toString())) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        for (d in listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")) {
            BasicText(d, Modifier.weight(1f), style = Type.Small.copy(textAlign = TextAlign.Center))
        }
    }
    val first = month.atDay(1)
    val lead = first.dayOfWeek.value - DayOfWeek.MONDAY.value
    val days = month.lengthOfMonth()
    val cells = lead + days
    for (week in 0 until (cells + 6) / 7) {
        Row(Modifier.fillMaxWidth()) {
            for (c in 0 until 7) {
                val n = week * 7 + c - lead + 1
                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                    if (n in 1..days) {
                        val date = month.atDay(n)
                        val on = date == chosen
                        Box(
                            Modifier.size(48.dp).press(Words.dateStart(date, today)) {
                                onChange(f.copy(due = date.toString(), picker = Picker.None))
                            }.semantics { selected = on },
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                n.toString(),
                                style = Type.Body.copy(
                                    color = when { on -> Palette.Yellow; date == today -> Palette.Light; else -> Palette.Ash },
                                    fontWeight = if (on || date == today) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
