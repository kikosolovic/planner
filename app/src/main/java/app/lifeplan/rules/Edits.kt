package app.lifeplan.rules

import java.time.LocalDate
import java.time.YearMonth

/** A change to the plan and the words that name it on the More screen. */
data class Change(val plan: Plan, val label: String)

/** Rules for changing and deleting. Each returns the new plan; none of them touches storage. */
object Edits {
    fun tick(plan: Plan, id: String, today: LocalDate): Change? {
        val t = plan.task(id) ?: return null
        val nt = when (t.type) {
            TaskType.Once -> if (t.done) t.copy(done = false, doneOn = null) else t.copy(done = true, doneOn = today)
            TaskType.Number -> if (t.finished) t.copy(value = 0.0, doneOn = null) else t.copy(value = t.target, doneOn = today)
        }
        val word = if (nt.finished) "ticked" else "unticked"
        return Change(replaceTask(plan, nt), "$word ${Words.quoted(t.title)}")
    }

    /** Adds an amount to a `number` task; a minus takes some off. */
    fun logProgress(plan: Plan, id: String, amount: Double, today: LocalDate): Change? {
        val t = plan.task(id) ?: return null
        if (t.type != TaskType.Number) return null
        val value = (t.value + amount).coerceAtLeast(0.0)
        val nt = withValue(t, value, today)
        return Change(replaceTask(plan, nt), "logged progress on ${Words.quoted(t.title)}")
    }

    /** A `number` task is finished when `value` reaches `target`; `doneOn` follows. */
    fun withValue(t: Task, value: Double, today: LocalDate): Task {
        val v = t.copy(value = value)
        return when {
            v.finished && !t.finished -> v.copy(doneOn = today)
            v.finished -> v.copy(doneOn = t.doneOn ?: today)
            else -> v.copy(doneOn = null)
        }
    }

    private fun replaceTask(plan: Plan, t: Task) = plan.copy(tasks = plan.tasks.map { if (it.id == t.id) t else it })

    fun deleteTask(plan: Plan, id: String): Change? {
        val t = plan.task(id) ?: return null
        return Change(plan.copy(tasks = plan.tasks.filter { it.id != id }), "deleted ${Words.quoted(t.title)}")
    }

    /** Deleting a sub-goal deletes its tasks. */
    fun deleteSub(plan: Plan, id: String): Change? {
        val s = plan.sub(id) ?: return null
        return Change(
            plan.copy(subs = plan.subs.filter { it.id != id }, tasks = plan.tasks.filter { it.sub != id }),
            "deleted ${Words.quoted(s.title)}",
        )
    }

    /** Deleting a goal deletes its sub-goals and tasks. */
    fun deleteGoal(plan: Plan, id: String): Change? {
        val g = plan.goal(id) ?: return null
        val subIds = plan.subs.filter { it.goal == id }.map { it.id }.toSet()
        return Change(
            plan.copy(
                goals = plan.goals.filter { it.id != id },
                subs = plan.subs.filter { it.goal != id },
                tasks = plan.tasks.filter { it.sub !in subIds },
            ),
            "deleted ${Words.quoted(g.title)}",
        )
    }

    /** A part of life can only be deleted once it has no goals. */
    fun canDeleteArea(plan: Plan, id: String): Boolean {
        val a = plan.area(id) ?: return false
        return plan.goals.none { it.area == a.title }
    }

    fun deleteArea(plan: Plan, id: String): Change? {
        val a = plan.area(id) ?: return null
        if (!canDeleteArea(plan, id)) return null
        return Change(plan.copy(areas = plan.areas.filter { it.id != id }), "deleted ${Words.quoted(a.title)}")
    }

    fun addArea(plan: Plan, title: String, made: Long): Change {
        val a = Area(newId(), cleanTitle(title, AreaTitleMax), nextHue(plan.areas), made)
        return Change(plan.copy(areas = plan.areas + a), "added ${Words.quoted(a.title)}")
    }

    /** Renaming a part of life renames it in its goals too. */
    fun renameArea(plan: Plan, id: String, title: String): Change? {
        val a = plan.area(id) ?: return null
        val t = cleanTitle(title, AreaTitleMax)
        return Change(
            plan.copy(
                areas = plan.areas.map { if (it.id == id) it.copy(title = t) else it },
                goals = plan.goals.map { if (it.area == a.title) it.copy(area = t) else it },
            ),
            "changed ${Words.quoted(t)}",
        )
    }

    /** Makes sure a goal's part of life exists, as the web version does. */
    fun ensureArea(plan: Plan, title: String, made: Long): Plan {
        if (title.isEmpty() || plan.areaByTitle(title) != null) return plan
        return plan.copy(areas = plan.areas + Area(newId(), title, nextHue(plan.areas), made))
    }

    fun newGoal(plan: Plan, title: String, area: String, today: LocalDate, made: Long): Change {
        val start = Dates.defaultStart(today)
        val g = Goal(newId(), cleanTitle(title), area, "", start, Dates.defaultGoalEnd(start), made)
        return Change(ensureArea(plan, area, made).copy(goals = plan.goals + g), "added ${Words.quoted(g.title)}")
    }

    /** A new sub-goal ends with its goal. */
    fun newSub(plan: Plan, title: String, goal: String, today: LocalDate, made: Long): Change? {
        val g = plan.goal(goal) ?: return null
        val start = Dates.defaultStart(today)
        val s = Sub(newId(), goal, cleanTitle(title), start, maxOf(g.end, start), 1, made)
        return Change(plan.copy(subs = plan.subs + s), "added ${Words.quoted(s.title)}")
    }

    fun newTask(plan: Plan, title: String, sub: String, made: Long): Change? {
        plan.sub(sub) ?: return null
        val t = Task(newId(), sub, cleanTitle(title), TaskType.Once, made = made)
        return Change(plan.copy(tasks = plan.tasks + t), "added ${Words.quoted(t.title)}")
    }

    fun putGoal(plan: Plan, g: Goal, isNew: Boolean, moveInside: Boolean, made: Long): Change {
        var p = ensureArea(plan, g.area, made)
        val old = plan.goal(g.id)
        p = if (old == null) p.copy(goals = p.goals + g) else p.copy(goals = p.goals.map { if (it.id == g.id) g else it })
        if (old != null && moveInside) {
            val delta = Dates.monthsBetween(old.start, g.start)
            if (delta != 0L) p = moveGoalInside(p, g.id, delta)
        }
        return Change(p, "${if (isNew) "added" else "changed"} ${Words.quoted(g.title)}")
    }

    fun putSub(plan: Plan, s: Sub, isNew: Boolean, moveInside: Boolean): Change {
        val old = plan.sub(s.id)
        var p = if (old == null) plan.copy(subs = plan.subs + s) else plan.copy(subs = plan.subs.map { if (it.id == s.id) s else it })
        if (old != null && moveInside) {
            val delta = Dates.monthsBetween(old.start, s.start)
            if (delta != 0L) p = moveTasks(p, setOf(s.id), delta)
        }
        return Change(p, "${if (isNew) "added" else "changed"} ${Words.quoted(s.title)}")
    }

    fun putTask(plan: Plan, t: Task, isNew: Boolean): Change {
        val p = if (isNew) plan.copy(tasks = plan.tasks + t) else plan.copy(tasks = plan.tasks.map { if (it.id == t.id) t else it })
        return Change(p, "${if (isNew) "added" else "changed"} ${Words.quoted(t.title)}")
    }

    /** Moves the sub-goals of a goal and the due dates of their unfinished tasks. */
    fun moveGoalInside(plan: Plan, goal: String, months: Long): Plan {
        val ids = plan.subs.filter { it.goal == goal }.map { it.id }.toSet()
        val p = plan.copy(subs = plan.subs.map {
            if (it.id in ids) it.copy(start = it.start.plusMonths(months), end = it.end.plusMonths(months)) else it
        })
        return moveTasks(p, ids, months)
    }

    private fun moveTasks(plan: Plan, subs: Set<String>, months: Long): Plan = plan.copy(tasks = plan.tasks.map {
        if (it.sub in subs && !it.finished && it.due != null) it.copy(due = Dates.moveDate(it.due, months)) else it
    })

    /** Moving the start moves the end by as many months, unless the end was changed too. */
    fun followStart(oldStart: YearMonth, newStart: YearMonth, end: YearMonth): YearMonth =
        end.plusMonths(Dates.monthsBetween(oldStart, newStart))
}
