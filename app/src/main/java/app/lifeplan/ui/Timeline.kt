package app.lifeplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lifeplan.data.SettingsValues
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Progress
import app.lifeplan.rules.Summary
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskType
import app.lifeplan.rules.Words
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private fun monthIndex(ym: YearMonth) = ym.year * 12 + ym.monthValue - 1
private fun dayPos(d: LocalDate) = monthIndex(YearMonth.from(d)) + (d.dayOfMonth - 0.5f) / d.lengthOfMonth()
private fun monthOf(index: Int): YearMonth = YearMonth.of(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1)

enum class Zoom(val word: String, val months: Int) { All("All", 0), Year("Year", 12), Quarter("Quarter", 3), Month("Month", 1) }

@Composable
fun TimelineScreen(
    model: AppModel, plan: Plan, today: LocalDate,
    onOpenGoal: (String, String?) -> Unit, onAddGoal: () -> Unit, onRestore: () -> Unit,
) {
    if (plan.goals.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle("Your plan starts here", "Set out a goal, split it into sub-goals and tasks, and follow your progress.")
            Row(Modifier.padding(horizontal = Edge, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                YellowButton("Add a goal", onClick = onAddGoal)
                Word("Restore a backup", style = Type.Body) { onRestore() }
            }
        }
        return
    }
    val settings by model.settingsValues.collectAsStateWithLifecycle()
    val first = Summary.firstOpen(plan)
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(Summary.title(plan, today), Summary.line(plan, today), onUnder = first?.let { t ->
            { plan.goalOfTask(t)?.let { onOpenGoal(it.id, t.sub) } }
        })
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            TimelineView(model, plan, today, settings, constraints.maxWidth.toFloat(), onOpenGoal, onAddGoal)
        }
    }
}

/** Where the view is: the width of a month in px, the month at the left edge, and how far it is scrolled down. */
private class View(mw: Float, start: Float, scroll: Float) {
    var mw by mutableFloatStateOf(mw)
    var start by mutableFloatStateOf(start)
    var scroll by mutableFloatStateOf(scroll)
}

private sealed interface Hit {
    val rect: Rect
    data class GoalRow(override val rect: Rect, val goal: String) : Hit
    data class SubLine(override val rect: Rect, val goal: String, val sub: String) : Hit
    data class AddGoal(override val rect: Rect) : Hit
}

@Composable
private fun TimelineView(
    model: AppModel, plan: Plan, today: LocalDate, settings: SettingsValues, widthPx: Float,
    onOpenGoal: (String, String?) -> Unit, onAddGoal: () -> Unit,
) {
    val density = LocalDensity.current
    val dp = density.density
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val progress = remember(plan, today) { Progress(plan, today) }
    val goals = remember(plan) { plan.sortedGoals() }
    val todayPos = dayPos(today)

    // The whole plan, always including today, for `All`.
    val (allFrom, allTo) = remember(plan, today) {
        var from = monthIndex(YearMonth.from(today)).toFloat()
        var to = from + 1
        for (g in goals) {
            val subs = plan.subsOf(g.id)
            from = min(from, monthIndex(subs.fold(g.start) { a, s -> minOf(a, s.start) }).toFloat())
            to = max(to, monthIndex(subs.fold(g.end) { a, s -> maxOf(a, s.end) }) + 1f)
        }
        from to to
    }
    val edge = Edge.value * dp

    fun preset(z: Zoom): Pair<Float, Float> = when (z) {
        Zoom.All -> {
            val mw = (widthPx - 2 * edge) / (allTo - allFrom)
            mw to allFrom - edge / mw
        }
        else -> {
            val mw = widthPx / z.months
            mw to todayPos - 54 * dp / mw
        }
    }

    var zoom by rememberSaveable { mutableStateOf<String?>(null) }
    val view = remember { View(0f, 0f, 0f) }
    var ready by remember { mutableStateOf(false) }
    // Opens with the last zoom: a named one, or the width of a month after pinching with today 54 dp from the left.
    LaunchedEffect(widthPx, settings.loaded, allFrom, allTo) {
        if (!settings.loaded || (ready && zoom != null)) return@LaunchedEffect
        val named = Zoom.entries.firstOrNull { it.word == (zoom ?: settings.zoom) }
        if (named != null) {
            val (mw, start) = preset(named); view.mw = mw; view.start = start; zoom = named.word
        } else {
            val mw = max(settings.monthWidth, 1f) * dp
            view.mw = mw; view.start = todayPos - 54 * dp / mw; zoom = ""
        }
        ready = true
    }
    // Remember the zoom once pinching has stopped.
    LaunchedEffect(view.mw, zoom) {
        if (!ready) return@LaunchedEffect
        delay(400)
        model.setZoom(zoom ?: "", view.mw / dp)
    }
    if (!ready) return

    val hits = remember { ArrayList<Hit>() }
    var contentHeight by remember { mutableFloatStateOf(0f) }
    var viewHeight by remember { mutableFloatStateOf(0f) }
    val minMw = min(preset(Zoom.All).first * 0.5f, 2 * dp)
    val maxMw = 1500 * dp

    Column(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        if (gestureZoom != 1f) {
                            val at = view.start + centroid.x / view.mw
                            view.mw = (view.mw * gestureZoom).coerceIn(minMw, maxMw)
                            view.start = at - centroid.x / view.mw
                            zoom = ""
                        }
                        view.start -= pan.x / view.mw
                        view.scroll = (view.scroll - pan.y).coerceIn(0f, max(0f, contentHeight - viewHeight))
                    }
                }
                .pointerInput(plan) {
                    detectTapGestures { p ->
                        val y = p.y
                        val hit = hits.firstOrNull { it is Hit.SubLine && it.rect.contains(Offset(p.x, y)) }
                            ?: hits.firstOrNull { it.rect.contains(Offset(p.x, y)) }
                        when (hit) {
                            is Hit.SubLine -> onOpenGoal(hit.goal, hit.sub)
                            is Hit.GoalRow -> onOpenGoal(hit.goal, null)
                            is Hit.AddGoal -> onAddGoal()
                            null -> {}
                        }
                    }
                }
                .semantics {
                    contentDescription = "Timeline. " + goals.joinToString(". ") { g ->
                        "${g.title}, ${Progress.percent(progress.goal(g.id))}, ${progress.goalState(g)}"
                    }
                    // Android allows at most 32 actions for one element, counting its own, so 24.
                    customActions = listOf(CustomAccessibilityAction("Add a goal") { onAddGoal(); true }) +
                        goals.take(23).map { g -> CustomAccessibilityAction("Open ${g.title}") { onOpenGoal(g.id, null); true } }
                },
        ) {
            viewHeight = size.height
            hits.clear()
            contentHeight = drawTimeline(plan, goals, progress, today, view, measurer, hits)
            view.scroll = view.scroll.coerceIn(0f, max(0f, contentHeight - viewHeight))
        }
        val todayVisible = (todayPos - view.start) * view.mw in 0f..widthPx
        Row(Modifier.fillMaxWidth().padding(start = Edge, end = Edge), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Choice(Zoom.entries.toList(), Zoom.entries.firstOrNull { it.word == zoom }, { it.word }) {
                val (mw, start) = preset(it); view.mw = mw; view.start = start; zoom = it.word
            }
            Spacer(Modifier.weight(1f))
            if (!todayVisible) Word("Today", style = Type.Body, color = Palette.Ash) { view.start = todayPos - 54 * dp / view.mw }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Draws the timeline and returns the height of its rows. */
private fun DrawScope.drawTimeline(
    plan: Plan, goals: List<app.lifeplan.rules.Goal>, progress: Progress, today: LocalDate,
    view: View, measurer: TextMeasurer, hits: MutableList<Hit>,
): Float {
    val dp = density
    val mwDp = view.mw / dp
    val showMonths = mwDp >= 25
    val showNames = mwDp >= 25
    val showTaskNames = mwDp >= 70
    val fullMonths = mwDp >= 70
    val showDays = mwDp >= 200
    fun x(m: Float) = (m - view.start) * view.mw
    val w = size.width
    val small = Type.Small.copy(fontSize = Type.Small.fontSize)
    val headerH = (if (showDays) 46 else 28) * dp
    val top = headerH + 10 * dp

    fun text(s: String, style: TextStyle, maxWidth: Float = Float.MAX_VALUE): TextLayoutResult =
        measurer.measure(s, style, overflow = TextOverflow.Ellipsis, maxLines = 1, softWrap = false,
            constraints = if (maxWidth == Float.MAX_VALUE) Constraints() else Constraints(maxWidth = max(1, maxWidth.toInt())))

    // ---- Header: years, months, days and today ----
    val firstM = floor(view.start).toInt() - 1
    val lastM = ceil(view.start + w / view.mw).toInt() + 1
    val todayX = x(dayPos(today))
    val todayLabel = text("Today", small.copy(color = Palette.Yellow, fontWeight = FontWeight.Bold))
    val todayLabelLeft = todayX - todayLabel.size.width / 2f
    val todayRect = Rect(todayLabelLeft - 6 * dp, 0f, todayLabelLeft + todayLabel.size.width + 6 * dp, headerH)
    val step = if (!showMonths) 12 else 1
    for (m in firstM..lastM) {
        val ym = monthOf(m)
        val isYear = ym.monthValue == 1
        if (!showMonths && !isYear) continue
        val lx = x(m.toFloat())
        drawLine(Palette.Iron, Offset(lx, 0f), Offset(lx, size.height), 1 * dp)
        val label = when {
            !showMonths -> ym.year.toString()
            isYear && !fullMonths -> ym.year.toString()
            isYear -> "${Words.monthName(1)} ${ym.year}"
            fullMonths -> Words.monthName(ym.monthValue)
            else -> Words.monthShort(ym.monthValue)
        }
        val t = text(label, small)
        val r = Rect(lx + 6 * dp, 0f, lx + 6 * dp + t.size.width, headerH)
        // A label that doesn't fit its month or year is left out rather than cut.
        if (!r.overlaps(todayRect) && t.size.width <= view.mw * step - 8 * dp) drawText(t, topLeft = Offset(lx + 6 * dp, 2 * dp))
        if (showDays) {
            val len = ym.lengthOfMonth()
            for (d in listOf(5, 10, 15, 20, 25)) {
                val dx = x(m + (d - 0.5f) / len)
                val dt = text(d.toString(), small.copy(fontFeatureSettings = "tnum"))
                val dr = Rect(dx - dt.size.width / 2f, 24 * dp, dx + dt.size.width / 2f, headerH)
                if (!dr.overlaps(todayRect)) drawText(dt, topLeft = Offset(dr.left, 24 * dp))
            }
        }
    }
    // When the line of the month (or year) at the left edge is out of view, its name stays at the edge.
    run {
        val m = floor(view.start).toInt()
        val ym = monthOf(m)
        val label = when {
            !showMonths -> ym.year.toString()
            fullMonths -> "${Words.monthName(ym.monthValue)} ${ym.year}"
            else -> "${Words.monthShort(ym.monthValue)} ${ym.year}"
        }
        val t = text(label, small)
        val nextX = x(if (showMonths) m + 1f else ((ym.year + 1) * 12).toFloat())
        val r = Rect(6 * dp, 0f, 6 * dp + t.size.width, headerH)
        if (x(m.toFloat()) < 0f && r.right + 8 * dp < nextX && !r.overlaps(todayRect)) {
            drawRect(Palette.Black, Offset(0f, 0f), Size(r.right + 4 * dp, 22 * dp))
            drawText(t, topLeft = Offset(6 * dp, 2 * dp))
        }
    }
    drawText(todayLabel, topLeft = Offset(todayLabelLeft, 2 * dp))

    // ---- Rows ----
    val goalStyle = Type.Heading
    val pctStyle = Type.Percent
    val nameStyle = Type.Small.copy(color = Palette.Light)
    val lineW = 5 * dp
    val gap = 2 * dp
    var y = top - view.scroll
    val rowsTop = y

    clipRect(0f, top - 4 * dp, w, size.height) {
        drawLine(Palette.Yellow, Offset(todayX, top - 4 * dp), Offset(todayX, size.height), 2 * dp, StrokeCap.Butt)

        for (g in goals) {
            val rowTop = y
            val subs = plan.subsOf(g.id)
            val pct = text(Progress.percent(progress.goal(g.id)), pctStyle)
            // The goal's name wraps rather than being cut; its lines move down by the extra lines.
            val name = measurer.measure(g.title, goalStyle, constraints = Constraints(maxWidth = max(1, (w - 2 * Edge.value * dp - pct.size.width - 16 * dp).toInt())))
            val nameExtra = max(0f, name.size.height - pct.size.height.toFloat())

            // Lines: sub-goals, or the goal's own period.
            data class Line(val sub: String?, val from: Float, val to: Float, val share: Float, val title: String, val tasks: List<Task>)
            val lines = if (subs.isEmpty()) listOf(Line(null, monthIndex(g.start).toFloat(), monthIndex(g.end) + 1f, 0f, g.title, emptyList()))
            else subs.map { s ->
                Line(s.id, monthIndex(s.start).toFloat(), monthIndex(s.end) + 1f, progress.sub(s.id).toFloat(), s.title, plan.tasksOf(s.id))
            }
            // Lanes: lines that overlap go on separate lanes; once names show, a name must fit too.
            val laneEnds = ArrayList<Float>()
            val laneOf = IntArray(lines.size)
            val nameLayouts = lines.map { if (showNames && it.sub != null) text(it.title, nameStyle) else null }
            for ((i, l) in lines.withIndex()) {
                val needs = if (showNames && nameLayouts[i] != null) max(x(l.to), x(l.from) + nameLayouts[i]!!.size.width + 10 * dp) else x(l.to)
                val lane = laneEnds.indexOfFirst { it <= x(l.from) + 0.5f }
                if (lane >= 0) { laneEnds[lane] = needs; laneOf[i] = lane } else { laneEnds += needs; laneOf[i] = laneEnds.size - 1 }
            }
            val laneCount = max(1, laneEnds.size)

            // Task rows under each lane when task names show.
            data class Placed(val task: Task, val cx: Float, val row: Int, val label: TextLayoutResult?)
            val placedByLane = Array(laneCount) { ArrayList<Placed>() }
            val taskRowsByLane = IntArray(laneCount)
            if (showNames) {
                for (lane in 0 until laneCount) {
                    val tasks = lines.indices.filter { laneOf[it] == lane }.flatMap { lines[it].tasks }.filter { it.due != null }
                        .sortedBy { it.due }
                    val rowEnds = ArrayList<Float>()
                    for (t in tasks) {
                        val cx = x(dayPos(t.due!!))
                        val label = if (showTaskNames) text(t.title, Type.Small.copy(color = if (t.finished) Palette.Ash else Palette.Light)) else null
                        val left = cx - 8 * dp
                        val right = cx + 8 * dp + (label?.let { it.size.width + 6 * dp } ?: 0f)
                        val row = if (showTaskNames) {
                            val r = rowEnds.indexOfFirst { it <= left }
                            if (r >= 0) { rowEnds[r] = right; r } else { rowEnds += right; rowEnds.size - 1 }
                        } else 0
                        placedByLane[lane] += Placed(t, cx, row, label)
                    }
                    taskRowsByLane[lane] = if (showTaskNames) rowEnds.size else 0
                }
            }
            // The y of each lane's line.
            val laneY = FloatArray(laneCount)
            var ly = rowTop + nameExtra + if (showNames) 54 * dp else 40 * dp
            for (lane in 0 until laneCount) {
                laneY[lane] = ly
                ly += if (showNames) 38 * dp + taskRowsByLane[lane] * 24 * dp else 11 * dp
            }
            val rowBottom = (if (showNames) ly - 38 * dp + 34 * dp else laneY[laneCount - 1] + 40 * dp)
            hits += Hit.GoalRow(Rect(0f, rowTop, w, rowBottom), g.id)

            // Lines and their progress.
            for ((i, l) in lines.withIndex()) {
                val ly2 = laneY[laneOf[i]]
                val x0 = x(l.from)
                val x1 = max(x0 + 1 * dp, x(l.to) - gap)
                drawLine(Palette.Steel, Offset(x0, ly2), Offset(x1, ly2), lineW, StrokeCap.Butt)
                if (l.share > 0) drawLine(Palette.Yellow, Offset(x0, ly2), Offset(x0 + (x1 - x0) * l.share, ly2), lineW, StrokeCap.Butt)
                if (l.sub != null) {
                    val nl = nameLayouts[i]
                    val top0 = if (nl != null) ly2 - 26 * dp else ly2 - 10 * dp
                    hits += Hit.SubLine(Rect(min(x0, x1 - 1), top0, max(x1, x0 + (nl?.size?.width ?: 0)), ly2 + 12 * dp), g.id, l.sub)
                    if (nl != null) {
                        // The name stays at the left edge while its line runs through it.
                        val nx = max(x0, Edge.value * dp).coerceAtMost(max(x0, x1 - nl.size.width))
                        val ny = ly2 - 8 * dp - nl.size.height
                        drawRect(Palette.Black, Offset(nx - 2 * dp, ny), Size(nl.size.width + 6 * dp, nl.size.height.toFloat()))
                        drawText(nl, topLeft = Offset(nx, ny))
                    }
                }
            }
            // Tasks as circles: on the line, or under it with their names.
            for (lane in 0 until laneCount) for (p in placedByLane[lane]) {
                val cy = if (showTaskNames) laneY[lane] + 20 * dp + p.row * 24 * dp else laneY[lane]
                drawTimelineTask(p.task, today, Offset(p.cx, cy))
                p.label?.let {
                    val lx = p.cx + 10 * dp
                    val lyy = cy - it.size.height / 2f
                    drawRect(Palette.Black, Offset(lx - 2 * dp, lyy), Size(it.size.width + 6 * dp, it.size.height.toFloat()))
                    drawText(it, topLeft = Offset(lx, lyy))
                }
            }
            // The goal's name and percentage, on a black ground over the grid and today's line.
            drawRect(Palette.Black, Offset(Edge.value * dp - 4 * dp, rowTop), Size(name.size.width + 10 * dp, name.size.height.toFloat()))
            drawText(name, topLeft = Offset(Edge.value * dp, rowTop))
            val px = w - Edge.value * dp - pct.size.width
            drawRect(Palette.Black, Offset(px - 6 * dp, rowTop), Size(pct.size.width + 10 * dp, pct.size.height.toFloat()))
            drawText(pct, topLeft = Offset(px, rowTop))
            y = rowBottom
        }
        // `Add a goal` follows the last row.
        val add = text("Add a goal", Type.BodyBold)
        drawRect(Palette.Black, Offset(Edge.value * dp - 4 * dp, y + 8 * dp), Size(add.size.width + 10 * dp, add.size.height.toFloat()))
        drawText(add, topLeft = Offset(Edge.value * dp, y + 8 * dp))
        hits += Hit.AddGoal(Rect(0f, y, Edge.value * dp + add.size.width + 24 * dp, y + 8 * dp + max(48 * dp, add.size.height.toFloat())))
        y += 64 * dp
    }
    // The rows scroll under the header: an iron line marks it.
    if (view.scroll > 0) drawLine(Palette.Iron, Offset(0f, top - 4 * dp), Offset(w, top - 4 * dp), 1 * dp)
    // Taps only count below the header.
    hits.removeAll { it.rect.bottom < top }
    return y - rowsTop
}

/** A 12 dp circle on the due date: a steel ring if open, a yellow disc if done, a light disc if overdue, with a yellow arc for a number task's share. */
private fun DrawScope.drawTimelineTask(t: Task, today: LocalDate, c: Offset) {
    val d = 12 * density
    val r = d / 2
    val ring = 2 * density
    when {
        t.finished -> drawCircle(Palette.Yellow, r, c)
        Dates.isOverdue(t, today) -> drawCircle(Palette.Light, r, c)
        else -> {
            drawCircle(Palette.Black, r, c)
            drawCircle(Palette.Steel, r - ring / 2, c, style = Stroke(ring))
            if (t.type == TaskType.Number && t.target > 0 && t.value > 0) {
                val share = (t.value / t.target).toFloat().coerceIn(0f, 1f)
                drawArc(
                    Palette.Yellow, -90f, 360f * share, false,
                    topLeft = Offset(c.x - r + ring / 2, c.y - r + ring / 2), size = Size(d - ring, d - ring),
                    style = Stroke(ring, cap = StrokeCap.Butt),
                )
            }
        }
    }
}
