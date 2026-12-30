package app.lifeplan.rules

import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

// The plan's four kinds of item. Plain Kotlin: no Android code in this package.

data class Area(val id: String, val title: String, val hue: Int, val made: Long)

data class Goal(
    val id: String,
    val title: String,
    val area: String,
    val why: String,
    val start: YearMonth,
    val end: YearMonth,
    val made: Long,
)

data class Sub(
    val id: String,
    val goal: String,
    val title: String,
    val start: YearMonth,
    val end: YearMonth,
    val weight: Int,
    val made: Long,
)

enum class TaskType(val key: String) { Once("once"), Number("number") }

data class Task(
    val id: String,
    val sub: String,
    val title: String,
    val type: TaskType,
    val done: Boolean = false,
    val target: Double = 0.0,
    val value: Double = 0.0,
    val unit: String = "",
    val due: LocalDate? = null,
    val doneOn: LocalDate? = null,
    val made: Long,
) {
    val finished: Boolean get() = if (type == TaskType.Once) done else target > 0 && value >= target
}

data class Plan(
    val areas: List<Area> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val subs: List<Sub> = emptyList(),
    val tasks: List<Task> = emptyList(),
) {
    val isEmpty: Boolean get() = areas.isEmpty() && goals.isEmpty() && subs.isEmpty() && tasks.isEmpty()

    fun area(id: String) = areas.firstOrNull { it.id == id }
    fun goal(id: String) = goals.firstOrNull { it.id == id }
    fun sub(id: String) = subs.firstOrNull { it.id == id }
    fun task(id: String) = tasks.firstOrNull { it.id == id }
    fun areaByTitle(title: String) = areas.firstOrNull { it.title == title }

    /** Parts of life keep the order they were made in. */
    fun sortedAreas(): List<Area> = areas.sortedWith(compareBy({ it.made }, { it.id }))
    fun sortedGoals(): List<Goal> = goals.sortedWith(goalOrder)
    fun goalsIn(area: String): List<Goal> = sortedGoals().filter { it.area == area }
    fun subsOf(goal: String): List<Sub> = subs.filter { it.goal == goal }.sortedWith(subOrder)
    fun tasksOf(sub: String): List<Task> = tasks.filter { it.sub == sub }.sortedWith(taskOrder)
    fun tasksOfGoal(goal: String): List<Task> = subsOf(goal).flatMap { tasksOf(it.id) }
    fun goalOfTask(t: Task): Goal? = sub(t.sub)?.let { goal(it.goal) }

    companion object {
        val goalOrder = compareBy<Goal>({ it.start }, { it.end }, { it.made }, { it.id })
        val subOrder = compareBy<Sub>({ it.start }, { it.end }, { it.made }, { it.id })
        /** Tasks by due date, those without one last, then by `made`. */
        val taskOrder = compareBy<Task>({ it.due == null }, { it.due }, { it.made }, { it.id })
    }
}

fun newId(): String = UUID.randomUUID().toString().replace("-", "")

private val idPattern = Regex("^[A-Za-z0-9]{2,40}$")
fun isValidId(id: String) = idPattern.matches(id)

const val TitleMax = 160
const val AreaTitleMax = 40
const val WhyMax = 1000
const val UnitMax = 12

fun cleanTitle(s: String, max: Int = TitleMax) = s.trim().take(max).trim()

/** A new part of life gets the lowest `hue` not yet taken, or 0. */
fun nextHue(areas: List<Area>): Int = (0..7).firstOrNull { h -> areas.none { it.hue == h } } ?: 0
