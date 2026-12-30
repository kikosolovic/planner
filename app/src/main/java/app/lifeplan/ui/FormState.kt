package app.lifeplan.ui

import app.lifeplan.rules.AreaTitleMax
import app.lifeplan.rules.Backup
import app.lifeplan.rules.Change
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Edits
import app.lifeplan.rules.Goal
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Sub
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskType
import app.lifeplan.rules.UnitMax
import app.lifeplan.rules.WhyMax
import app.lifeplan.rules.Words
import app.lifeplan.rules.cleanTitle
import app.lifeplan.rules.newId
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

@Serializable
enum class Kind(val word: String, val noun: String) {
    Task("Task", "task"), Sub("Sub-goal", "sub-goal"), Goal("Goal", "goal"), Area("Part of life", "part of life")
}

@Serializable
enum class Picker { None, Sub, Goal, Start, End, Due }

/** Everything typed into the form, kept as text so that turning the phone or leaving the app keeps it. */
@Serializable
data class FormState(
    val kind: Kind,
    val editId: String? = null,
    val name: String = "",
    // Task
    val sub: String = "",
    val number: Boolean = false,
    val target: String = "",
    val unit: String = "",
    val reached: String = "",
    val due: String = "",
    // Sub-goal and goal
    val goal: String = "",
    val weight: Int = 1,
    val start: String = "",
    val end: String = "",
    val endTouched: Boolean = false,
    val moveInside: Boolean = true,
    val area: String = "",
    val why: String = "",
    // The form itself
    val tried: Boolean = false,
    val picker: Picker = Picker.None,
    val pickerMonth: String = "",
) {
    val isNew get() = editId == null

    val title: String get() = if (isNew) "New ${kind.noun}" else "Edit ${kind.noun}"

    companion object {
        /** A new item, starting in a sub-goal or goal when there is one. */
        fun new(kind: Kind, plan: Plan, today: LocalDate, sub: String = "", goal: String = "", area: String = ""): FormState {
            val start = Dates.defaultStart(today)
            val goalId = goal.ifEmpty { plan.sub(sub)?.goal ?: "" }
            val f = FormState(
                kind = kind, sub = sub, goal = goalId, area = area,
                start = start.toString(), end = Dates.defaultGoalEnd(start).toString(),
            )
            return f.withGoalEnd(plan)
        }

        fun edit(plan: Plan, kind: Kind, id: String): FormState? = when (kind) {
            Kind.Task -> plan.task(id)?.let {
                FormState(
                    kind, id, it.title, sub = it.sub, number = it.type == TaskType.Number,
                    target = if (it.type == TaskType.Number) plain(it.target) else "",
                    unit = it.unit, reached = if (it.type == TaskType.Number) plain(it.value) else "",
                    due = it.due?.toString() ?: "",
                )
            }
            Kind.Sub -> plan.sub(id)?.let {
                FormState(kind, id, it.title, goal = it.goal, weight = it.weight, start = it.start.toString(), end = it.end.toString())
            }
            Kind.Goal -> plan.goal(id)?.let {
                FormState(kind, id, it.title, area = it.area, why = it.why, start = it.start.toString(), end = it.end.toString())
            }
            Kind.Area -> plan.area(id)?.let { FormState(kind, id, it.title) }
        }

        fun plain(x: Double): String = Words.number(x).replace(",", "")

        fun parseNumber(s: String): Double? = s.trim().replace(",", "").toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    }

    val startMonth: YearMonth? get() = Backup.month(start)
    val endMonth: YearMonth? get() = Backup.month(end)
    val dueDate: LocalDate? get() = Backup.day(due)

    /** A sub-goal ends with its goal, until its end is chosen by hand. */
    fun withGoalEnd(plan: Plan): FormState {
        if (kind != Kind.Sub || endTouched || !isNew) return this
        val g = plan.goal(goal) ?: return this
        val s = startMonth ?: return this
        return copy(end = maxOf(g.end, s).toString())
    }

    /** Moving the start moves the end by as many months, unless the end was changed too. */
    fun withStart(m: YearMonth, plan: Plan): FormState {
        val old = startMonth ?: m
        val e = endMonth
        val newEnd = if (!endTouched && e != null) Edits.followStart(old, m, e) else e
        return copy(start = m.toString(), end = newEnd?.toString() ?: end).withGoalEnd(plan)
    }

    fun startMoved(plan: Plan): Boolean = when (kind) {
        Kind.Goal -> editId != null && plan.goal(editId)?.start?.toString() != start
        Kind.Sub -> editId != null && plan.sub(editId)?.start?.toString() != start
        else -> false
    }

    /** Mistakes, by field. They are shown only after a tap on the button. */
    fun errors(plan: Plan): Map<String, String> {
        val e = mutableMapOf<String, String>()
        if (name.isBlank()) e["name"] = "Give it a name"
        when (kind) {
            Kind.Task -> {
                if (plan.sub(sub) == null) e["sub"] = "Choose a sub-goal"
                if (number) {
                    val t = parseNumber(target)
                    if (t == null || t <= 0) e["target"] = "Enter a number above 0"
                    if (!isNew) {
                        val r = parseNumber(reached.ifBlank { "0" })
                        if (r == null || r < 0) e["reached"] = "Enter a number of 0 or more"
                    }
                }
            }
            Kind.Sub -> {
                if (plan.goal(goal) == null) e["goal"] = "Choose a goal"
                val s = startMonth; val en = endMonth
                if (s != null && en != null && en < s) e["end"] = "The end is before the start"
            }
            Kind.Goal -> {
                val s = startMonth; val en = endMonth
                if (s != null && en != null && en < s) e["end"] = "The end is before the start"
                if (area.length > AreaTitleMax) e["area"] = "Use at most $AreaTitleMax letters"
            }
            Kind.Area -> {
                val t = cleanTitle(name, AreaTitleMax)
                if (plan.areas.any { it.title == t && it.id != editId }) e["name"] = "There is already a part of life called $t"
            }
        }
        return e
    }

    /** The change this form makes, or null if it has mistakes. */
    fun save(plan: Plan, today: LocalDate, made: Long): Change? {
        if (errors(plan).isNotEmpty()) return null
        val title = cleanTitle(name)
        return when (kind) {
            Kind.Task -> {
                val old = editId?.let { plan.task(it) }
                val type = if (number) TaskType.Number else TaskType.Once
                val targetValue = if (number) parseNumber(target)!! else 0.0
                val value = if (number && !isNew) parseNumber(reached.ifBlank { "0" }) ?: 0.0 else 0.0
                val finished = if (number) value >= targetValue else old?.finished ?: false
                // `doneOn` keeps its date while the task stays finished, and is today when it becomes finished.
                val doneOn = when {
                    !finished -> null
                    old?.finished == true -> old.doneOn ?: today
                    else -> today
                }
                val t = Task(
                    id = old?.id ?: newId(), sub = sub, title = title, type = type,
                    done = type == TaskType.Once && finished,
                    target = targetValue, value = value,
                    unit = if (number) unit.trim().take(UnitMax) else "",
                    due = dueDate, doneOn = doneOn, made = old?.made ?: made,
                )
                Edits.putTask(plan, t, isNew)
            }
            Kind.Sub -> {
                val old = editId?.let { plan.sub(it) }
                val s = Sub(old?.id ?: newId(), goal, title, startMonth!!, endMonth!!, weight, old?.made ?: made)
                Edits.putSub(plan, s, isNew, moveInside && startMoved(plan))
            }
            Kind.Goal -> {
                val old = editId?.let { plan.goal(it) }
                val g = Goal(old?.id ?: newId(), title, cleanTitle(area, AreaTitleMax), why.trim().take(WhyMax), startMonth!!, endMonth!!, old?.made ?: made)
                Edits.putGoal(plan, g, isNew, moveInside && startMoved(plan), made)
            }
            Kind.Area -> if (isNew) Edits.addArea(plan, title, made) else Edits.renameArea(plan, editId!!, title)
        }
    }

    /** The words for the delete line when editing. */
    fun deleteWords(): String = "Delete this ${kind.noun}"

    fun delete(plan: Plan): Change? = when (kind) {
        Kind.Task -> editId?.let { Edits.deleteTask(plan, it) }
        Kind.Sub -> editId?.let { Edits.deleteSub(plan, it) }
        Kind.Goal -> editId?.let { Edits.deleteGoal(plan, it) }
        Kind.Area -> editId?.let { Edits.deleteArea(plan, it) }
    }
}
