package app.lifeplan.data

import app.lifeplan.rules.Area
import app.lifeplan.rules.Backup
import app.lifeplan.rules.Goal
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Sub
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskType
import java.time.YearMonth

/** Turns plan items into table rows and back. */
object Rows {
    fun of(a: Area) = AreaRow(a.id, a.title, a.hue, a.made)
    fun of(g: Goal) = GoalRow(g.id, g.title, g.area, g.why, g.start.toString(), g.end.toString(), g.made)
    fun of(s: Sub) = SubRow(s.id, s.goal, s.title, s.start.toString(), s.end.toString(), s.weight, s.made)
    fun of(t: Task) = TaskRow(
        t.id, t.sub, t.title, t.type.key, t.done, t.target, t.value, t.unit,
        t.due?.toString() ?: "", t.doneOn?.toString() ?: "", t.made,
    )

    private fun month(s: String) = Backup.month(s) ?: YearMonth.of(2000, 1)

    fun area(r: AreaRow) = Area(r.id, r.title, r.hue, r.made)
    fun goal(r: GoalRow) = Goal(r.id, r.title, r.area, r.why, month(r.start), month(r.end), r.made)
    fun sub(r: SubRow) = Sub(r.id, r.goal, r.title, month(r.start), month(r.end), r.weight, r.made)
    fun task(r: TaskRow) = Task(
        id = r.id, sub = r.sub, title = r.title,
        type = if (r.type == TaskType.Number.key) TaskType.Number else TaskType.Once,
        done = r.done, target = r.target, value = r.value, unit = r.unit,
        due = Backup.day(r.due), doneOn = Backup.day(r.doneOn), made = r.made,
    )

    fun plan(areas: List<AreaRow>, goals: List<GoalRow>, subs: List<SubRow>, tasks: List<TaskRow>) =
        Plan(areas.map(::area), goals.map(::goal), subs.map(::sub), tasks.map(::task))
}
