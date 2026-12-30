package app.lifeplan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Goal
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Progress
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskList
import app.lifeplan.rules.TaskType
import app.lifeplan.rules.Words
import java.time.LocalDate

// ---------- A task row, used on Tasks and on a goal ----------

@Composable
fun TaskRow(t: Task, line: String, today: LocalDate, onCircle: () -> Unit, onName: () -> Unit, modifier: Modifier = Modifier) {
    val overdue = Dates.isOverdue(t, today)
    val state = when {
        t.finished -> "done"
        overdue -> "not done, overdue"
        else -> "not done"
    }
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(start = Edge - 12.dp)) {
            TaskCircle(t, today, if (t.type == TaskType.Number && !t.finished) "Log progress on ${t.title}" else if (t.finished) "Untick ${t.title}" else "Tick ${t.title}", onCircle)
        }
        Column(
            Modifier
                .weight(1f)
                .press("Edit ${t.title}", onClick = onName)
                .padding(start = 8.dp, end = Edge, top = 10.dp, bottom = 10.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "${t.title}, $line"
                    stateDescription = state
                },
        ) {
            BasicText(t.title, style = Type.Body.copy(color = if (t.finished) Palette.Ash else Palette.Light))
            BasicText(
                line,
                Modifier.padding(top = 2.dp),
                style = if (overdue) Type.SmallBold.copy(color = Palette.Light) else Type.Small,
            )
        }
    }
}

// ---------- Tasks ----------

@Composable
fun TasksScreen(plan: Plan, today: LocalDate, onTick: (Task) -> Unit, onEdit: (Task) -> Unit) {
    val lists = remember(plan, today) { TaskList.build(plan, today) }
    var showLater by rememberSaveable { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val doneCount = plan.tasks.count { it.finished }
    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenTitle("Tasks", "${Words.number(doneCount.toDouble())} of ${Words.number(plan.tasks.size.toDouble())} done") }
        if (plan.tasks.isEmpty()) {
            item { BasicText("Tasks you add to a sub-goal show up here.", Modifier.padding(horizontal = Edge, vertical = 16.dp), style = Type.Body.copy(color = Palette.Ash)) }
        }
        for (s in lists.open) section(s, plan, today, onTick, onEdit)
        if (lists.laterCount > 0) {
            if (showLater) for (s in lists.later) section(s, plan, today, onTick, onEdit)
            else item {
                Word("Show ${Words.count(lists.laterCount, "later task")}", Modifier.padding(horizontal = Edge, vertical = 8.dp)) { showLater = true }
            }
        }
        if (lists.finished.isNotEmpty()) {
            if (showDone) {
                item { Heading("Finished", Modifier.padding(start = Edge, end = Edge, top = 28.dp, bottom = 8.dp)) }
                items(lists.finished, key = { "d" + it.id }) { t -> TaskRow(t, TaskList.line(t, plan, today), today, { onTick(t) }, { onEdit(t) }) }
            } else item {
                Word("Show ${Words.count(lists.finished.size, "finished task")}", Modifier.padding(horizontal = Edge, vertical = 8.dp)) { showDone = true }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    s: TaskList.Section, plan: Plan, today: LocalDate, onTick: (Task) -> Unit, onEdit: (Task) -> Unit,
) {
    item(key = "h" + s.heading) { Heading(s.heading, Modifier.padding(start = Edge, end = Edge, top = 28.dp, bottom = 8.dp)) }
    items(s.tasks, key = { s.heading + it.id }) { t -> TaskRow(t, TaskList.line(t, plan, today), today, { onTick(t) }, { onEdit(t) }) }
}

// ---------- Goal ----------

/** What a goal's last line says: a count of tasks or, when all are amounts in one unit, a sum. */
fun goalTasksLine(plan: Plan, g: Goal): String {
    val tasks = plan.tasksOfGoal(g.id)
    if (Progress.sameUnitNumbers(tasks)) {
        val unit = tasks.first().unit
        return "${Words.amount(tasks.sumOf { minOf(it.value, it.target) }, unit)} of ${Words.amount(tasks.sumOf { it.target }, unit)}"
    }
    return "${Words.number(tasks.count { it.finished }.toDouble())} of ${Words.count(tasks.size, "task")} done"
}

fun goalTaskLine(t: Task, today: LocalDate): String {
    val parts = mutableListOf<String>()
    if (t.type == TaskType.Number) parts += "${Words.amount(t.value, t.unit)} of ${Words.amount(t.target, t.unit)}"
    val due = t.due
    when {
        t.finished -> parts += t.doneOn?.let { "Done ${Words.date(it, today)}" } ?: "Done"
        due != null && due < today -> parts.add(0, "Overdue since ${Words.date(due, today)}")
        due != null -> parts += Words.date(due, today)
        else -> parts += "No date"
    }
    return parts.joinToString(", ").replaceFirstChar { it.uppercase() }
}

@Composable
fun GoalScreen(
    route: Route.GoalPage,
    plan: Plan,
    today: LocalDate,
    unfolded: String?,
    onUnfold: (String?) -> Unit,
    onBack: () -> Unit,
    onEditGoal: () -> Unit,
    onEditSub: (String) -> Unit,
    onAddTask: (String) -> Unit,
    onAddSub: () -> Unit,
    onTick: (Task) -> Unit,
    onEditTask: (Task) -> Unit,
) {
    BackHandler { onBack() }
    val g = plan.goal(route.id)
    if (g == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val p = remember(plan, today) { Progress(plan, today) }
    val share = p.goal(g.id)
    val state = p.goalState(g)
    val subs = plan.subsOf(g.id)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopIcons(Icon.Back, "Back", onBack) { Word("Edit", label = "Edit goal", style = Type.Body) { onEditGoal() } }
        Column(
            Modifier.padding(horizontal = Edge).semantics(mergeDescendants = true) {
                contentDescription = "${g.title}, ${Progress.percent(share)}, $state"
            },
        ) {
            BasicText(g.title, Modifier.padding(top = 8.dp).semantics { heading() }, style = Type.Title)
            val place = listOfNotNull(g.area.ifEmpty { null }, Words.period(g.start, g.end)).joinToString(", ")
            BasicText(place, Modifier.padding(top = 4.dp), style = Type.Body.copy(color = Palette.Ash))
            if (g.why.isNotBlank()) BasicText(g.why, Modifier.padding(top = 4.dp), style = Type.Body.copy(color = Palette.Ash))
            BasicText(Progress.percent(share), Modifier.padding(top = 12.dp), style = Type.GoalPercent)
            BasicText(state, Modifier.padding(top = 4.dp), style = Type.Body)
            BasicText(goalTasksLine(plan, g), Modifier.padding(top = 4.dp), style = Type.Small)
            Spacer(Modifier.height(16.dp))
            ProgressLine(share, 6.dp, due = p.goalDue(g.id))
        }
        for (s in subs) {
            val open = s.id == unfolded
            val sShare = p.sub(s.id)
            Column(
                Modifier
                    .fillMaxWidth()
                    .press(if (open) "Fold ${s.title}" else "Unfold ${s.title}") { onUnfold(if (open) null else s.id) }
                    .padding(horizontal = Edge)
                    .padding(top = 28.dp, bottom = 12.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${s.title}, ${Progress.percent(sShare)}, ${Words.period(s.start, s.end)}"
                        stateDescription = if (open) "unfolded" else "folded"
                    },
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    BasicText(s.title, Modifier.weight(1f), style = Type.Heading)
                    Spacer(Modifier.width(12.dp))
                    BasicText(Progress.percent(sShare), style = Type.Percent)
                }
                BasicText(Words.period(s.start, s.end), Modifier.padding(top = 2.dp), style = Type.Small)
                Spacer(Modifier.height(12.dp))
                ProgressLine(sShare, 3.dp)
            }
            if (open) {
                for (t in plan.tasksOf(s.id)) TaskRow(t, goalTaskLine(t, today), today, { onTick(t) }, { onEditTask(t) })
                Row(Modifier.padding(start = Edge + 56.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Word("Add a task", style = Type.Body, color = Palette.Ash) { onAddTask(s.id) }
                    Word("Edit", label = "Edit ${s.title}", style = Type.Body, color = Palette.Ash) { onEditSub(s.id) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Word("Add a sub-goal", Modifier.padding(horizontal = Edge)) { onAddSub() }
        Spacer(Modifier.height(32.dp))
    }
}

/** The first unfinished sub-goal starts unfolded. */
fun firstUnfinishedSub(plan: Plan, goal: String, today: LocalDate): String? {
    val p = Progress(plan, today)
    val subs = plan.subsOf(goal)
    return (subs.firstOrNull { p.sub(it.id) < 1.0 } ?: subs.firstOrNull())?.id
}

// ---------- Logging progress ----------

@Composable
fun LogScreen(route: Route.Log, plan: Plan, onChange: (Route.Log) -> Unit, onClose: () -> Unit, onLog: (Double) -> Unit) {
    BackHandler { onClose() }
    val t = plan.task(route.task)
    if (t == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val amount = FormState.parseNumber(route.amount)
    val error = if (route.tried && (amount == null || amount == 0.0)) "Enter a number other than 0" else null
    val left = (t.target - t.value).coerceAtLeast(0.0)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = Edge, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(0.dp).press("Close", onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                IconMark(Icon.Close, Palette.Light)
            }
            Spacer(Modifier.width(8.dp))
            BasicText("Log progress", Modifier.weight(1f).semantics { heading() }, style = Type.Heading)
            YellowButton("Add") {
                if (amount == null || amount == 0.0) onChange(route.copy(tried = true)) else onLog(amount)
            }
        }
        Column(Modifier.padding(horizontal = Edge).verticalScroll(rememberScrollState())) {
            BasicText(t.title, Modifier.padding(top = 24.dp), style = Type.Heading)
            BasicText("${Words.amount(t.value, t.unit)} of ${Words.amount(t.target, t.unit)}", Modifier.padding(top = 4.dp), style = Type.Body.copy(color = Palette.Ash))
            TextInput(
                "Amount to add${if (t.unit.isNotBlank()) " in ${t.unit}" else ""}", route.amount, { onChange(route.copy(amount = it)) },
                error = error, number = true, imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                onDone = { if (amount != null && amount != 0.0) onLog(amount) else onChange(route.copy(tried = true)) },
            )
            BasicText("A minus takes some off.", Modifier.padding(top = 6.dp), style = Type.Small)
            if (left > 0) {
                Word("All that's left: ${Words.amount(left, t.unit)}", Modifier.padding(top = 12.dp), style = Type.Body, color = Palette.Ash) {
                    onChange(route.copy(amount = FormState.plain(left)))
                }
            }
        }
    }
}

// ---------- Restore ----------

@Composable
fun RestoreAskScreen(model: AppModel, planEmpty: Boolean, onClose: () -> Unit) {
    BackHandler { onClose() }
    val r = model.pendingRestore
    if (r == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopIcons(Icon.Close, "Close", onClose)
        Column(Modifier.padding(horizontal = Edge).verticalScroll(rememberScrollState())) {
            BasicText("Restore", Modifier.padding(top = 8.dp).semantics { heading() }, style = Type.Title)
            BasicText(r.describe(replacing = !planEmpty), Modifier.padding(top = 12.dp), style = Type.Body)
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                YellowButton("Replace my plan") { model.replacePlan(); onClose() }
                Word("Keep my plan", style = Type.Body) { model.pendingRestore = null; onClose() }
            }
        }
    }
}

// ---------- Font licence ----------

@Composable
fun LicenceScreen(onClose: () -> Unit) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val text = remember { context.assets.open("barlow-ofl.txt").bufferedReader().use { it.readText() } }
    Column(Modifier.fillMaxSize()) {
        TopIcons(Icon.Back, "Back", onClose)
        Column(Modifier.padding(horizontal = Edge).verticalScroll(rememberScrollState())) {
            BasicText("Barlow", Modifier.padding(top = 8.dp).semantics { heading() }, style = Type.Title)
            BasicText(text, Modifier.padding(top = 12.dp, bottom = 32.dp), style = Type.Small)
        }
    }
}
