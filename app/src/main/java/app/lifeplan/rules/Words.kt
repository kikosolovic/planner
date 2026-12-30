package app.lifeplan.rules

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How the app writes dates, periods, numbers and counts. */
object Words {
    private val numberFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    fun number(x: Double): String = numberFormat.format(x)

    /** `€2,000` for a symbol, `120 km` for a word. */
    fun amount(x: Double, unit: String): String = when {
        unit.isBlank() -> number(x)
        unit.length <= 2 && unit.none { it.isLetterOrDigit() } -> "$unit${number(x)}"
        else -> "${number(x)} $unit"
    }

    fun monthName(m: Int): String = java.time.Month.of(m).getDisplayName(TextStyle.FULL, Locale.UK)
    fun monthShort(m: Int): String = java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.UK).take(3)
    fun monthYear(ym: YearMonth) = "${monthName(ym.monthValue)} ${ym.year}"

    private fun farAway(d: LocalDate, today: LocalDate) =
        d.isAfter(today.plusMonths(10)) || d.isBefore(today.minusMonths(10))

    /** `today`, `tomorrow` or `28 February`, with the year when it is more than ten months away. */
    fun date(d: LocalDate, today: LocalDate, short: Boolean = false): String = when (d) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> {
            val m = if (short) monthShort(d.monthValue) else monthName(d.monthValue)
            if (farAway(d, today)) "${d.dayOfMonth} $m ${d.year}" else "${d.dayOfMonth} $m"
        }
    }

    /** A date in the middle of a sentence keeps `today` lowercase; at the start it is capitalised. */
    fun dateStart(d: LocalDate, today: LocalDate) = date(d, today).replaceFirstChar { it.uppercase() }

    /** `2027`, `2027 to 2029`, `January 2027`, `January to July 2027` or `October 2029 to June 2030`. */
    fun period(start: YearMonth, end: YearMonth): String {
        val e = if (end < start) start else end
        val wholeYears = start.monthValue == 1 && e.monthValue == 12
        return when {
            start == e -> monthYear(start)
            start.year == e.year && wholeYears -> "${start.year}"
            start.year == e.year -> "${monthName(start.monthValue)} to ${monthName(e.monthValue)} ${e.year}"
            wholeYears -> "${start.year} to ${e.year}"
            else -> "${monthYear(start)} to ${monthYear(e)}"
        }
    }

    fun count(n: Int, one: String, many: String = one + "s") = "${number(n.toDouble())} ${if (n == 1) one else many}"

    /** `a, b and c`. */
    fun list(parts: List<String>): String = when (parts.size) {
        0 -> ""
        1 -> parts[0]
        else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }

    fun quoted(s: String) = "\u201C$s\u201D"
}

/** Dates and the order of the plan. */
object Dates {
    fun isOverdue(t: Task, today: LocalDate) = !t.finished && t.due != null && t.due < today

    fun inThisWeek(d: LocalDate, today: LocalDate) = !d.isBefore(today) && !d.isAfter(today.plusDays(6))

    /** A new goal or sub-goal starts this month, or next month from the 25th on. */
    fun defaultStart(today: LocalDate): YearMonth =
        YearMonth.from(today).let { if (today.dayOfMonth >= 25) it.plusMonths(1) else it }

    /** A goal ends eleven months after it starts. */
    fun defaultGoalEnd(start: YearMonth): YearMonth = start.plusMonths(11)

    fun monthsBetween(a: YearMonth, b: YearMonth): Long = ChronoUnit.MONTHS.between(a, b)

    /** Moving by months makes the 31st the last day of a shorter month. */
    fun moveDate(d: LocalDate, months: Long): LocalDate = d.plusMonths(months)

    fun endOfMonth(today: LocalDate): LocalDate = YearMonth.from(today).atEndOfMonth()
}

/** The title and the line under it on the Timeline. */
object Summary {
    fun openTasks(plan: Plan): List<Task> = plan.tasks.filter { !it.finished }.sortedWith(Plan.taskOrder)

    fun title(plan: Plan, today: LocalDate): String {
        val open = openTasks(plan)
        val overdue = open.count { Dates.isOverdue(it, today) }
        if (overdue > 0) return "${Words.count(overdue, "task")} overdue"
        val week = open.count { it.due != null && Dates.inThisWeek(it.due, today) }
        if (week > 0) return "${Words.count(week, "task")} due this week"
        return "Nothing due this week"
    }

    /** The first open task, and the line that names it. */
    fun firstOpen(plan: Plan): Task? = openTasks(plan).firstOrNull()

    fun line(plan: Plan, today: LocalDate): String? {
        val t = firstOpen(plan) ?: return null
        val due = t.due
        return when {
            due == null -> "Next: ${t.title}"
            due < today -> "Start with: ${t.title}, due ${Words.date(due, today, short = true)}"
            else -> "Next: ${t.title}, by ${Words.date(due, today, short = true)}"
        }
    }
}

/** The headings of the Tasks screen. */
object TaskList {
    data class Section(val heading: String, val tasks: List<Task>)

    data class Lists(val open: List<Section>, val later: List<Section>, val laterCount: Int, val finished: List<Task>)

    fun build(plan: Plan, today: LocalDate): Lists {
        val open = Summary.openTasks(plan)
        val thisMonth = YearMonth.from(today)
        val lastMonth = thisMonth.plusMonths(6)
        val overdue = mutableListOf<Task>()
        val week = mutableListOf<Task>()
        val months = sortedMapOf<YearMonth, MutableList<Task>>()
        val later = sortedMapOf<Int, MutableList<Task>>()
        val noDate = mutableListOf<Task>()
        for (t in open) {
            val d = t.due
            when {
                d == null -> noDate += t
                d < today -> overdue += t
                Dates.inThisWeek(d, today) -> week += t
                YearMonth.from(d) <= lastMonth -> months.getOrPut(YearMonth.from(d)) { mutableListOf() } += t
                else -> later.getOrPut(d.year) { mutableListOf() } += t
            }
        }
        val sections = buildList {
            if (overdue.isNotEmpty()) add(Section("Overdue", overdue))
            if (week.isNotEmpty()) add(Section("This week", week))
            for ((ym, ts) in months) {
                val name = Words.monthName(ym.monthValue)
                add(Section(if (ym.year == today.year) name else "$name ${ym.year}", ts))
            }
            if (noDate.isNotEmpty()) add(Section("No date", noDate))
        }
        val laterSections = later.map { (year, ts) -> Section(year.toString(), ts) }
        val finished = plan.tasks.filter { it.finished }
            .sortedWith(compareByDescending<Task> { it.doneOn ?: LocalDate.MIN }.thenByDescending { it.made })
        return Lists(sections, laterSections, laterSections.sumOf { it.tasks.size }, finished)
    }

    /** `30 June, First year`, `€2,000 of €3,000, 31 March, €12,000 in 2028` or `Overdue since 31 October, Working prototype`. */
    fun line(t: Task, plan: Plan, today: LocalDate): String {
        val parts = mutableListOf<String>()
        if (t.type == TaskType.Number) parts += "${Words.amount(t.value, t.unit)} of ${Words.amount(t.target, t.unit)}"
        val due = t.due
        when {
            t.finished && t.doneOn != null -> parts += "Done ${Words.date(t.doneOn, today)}"
            t.finished -> parts += "Done"
            due != null && due < today -> parts.add(0, "Overdue since ${Words.date(due, today)}")
            due != null -> parts += Words.date(due, today)
        }
        plan.sub(t.sub)?.let { parts += it.title }
        return parts.joinToString(", ").replaceFirstChar { it.uppercase() }
    }
}
