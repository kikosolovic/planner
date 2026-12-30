package app.lifeplan.rules

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.floor

/** The backup file shared with the web version. */
object Backup {
    const val AppName = "life-plan-tracker"
    const val Version = 2

    fun fileName(today: LocalDate) = "life-plan-backup-$today.json"

    sealed interface Result {
        data class Found(val plan: Plan) : Result {
            fun describe(replacing: Boolean): String {
                val parts = listOf(
                    Words.count(plan.goals.size, "goal"),
                    Words.count(plan.subs.size, "sub-goal"),
                    Words.count(plan.tasks.size, "task"),
                )
                val head = "This backup has ${Words.list(parts)}."
                return if (replacing) "$head It replaces the plan you have now." else head
            }
        }
        data object NotABackup : Result {
            const val Message = "That isn't a backup from this app."
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun read(text: String, today: LocalDate): Result {
        val root = try {
            json.parseToJsonElement(text.trim().removePrefix("\uFEFF")) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return Result.NotABackup
        val items = root["items"] as? JsonObject ?: return Result.NotABackup
        val plan = readItems(items, today)
        return if (plan.isEmpty) Result.NotABackup else Result.Found(plan)
    }

    private fun readItems(items: JsonObject, today: LocalDate): Plan {
        val areas = mutableListOf<Area>()
        val goals = mutableListOf<Goal>()
        val subs = mutableListOf<Sub>()
        val tasks = mutableListOf<Task>()
        var order = 0L
        for ((id, el) in items) {
            order++
            val o = el as? JsonObject ?: continue
            if (!isValidId(id)) continue
            val made = o.long("made") ?: order
            when (o.str("kind")) {
                "area" -> {
                    val title = cleanTitle(o.str("title"), AreaTitleMax)
                    if (title.isEmpty() || areas.any { it.title == title }) continue
                    areas += Area(id, title, (o.long("hue") ?: 0L).coerceIn(0, 7).toInt(), made)
                }
                "goal" -> {
                    val title = cleanTitle(o.str("title"))
                    if (title.isEmpty()) continue
                    var start = month(o.str("start"))
                    var end = month(o.str("end"))
                    if (start == null) start = end ?: Dates.defaultStart(today)
                    if (end == null || end < start) end = start
                    goals += Goal(id, title, cleanTitle(o.str("area"), AreaTitleMax), o.str("why").trim().take(WhyMax), start, end, made)
                }
                "sub" -> {
                    val title = cleanTitle(o.str("title"))
                    if (title.isEmpty()) continue
                    subs += Sub(
                        id, o.str("goal"), title,
                        month(o.str("start")) ?: YearMonth.of(1, 1), month(o.str("end")) ?: YearMonth.of(1, 1),
                        (o.long("weight") ?: 1L).coerceIn(1, 5).toInt(), made,
                    )
                }
                "task" -> {
                    val title = cleanTitle(o.str("title"))
                    if (title.isEmpty()) continue
                    val number = o.str("type") == TaskType.Number.key
                    var target = o.double("target") ?: 1.0
                    if (target <= 0 || target.isNaN()) target = 1.0
                    val value = (o.double("value") ?: 0.0).let { if (it.isNaN() || it < 0) 0.0 else it }
                    tasks += Task(
                        id = id, sub = o.str("sub"), title = title,
                        type = if (number) TaskType.Number else TaskType.Once,
                        done = !number && (o.bool("done") ?: false),
                        target = if (number) target else 0.0,
                        value = if (number) value else 0.0,
                        unit = if (number) o.str("unit").trim().take(UnitMax) else "",
                        due = day(o.str("due")), doneOn = day(o.str("doneOn")), made = made,
                    )
                }
                else -> continue
            }
        }
        // Sub-goals whose goal is missing and tasks whose sub-goal is missing are skipped.
        val goalById = goals.associateBy { it.id }
        val keptSubs = subs.mapNotNull { s ->
            val g = goalById[s.goal] ?: return@mapNotNull null
            val start = if (s.start.year == 1) g.start else s.start
            var end = if (s.end.year == 1) g.end else s.end
            if (end < start) end = start
            s.copy(start = start, end = end)
        }
        val subIds = keptSubs.map { it.id }.toSet()
        val keptTasks = tasks.filter { it.sub in subIds }
        // Missing parts of life come from the goals' area texts, each as old as its earliest goal.
        for (g in goals.sortedBy { it.made }) {
            if (g.area.isNotEmpty() && areas.none { it.title == g.area }) {
                areas += Area(newId(), g.area, nextHue(areas), g.made)
            }
        }
        return Plan(areas, goals, keptSubs, keptTasks)
    }

    fun write(plan: Plan, today: LocalDate): String {
        val items = buildJsonObject {
            for (a in plan.sortedAreas()) put(a.id, buildJsonObject {
                put("kind", "area"); put("title", a.title); put("hue", a.hue); put("made", a.made)
            })
            for (g in plan.goals.sortedBy { it.made }) put(g.id, buildJsonObject {
                put("kind", "goal"); put("title", g.title); put("area", g.area); put("why", g.why)
                put("start", g.start.toString()); put("end", g.end.toString()); put("made", g.made)
            })
            for (s in plan.subs.sortedBy { it.made }) put(s.id, buildJsonObject {
                put("kind", "sub"); put("goal", s.goal); put("title", s.title)
                put("start", s.start.toString()); put("end", s.end.toString()); put("weight", s.weight); put("made", s.made)
            })
            for (t in plan.tasks.sortedBy { it.made }) put(t.id, buildJsonObject {
                put("kind", "task"); put("sub", t.sub); put("title", t.title); put("type", t.type.key)
                if (t.type == TaskType.Once) {
                    put("done", t.done)
                } else {
                    put("target", num(t.target)); put("value", num(t.value)); put("unit", t.unit)
                }
                put("due", t.due?.toString() ?: ""); put("doneOn", t.doneOn?.toString() ?: ""); put("made", t.made)
            })
        }
        val root = buildJsonObject {
            put("app", AppName); put("version", Version); put("saved", today.toString()); put("items", items)
        }
        return root.toString()
    }

    private fun num(x: Double): JsonPrimitive =
        if (x == floor(x) && x < 1e15) JsonPrimitive(x.toLong()) else JsonPrimitive(x)

    private fun JsonObject.prim(k: String): JsonPrimitive? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }
    private fun JsonObject.str(k: String): String = prim(k)?.contentOrNull ?: ""
    private fun JsonObject.long(k: String): Long? = prim(k)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
    private fun JsonObject.double(k: String): Double? = prim(k)?.doubleOrNull
    private fun JsonObject.bool(k: String): Boolean? = prim(k)?.booleanOrNull

    private val monthPattern = Regex("^\\d{4}-\\d{2}$")
    private val dayPattern = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun month(s: String): YearMonth? =
        if (monthPattern.matches(s)) runCatching { YearMonth.parse(s) }.getOrNull() else null

    fun day(s: String): LocalDate? =
        if (dayPattern.matches(s)) runCatching { LocalDate.parse(s) }.getOrNull() else null

    @Suppress("unused")
    private fun JsonElement.isNull() = this is JsonNull
}
