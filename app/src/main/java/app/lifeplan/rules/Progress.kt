package app.lifeplan.rules

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

private const val Eps = 0.000001

/** Progress and due share, worked out from the tasks upwards. */
class Progress(private val plan: Plan, private val today: LocalDate) {
    private val subCache = HashMap<String, Double>()
    private val subDueCache = HashMap<String, Double>()

    fun task(t: Task): Double = when (t.type) {
        TaskType.Once -> if (t.done) 1.0 else 0.0
        TaskType.Number -> if (t.target <= 0) 0.0 else (t.value / t.target).coerceIn(0.0, 1.0)
    }

    /** A task counts as finished for the due share if its due date is before today. */
    private fun taskDue(t: Task): Double = if (t.due != null && t.due < today) 1.0 else 0.0

    fun sub(id: String): Double = subCache.getOrPut(id) { subShare(id, ::task) { it.value } }
    fun subDue(id: String): Double = subDueCache.getOrPut(id) { subShare(id, ::taskDue) { if (taskDue(it) > 0) it.target else 0.0 } }

    private fun subShare(id: String, each: (Task) -> Double, amount: (Task) -> Double): Double {
        val tasks = plan.tasks.filter { it.sub == id }
        if (tasks.isEmpty()) return 0.0
        if (sameUnitNumbers(tasks)) {
            val targets = tasks.sumOf { it.target }
            return if (targets <= 0) 0.0 else (tasks.sumOf(amount) / targets).coerceIn(0.0, 1.0)
        }
        return tasks.sumOf(each) / tasks.size
    }

    fun goal(id: String): Double = weighted(id, ::sub)
    fun goalDue(id: String): Double = weighted(id, ::subDue)

    private fun weighted(goal: String, f: (String) -> Double): Double {
        val subs = plan.subs.filter { it.goal == goal }
        val w = subs.sumOf { it.weight }
        if (subs.isEmpty() || w == 0) return 0.0
        return subs.sumOf { f(it.id) * it.weight } / w
    }

    /** Parts of life and the whole plan: the plain average of their goals. */
    fun area(title: String): Double = average(plan.goals.filter { it.area == title })
    fun all(): Double = average(plan.goals)

    private fun average(goals: List<Goal>) = if (goals.isEmpty()) 0.0 else goals.sumOf { goal(it.id) } / goals.size

    /** What a goal says about itself. */
    fun goalState(g: Goal): String {
        val tasks = plan.tasksOfGoal(g.id)
        if (tasks.isEmpty()) return "Add tasks to start tracking"
        val p = goal(g.id)
        val due = goalDue(g.id)
        if (p >= 1 - Eps) return "Goal reached"
        if (p < due - Eps) return "Behind: ${percent(due)} was due by today"
        if (g.start > YearMonth.from(today) && p < Eps) return "Starts in ${Words.monthYear(g.start)}"
        val dueText = if (due < Eps) "nothing is due yet" else "${percent(due)} was due by today"
        return if (p > due + Eps) "Ahead: $dueText" else "On track: $dueText"
    }

    companion object {
        fun sameUnitNumbers(tasks: List<Task>): Boolean =
            tasks.isNotEmpty() && tasks.all { it.type == TaskType.Number } && tasks.map { it.unit }.distinct().size == 1

        /** Whole numbers; above 0 shows at least 1%, below 100% shows at most 99%. */
        fun percentValue(share: Double): Int {
            val r = (share * 100).roundToInt()
            return when {
                share > Eps && r == 0 -> 1
                share < 1 - Eps && r == 100 -> 99
                else -> r.coerceIn(0, 100)
            }
        }

        fun percent(share: Double) = "${percentValue(share)}%"

        fun equal(a: Double, b: Double) = abs(a - b) < Eps
    }
}
