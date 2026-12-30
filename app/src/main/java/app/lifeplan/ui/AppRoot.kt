package app.lifeplan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskType

/** Lets the Map say what the plus adds, from the branch chosen there. */
class PlusHolder { var onMap: (() -> FormState?)? = null }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppRoot(openTasks: Int) {
    val model: AppModel = viewModel()
    val plan by model.plan.collectAsStateWithLifecycle()
    val loaded by model.loaded.collectAsStateWithLifecycle()
    val lastChange by model.lastChange.collectAsStateWithLifecycle()
    var nav by rememberSaveable(stateSaver = NavState.saver) { mutableStateOf(NavState()) }
    val view = LocalView.current
    val plus = remember { PlusHolder() }
    val today = model.today

    LifecycleResumeEffect(Unit) {
        model.refreshToday()
        onPauseOrDispose { }
    }
    LaunchedEffect(openTasks) { if (openTasks > 0) nav = NavState(tab = Tab.Tasks) }

    fun push(r: Route) { nav = nav.push(r) }
    fun pop() { nav = nav.pop() }
    fun openForm(f: FormState) = push(Route.Form(f))
    fun editTask(t: Task) { FormState.edit(plan, Kind.Task, t.id)?.let(::openForm) }
    fun tick(t: Task) {
        if (t.type == TaskType.Number && !t.finished) push(Route.Log(t.id))
        else {
            if (!t.finished) view.tickFeedback()
            model.tick(t.id)
        }
    }
    fun openGoal(id: String, sub: String? = null) = push(Route.GoalPage(id, sub))

    fun plusForm(): FormState {
        val top = nav.top
        if (top is Route.GoalPage && plan.goal(top.id) != null) {
            val open = top.open ?: firstUnfinishedSub(plan, top.id, today)
            val sub = open?.takeIf { it.isNotEmpty() && plan.sub(it) != null } ?: firstUnfinishedSub(plan, top.id, today)
            return if (sub != null) FormState.new(Kind.Task, plan, today, sub = sub)
            else FormState.new(Kind.Sub, plan, today, goal = top.id)
        }
        if (top == null && nav.tab == Tab.Map) plus.onMap?.invoke()?.let { return it }
        return when {
            plan.subs.isNotEmpty() -> FormState.new(Kind.Task, plan, today)
            plan.goals.isNotEmpty() -> FormState.new(Kind.Sub, plan, today, goal = plan.sortedGoals().first().id)
            else -> FormState.new(Kind.Goal, plan, today)
        }
    }

    Box(Modifier.fillMaxSize().background(Palette.Black).windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (!loaded) return@Box
        val top = nav.top
        val showBar = top == null || top is Route.GoalPage
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (top) {
                    null -> {
                        if (nav.tab != Tab.Timeline) BackHandler { nav = nav.copy(tab = Tab.Timeline) }
                        when (nav.tab) {
                            Tab.Timeline -> TimelineScreen(
                                model, plan, today,
                                onOpenGoal = { g, s -> openGoal(g, s) },
                                onAddGoal = { openForm(FormState.new(Kind.Goal, plan, today)) },
                                onRestore = { nav = nav.copy(tab = Tab.More) },
                            )
                            Tab.Map -> MapScreen(
                                model, plan, today, plus,
                                onOpenGoal = { openGoal(it) },
                                onEdit = { kind, id -> FormState.edit(plan, kind, id)?.let(::openForm) },
                                onTick = ::tick,
                            )
                            Tab.Tasks -> TasksScreen(plan, today, ::tick, ::editTask)
                            Tab.More -> MoreScreen(
                                model, lastChange, plan.isEmpty,
                                reminders = { RemindersSection(model) },
                                onRestoreAsk = { push(Route.RestoreAsk) },
                                onLicence = { push(Route.Licence) },
                            )
                        }
                    }
                    is Route.GoalPage -> {
                        val unfolded = top.open ?: firstUnfinishedSub(plan, top.id, today)
                        GoalScreen(
                            top, plan, today, unfolded?.ifEmpty { null },
                            onUnfold = { nav = nav.replaceTop(top.copy(open = it ?: "")) },
                            onBack = ::pop,
                            onEditGoal = { FormState.edit(plan, Kind.Goal, top.id)?.let(::openForm) },
                            onEditSub = { FormState.edit(plan, Kind.Sub, it)?.let(::openForm) },
                            onAddTask = { openForm(FormState.new(Kind.Task, plan, today, sub = it)) },
                            onAddSub = { openForm(FormState.new(Kind.Sub, plan, today, goal = top.id)) },
                            onTick = ::tick,
                            onEditTask = ::editTask,
                        )
                    }
                    is Route.Form -> FormScreen(
                        top.f, plan, today,
                        onChange = { nav = nav.replaceTop(Route.Form(it)) },
                        onClose = ::pop,
                        onSave = {
                            val change = top.f.save(plan, today, model.now())
                            if (change == null) nav = nav.replaceTop(Route.Form(top.f.copy(tried = true)))
                            else { model.apply(change); pop() }
                        },
                        onDelete = { model.apply(top.f.delete(plan)); pop() },
                    )
                    is Route.Log -> LogScreen(
                        top, plan,
                        onChange = { nav = nav.replaceTop(it) },
                        onClose = ::pop,
                        onLog = { amount ->
                            val t = plan.task(top.task)
                            if (t != null && !t.finished && t.value + amount >= t.target) view.tickFeedback()
                            model.log(top.task, amount); pop()
                        },
                    )
                    Route.RestoreAsk -> RestoreAskScreen(model, plan.isEmpty, ::pop)
                    Route.Licence -> LicenceScreen(::pop)
                }
            }
            // The bar steps aside while the keyboard is open.
            if (showBar && !WindowInsets.isImeVisible) {
                val overdue = plan.tasks.count { Dates.isOverdue(it, today) }
                BottomBar(nav.tab, overdue, onTab = { nav = NavState(tab = it) }, onPlus = { openForm(plusForm()) })
            }
        }
    }
}
