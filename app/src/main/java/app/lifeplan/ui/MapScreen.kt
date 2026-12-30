package app.lifeplan.ui

import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.lifeplan.rules.Change
import app.lifeplan.rules.Dates
import app.lifeplan.rules.Edits
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Progress
import app.lifeplan.rules.Task
import app.lifeplan.rules.TaskList
import app.lifeplan.rules.TaskType
import app.lifeplan.rules.Words
import app.lifeplan.rules.cleanTitle
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

private class Camera {
    var scale by mutableFloatStateOf(1f)
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
}

@Composable
fun MapScreen(
    model: AppModel, plan: Plan, today: LocalDate, plus: PlusHolder,
    onOpenGoal: (String) -> Unit, onEdit: (Kind, String) -> Unit, onTick: (Task) -> Unit,
) {
    val density = LocalDensity.current
    val dp = density.density
    val view = LocalView.current
    val context = LocalContext.current
    val debuggable = remember { context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    val measurer = rememberTextMeasurer(cacheSize = 512)
    val scope = rememberCoroutineScope()

    var toggled by rememberSaveable { mutableStateOf(listOf<String>()) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var addText by rememberSaveable { mutableStateOf("") }
    var fitKey by remember { mutableIntStateOf(0) }
    var animKey by remember { mutableStateOf<String?>(null) }
    val unfold = remember { Animatable(1f) }
    val camera = remember { Camera() }
    var canvasW by remember { mutableFloatStateOf(0f) }
    var canvasH by remember { mutableFloatStateOf(0f) }
    var panelH by remember { mutableFloatStateOf(0f) }
    var cameraSet by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        val progress = remember(plan, today) { Progress(plan, today) }
        val styles = remember(density) {
            MapStyles(
                area = Type.Heading, goal = Type.Heading, sub = Type.Heading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                task = Type.Body,
            )
        }
        val layout = remember(plan, progress, toggled, wide, density, styles) {
            MapLayouter(plan, progress, measurer, styles, dp, wide, toggled.toSet()).build()
        }
        LaunchedEffect(layout) {
            if (debuggable) Log.d("LifePlanMap", "nodes=${layout.nodes.size} overlaps=${layout.overlaps}")
        }
        val byKey = remember(layout) { layout.nodes.associateBy { it.key } }
        val chosenNode = chosen?.let { byKey[it] }
        LaunchedEffect(chosenNode == null, chosen) { if (chosen != null && chosenNode == null) chosen = null }

        // What the plus adds, from the chosen branch.
        plus.onMap = {
            val n = chosenNode
            when (n?.kind) {
                NodeKind.Root -> FormState.new(Kind.Area, plan, today)
                NodeKind.Area -> FormState.new(Kind.Goal, plan, today, area = n.title)
                NodeKind.Goal -> FormState.new(Kind.Sub, plan, today, goal = n.id)
                NodeKind.Sub -> FormState.new(Kind.Task, plan, today, sub = n.id)
                NodeKind.Task -> FormState.new(Kind.Task, plan, today, sub = n.task?.sub ?: "")
                null -> null
            }
        }

        val lit: Set<String>? = chosenNode?.let { c -> (sequenceOf(c) + c.ancestors() + c.descendants()).map { it.key }.toSet() }

        fun fit(rect: Rect, maxScale: Float, animate: Boolean) {
            val vw = canvasW
            val vh = canvasH - panelH - 72 * dp
            if (vw <= 0 || vh <= 0) return
            val pad = 24 * dp
            val s = min((vw - 2 * pad) / rect.width, (vh - 2 * pad) / rect.height).coerceIn(0.3f, maxScale)
            val tx = vw / 2 - rect.center.x * s
            val ty = 72 * dp + vh / 2 - rect.center.y * s
            if (!animate) { camera.scale = s; camera.x = tx; camera.y = ty; return }
            val from = Triple(camera.scale, camera.x, camera.y)
            scope.launch {
                val a = Animatable(0f)
                a.animateTo(1f, tween(300)) {
                    camera.scale = from.first + (s - from.first) * value
                    camera.x = from.second + (tx - from.second) * value
                    camera.y = from.third + (ty - from.third) * value
                }
            }
        }

        // The first time, everything fits, at most at full size.
        // Again when the width changes (turning the phone); not for the keyboard, which only changes the height.
        LaunchedEffect(canvasW, canvasH > 0) {
            if (canvasW > 0 && canvasH > 0) { fit(layout.bounds, 1f, false); cameraSet = true }
        }
        // After choosing: the chosen name and what is inside it fit above the panel.
        LaunchedEffect(fitKey, layout, panelH) {
            if (fitKey == 0) return@LaunchedEffect
            val n = chosenNode ?: return@LaunchedEffect
            val r = (sequenceOf(n) + n.visibleDescendants()).map { it.bounds }.reduce { a, b -> union(a, b) }
            val keep = camera.scale
            fit(r, max(keep, 1f).coerceAtMost(2.2f), true)
        }

        fun choose(n: MapNode) {
            if (chosen == n.key) {
                // A second tap folds it up.
                if (n.hasChildren && isUnfolded(n.key, n.kind, toggled.toSet()) && n.kind != NodeKind.Root) {
                    toggled = if (n.key in toggled) toggled - n.key else toggled + n.key
                }
                return
            }
            chosen = n.key
            adding = false
            if (n.hasChildren && !isUnfolded(n.key, n.kind, toggled.toSet())) {
                toggled = if (n.key in toggled) toggled - n.key else toggled + n.key
                animKey = n.key
                scope.launch { unfold.snapTo(0f); unfold.animateTo(1f, tween(300)) }
            }
            fitKey++
        }

        fun toScreen(o: Offset) = Offset(o.x * camera.scale + camera.x, o.y * camera.scale + camera.y)
        fun toWorld(o: Offset) = Offset((o.x - camera.x) / camera.scale, (o.y - camera.y) / camera.scale)

        fun hitTest(p: Offset): Pair<MapNode, Boolean>? {
            val w = toWorld(p)
            val minHalf = 24 * dp / camera.scale
            // Circles first: a tap on a task's circle ticks it.
            for (n in layout.nodes) {
                val c = n.circle ?: continue
                if ((w - c).getDistance() <= max(minHalf, 16 * dp)) return n to true
            }
            var best: MapNode? = null
            var bestD = Float.MAX_VALUE
            for (n in layout.nodes) {
                val r = if (n.kind == NodeKind.Root) Rect(Offset.Zero, 44 * dp) else n.label?.let { l ->
                    Rect(n.labelAt, androidx.compose.ui.geometry.Size(l.size.width.toFloat(), l.size.height.toFloat()))
                } ?: continue
                val grown = Rect(
                    r.left - max(0f, minHalf - r.width / 2), r.top - max(0f, minHalf - r.height / 2),
                    r.right + max(0f, minHalf - r.width / 2), r.bottom + max(0f, minHalf - r.height / 2),
                )
                if (grown.contains(w)) {
                    val d = (w - r.center).getDistance()
                    if (d < bestD) { best = n; bestD = d }
                }
            }
            return best?.let { it to false }
        }

        Box(Modifier.fillMaxSize()) {
            // Gestures sit on a box that does not move; the drawing moves in a layer, so a drag redraws nothing.
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .onSizeChanged { canvasW = it.width.toFloat(); canvasH = it.height.toFloat() }
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val before = toWorld(centroid)
                            camera.scale = (camera.scale * zoom).coerceIn(0.3f, 2.2f)
                            camera.x = centroid.x - before.x * camera.scale + pan.x
                            camera.y = centroid.y - before.y * camera.scale + pan.y
                        }
                    }
                    .pointerInput(layout, chosen, toggled) {
                        detectTapGestures(
                            onLongPress = { p ->
                                // In test builds only: a long press on the middle unfolds everything.
                                if (debuggable && hitTest(p)?.first?.kind == NodeKind.Root) {
                                    toggled = plan.goals.map { "g:" + it.id } + plan.subs.map { "s:" + it.id }
                                }
                            },
                            onTap = { p ->
                                val hit = hitTest(p)
                                when {
                                    hit == null -> { chosen = null; adding = false }
                                    hit.second -> hit.first.task?.let { t -> onTick(t) }
                                    else -> choose(hit.first)
                                }
                            },
                        )
                    }
                    .semantics {
                        contentDescription = "Map of the plan. My life, ${Progress.percent(progress.all())}" +
                            (chosenNode?.let { ". Chosen: ${it.title.ifEmpty { "My life" }}" } ?: "")
                        // Android allows at most 32 actions, counting its own, so 24: the middle, the chosen branch, then the rest in order.
                        val near = chosenNode?.let { c -> listOfNotNull(c.parent) + c.children.filter { it.visible } } ?: emptyList()
                        val order = (listOf(layout.root) + near + layout.nodes).distinct()
                            .filter { it.kind == NodeKind.Root || it.title.isNotEmpty() }
                        customActions = order.take(24).map { n ->
                            CustomAccessibilityAction("Choose ${n.title.ifEmpty { "My life" }}") { choose(n); true }
                        }
                    },
            ) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = camera.x
                            translationY = camera.y
                            scaleX = camera.scale
                            scaleY = camera.scale
                        },
                ) {
                    drawMap(layout, lit, progress, today, animKey, unfold.value, measurer)
                }
            }
            // Title and Show all.
            val allVisible by remember(layout) {
                derivedStateOf {
                    val b = layout.bounds
                    val tl = toScreen(b.topLeft); val br = toScreen(b.bottomRight)
                    tl.x >= 0 && tl.y >= 60 * dp && br.x <= canvasW && br.y <= canvasH - panelH
                }
            }
            if (adding && chosenNode != null) {
                AddField(chosenNode, addText, { addText = it }, onClose = { adding = false; addText = "" }) { text ->
                    val c = addTo(chosenNode, text, plan, today, model.now())
                    if (c != null) {
                        model.apply(c)
                        if (chosenNode.kind != NodeKind.Root && !isUnfolded(chosenNode.key, chosenNode.kind, toggled.toSet())) {
                            toggled = if (chosenNode.key in toggled) toggled - chosenNode.key else toggled + chosenNode.key
                        }
                        fitKey++
                    }
                    addText = ""
                }
            } else {
                Column(Modifier.fillMaxWidth().background(Palette.Black)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        ScreenTitle("Map", modifier = Modifier.weight(1f))
                        if (!allVisible) Word("Show all", Modifier.padding(top = 28.dp, end = Edge), style = Type.Body, color = Palette.Ash) {
                            fit(layout.bounds, 2.2f, true)
                        }
                    }
                    // The map runs under the title: an iron line marks it.
                    if (!allVisible) Divider()
                }
            }
            if (chosenNode != null) {
                BackHandler { chosen = null; adding = false }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Palette.Black)
                        .onSizeChanged { panelH = it.height.toFloat() },
                ) {
                    Divider()
                    Panel(
                        chosenNode, plan, progress, today,
                        onAdd = { adding = true; addText = "" },
                        onDone = { t ->
                            if (t.type == TaskType.Number && !t.finished) onTick(t)
                            else { if (!t.finished) view.tickFeedback(); model.tick(t.id) }
                        },
                        onOpen = { onOpenGoal(chosenNode.id) },
                        onEdit = { kind -> onEdit(kind, chosenNode.id) },
                    )
                }
            } else panelH = 0f
        }
    }
}

/** Adds one item under the chosen branch, with the usual dates; tasks get none. */
private fun addTo(n: MapNode, text: String, plan: Plan, today: LocalDate, made: Long): Change? {
    val title = cleanTitle(text)
    if (title.isEmpty()) return null
    return when (n.kind) {
        NodeKind.Root -> {
            val t = cleanTitle(text, app.lifeplan.rules.AreaTitleMax)
            if (plan.areaByTitle(t) != null) null else Edits.addArea(plan, t, made)
        }
        NodeKind.Area -> Edits.newGoal(plan, title, n.title, today, made)
        NodeKind.Goal -> Edits.newSub(plan, title, n.id, today, made)
        NodeKind.Sub -> Edits.newTask(plan, title, n.id, made)
        NodeKind.Task -> n.task?.let { Edits.newTask(plan, title, it.sub, made) }
    }
}

@Composable
private fun AddField(n: MapNode, text: String, onText: (String) -> Unit, onClose: () -> Unit, onEnter: (String) -> Unit) {
    val what = when (n.kind) {
        NodeKind.Root -> "New part of life"
        NodeKind.Area -> "New goal${if (n.title.isNotEmpty()) " in ${n.title}" else ""}"
        NodeKind.Goal -> "New sub-goal in ${n.title}"
        NodeKind.Sub, NodeKind.Task -> "New task in ${if (n.kind == NodeKind.Sub) n.title else n.parent?.title ?: ""}"
    }
    val focus = remember { FocusRequester() }
    BackHandler { onClose() }
    Row(Modifier.fillMaxWidth().background(Palette.Black).padding(start = 8.dp, end = Edge, top = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(48.dp).press("Close", onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
            IconMark(Icon.Close, Palette.Light)
        }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.weight(1f)) {
            TextInput(
                what, text, onText, Modifier.focusRequester(focus).padding(bottom = 8.dp),
                imeAction = ImeAction.Done, onDone = { onEnter(text) },
                max = if (n.kind == NodeKind.Root) app.lifeplan.rules.AreaTitleMax else app.lifeplan.rules.TitleMax,
            )
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Panel(
    n: MapNode, plan: Plan, progress: Progress, today: LocalDate,
    onAdd: () -> Unit, onDone: (Task) -> Unit, onOpen: () -> Unit, onEdit: (Kind) -> Unit,
) {
    val title = when (n.kind) { NodeKind.Root -> "My life"; NodeKind.Area -> n.title.ifEmpty { "No part of life" }; else -> n.title }
    val state: String
    var button: String
    var second: String? = null
    when (n.kind) {
        NodeKind.Root -> {
            state = "${Progress.percent(progress.all())}, ${Words.count(plan.areas.size, "part of life", "parts of life")}, ${Words.count(plan.goals.size, "goal")}"
            button = "Add a part of life"
        }
        NodeKind.Area -> {
            state = "${Progress.percent(n.share.toDouble())}, ${Words.count(n.children.size, "goal")}"
            button = "Add a goal"
            if (n.title.isNotEmpty()) second = "Edit"
        }
        NodeKind.Goal -> {
            val g = plan.goal(n.id)
            state = if (g != null) "${Progress.percent(n.share.toDouble())}, ${progress.goalState(g)}" else ""
            button = "Add a sub-goal"; second = "Open"
        }
        NodeKind.Sub -> {
            val s = plan.sub(n.id)
            val tasks = plan.tasksOf(n.id)
            state = if (s != null) "${Words.period(s.start, s.end)}, ${tasks.count { it.finished }} of ${Words.count(tasks.size, "task")} done" else ""
            button = "Add a task"; second = "Edit"
        }
        NodeKind.Task -> {
            val t = n.task!!
            state = TaskList.line(t, plan, today)
            button = when {
                t.type == TaskType.Number && !t.finished -> "Log progress"
                t.finished -> "Mark as not done"
                else -> "Mark as done"
            }
            second = "Edit"
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(top = 20.dp, bottom = 16.dp)) {
        BasicText(title, style = Type.Heading)
        if (state.isNotEmpty()) {
            val overdue = n.task?.let { Dates.isOverdue(it, today) } == true
            BasicText(state, Modifier.padding(top = 4.dp), style = if (overdue) Type.SmallBold.copy(color = Palette.Light) else Type.Body.copy(color = Palette.Ash))
        }
        FlowRow(Modifier.padding(top = 16.dp), itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            YellowButton(button) {
                when (n.kind) {
                    NodeKind.Task -> onDone(n.task!!)
                    else -> onAdd()
                }
            }
            second?.let { word ->
                Word(word, style = Type.BodyBold) {
                    when (n.kind) {
                        NodeKind.Goal -> onOpen()
                        NodeKind.Area -> onEdit(Kind.Area)
                        NodeKind.Sub -> onEdit(Kind.Sub)
                        NodeKind.Task -> onEdit(Kind.Task)
                        NodeKind.Root -> {}
                    }
                }
            }
        }
    }
}

// ---------- Drawing ----------

private fun DrawScope.drawMap(
    layout: MapLayout, lit: Set<String>?, progress: Progress, today: LocalDate,
    animKey: String?, unfold: Float, measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val dp = density
    val animating = animKey?.let { k -> layout.nodes.firstOrNull { it.key == k } }
    val growing = if (animating != null && unfold < 1f) animating.descendants().map { it.key }.toSet() else emptySet()
    val measure = PathMeasure()

    for (n in layout.nodes) {
        val path = n.path ?: continue
        val dark = lit != null && n.key !in lit
        val t = if (n.key in growing) unfold else 1f
        val stroke = Stroke(n.width, cap = StrokeCap.Butt, join = StrokeJoin.Round)
        val base = if (dark) Palette.Iron else Palette.Steel
        val drawn = if (t < 1f) cut(measure, path, n.length * t) else path
        drawPath(drawn, base, style = stroke)
        if (!dark && n.share > 0f) {
            val done = if (t < 1f) cut(measure, path, n.length * min(t, n.share)) else n.done
            if (done != null) drawPath(done, Palette.Yellow, style = stroke)
        }
        // A dot at the end says that something is folded away there.
        if (n.folded && t >= 1f) n.end?.let { e ->
            val c = when { dark -> Palette.Iron; n.share >= 1f -> Palette.Yellow; else -> Palette.Steel }
            drawCircle(c, 4.5f * dp, e)
        }
    }
    for (n in layout.nodes) {
        val dark = lit != null && n.key !in lit
        // Names come in whole once their lines have mostly grown: no fading, so no colours between the six.
        if (n.key in growing && unfold < 0.6f) continue
        n.label?.let { l ->
            val color = when {
                dark -> Palette.Steel
                n.task?.finished == true -> Palette.Ash
                else -> Palette.Light
            }
            drawText(l, color = color, topLeft = n.labelAt)
        }
        n.circle?.let { c ->
            val task = n.task!!
            if (dark) drawCircle(Palette.Iron, 10 * dp, c, style = Stroke(2 * dp))
            else {
                val share = if (task.type == TaskType.Number && task.target > 0) (task.value / task.target).toFloat().coerceIn(0f, 1f) else 0f
                drawTaskCircle(task, today, c, 22 * dp, share, 2 * dp, 3 * dp)
            }
        }
    }
    // The middle: the whole plan's percentage and My life.
    val rootDark = lit != null && "root" !in lit
    val pct = measurer.measure(Progress.percent(progress.all()), Type.MapPercent)
    val name = measurer.measure("My life", Type.Small.copy(color = Palette.Light))
    val top = -(pct.size.height + name.size.height) / 2f
    drawText(pct, topLeft = Offset(-pct.size.width / 2f, top), color = if (rootDark) Palette.Steel else Palette.Yellow)
    drawText(name, topLeft = Offset(-name.size.width / 2f, top + pct.size.height), color = if (rootDark) Palette.Steel else Palette.Light)
}

private fun cut(measure: PathMeasure, path: Path, length: Float): Path {
    measure.setPath(path, false)
    val out = Path()
    if (length > 0f) measure.getSegment(0f, length, out, true)
    return out
}
