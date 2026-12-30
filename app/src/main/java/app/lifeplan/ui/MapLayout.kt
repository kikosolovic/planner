package app.lifeplan.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Progress
import app.lifeplan.rules.Task
import kotlin.math.max
import kotlin.math.min

enum class NodeKind { Root, Area, Goal, Sub, Task }

/** One name on the map, with the line that is its progress bar. Coordinates are in px around the middle. */
class MapNode(
    val key: String,
    val kind: NodeKind,
    val id: String,
    val title: String,
    val share: Float,
    val parent: MapNode?,
) {
    val children = ArrayList<MapNode>()
    var task: Task? = null
    var path: Path? = null
    var done: Path? = null
    var length = 0f
    var width = 0f
    var label: TextLayoutResult? = null
    var labelAt = Offset.Zero
    var circle: Offset? = null
    var end: Offset? = null
    /** Something is folded away here. */
    var folded = false
    var visible = false
    var bounds = Rect.Zero

    val hasChildren get() = children.isNotEmpty()

    fun ancestors(): Sequence<MapNode> = generateSequence(parent) { it.parent }
    fun descendants(): Sequence<MapNode> = children.asSequence().flatMap { sequenceOf(it) + it.descendants() }
    fun visibleDescendants(): Sequence<MapNode> = descendants().filter { it.visible }
}

class MapLayout(val root: MapNode, val nodes: List<MapNode>, val bounds: Rect, val overlaps: Int)

/** Which nodes are unfolded: parts of life start unfolded, goals and sub-goals folded. */
fun isUnfolded(key: String, kind: NodeKind, toggled: Set<String>): Boolean {
    val byDefault = kind == NodeKind.Root || kind == NodeKind.Area
    return byDefault != (key in toggled)
}

class MapStyles(
    val area: TextStyle, val goal: TextStyle, val sub: TextStyle, val task: TextStyle,
)

/** Lays out the map. All sizes come in px from [dp]. */
class MapLayouter(
    private val plan: Plan,
    private val progress: Progress,
    private val measurer: TextMeasurer,
    private val styles: MapStyles,
    private val dp: Float,
    private val wide: Boolean,
    private val toggled: Set<String>,
) {
    private val all = ArrayList<MapNode>()

    fun build(): MapLayout {
        val root = MapNode("root", NodeKind.Root, "", "My life", progress.all().toFloat(), null)
        all += root
        for (a in plan.sortedAreas()) root.children += node("a:" + a.id, NodeKind.Area, a.id, a.title, progress.area(a.title).toFloat(), root)
        val loose = plan.sortedGoals().filter { g -> g.area.isEmpty() || plan.areaByTitle(g.area) == null }
        // Goals without a part of life hang on the middle itself, through a group with no line or name.
        val looseGroup = if (loose.isNotEmpty()) node("a:", NodeKind.Area, "", "", 0f, root).also { root.children += it } else null
        for (areaNode in root.children) {
            val goals = if (areaNode === looseGroup) loose else plan.goalsIn(areaNode.title)
            for (g in goals) {
                val gn = node("g:" + g.id, NodeKind.Goal, g.id, g.title, progress.goal(g.id).toFloat(), areaNode)
                areaNode.children += gn
                for (s in plan.subsOf(g.id)) {
                    val sn = node("s:" + s.id, NodeKind.Sub, s.id, s.title, progress.sub(s.id).toFloat(), gn)
                    gn.children += sn
                    for (t in plan.tasksOf(s.id)) {
                        val tn = node("t:" + t.id, NodeKind.Task, t.id, t.title, progress.task(t).toFloat(), sn)
                        tn.task = t
                        sn.children += tn
                    }
                }
            }
        }
        root.visible = true
        if (wide) layoutWide(root) else layoutCorners(root)
        val visible = all.filter { it.visible }
        for (n in visible) n.bounds = boundsOf(n)
        var b = visible.map { it.bounds }.reduceOrNull { a, c -> union(a, c) } ?: Rect.Zero
        b = union(b, Rect(-60 * dp, -50 * dp, 60 * dp, 50 * dp))
        return MapLayout(root, visible, b, countOverlaps(visible))
    }

    private fun node(key: String, kind: NodeKind, id: String, title: String, share: Float, parent: MapNode) =
        MapNode(key, kind, id, title, share, parent).also { all += it }

    private fun unfolded(n: MapNode) = isUnfolded(n.key, n.kind, toggled)

    private fun styleOf(n: MapNode) = when (n.kind) {
        NodeKind.Area -> styles.area; NodeKind.Goal -> styles.goal; NodeKind.Sub -> styles.sub; else -> styles.task
    }

    private fun wrapOf(n: MapNode) = when (n.kind) {
        NodeKind.Goal -> 118 * dp; NodeKind.Area -> 160 * dp; else -> 200 * dp
    }

    private fun lineWidthOf(n: MapNode) = when (n.kind) {
        NodeKind.Area -> 6 * dp; NodeKind.Goal -> 4 * dp; NodeKind.Sub -> 3 * dp; else -> 2 * dp
    }

    private fun measure(n: MapNode, left: Boolean): TextLayoutResult = measurer.measure(
        n.title, styleOf(n).copy(textAlign = if (left) TextAlign.Right else TextAlign.Left),
        constraints = Constraints(maxWidth = wrapOf(n).toInt()),
    )

    private fun finishPath(n: MapNode, p: Path) {
        n.path = p
        n.width = lineWidthOf(n)
        val m = PathMeasure()
        m.setPath(p, false)
        n.length = m.length
        // The path drawn again, cut to the finished share.
        if (n.share > 0f) {
            val d = Path()
            m.getSegment(0f, n.length * n.share.coerceIn(0f, 1f), d, true)
            n.done = d
        }
    }

    // ---------- Upright: the four corners ----------

    private fun layoutCorners(root: MapNode) {
        // Corners: 0 top left, 1 top right, 2 bottom left, 3 bottom right.
        val corners = Array(4) { ArrayList<MapNode>() }
        val load = IntArray(4)
        root.children.forEachIndexed { i, a ->
            val c = if (i < 4) i else (0 until 4).minByOrNull { load[it] * 100 + corners[it].size }!!
            corners[c] += a
            load[c] += a.children.size + 1
        }
        for (c in 0 until 4) {
            val sx = if (c % 2 == 0) -1f else 1f
            val sy = if (c < 2) -1f else 1f
            layoutCorner(corners[c], sx, sy)
        }
    }

    private fun layoutCorner(areas: List<MapNode>, sx: Float, sy: Float) {
        val start = 46 * dp
        val r = 18 * dp
        val r2 = 12 * dp
        var cursor = sy * start
        val m = areas.size
        areas.forEachIndexed { k, a ->
            a.visible = true
            val ux = 8 * dp + (m - 1 - k) * 9 * dp
            val isGroup = a.title.isEmpty()
            val left = sx < 0
            val nameLayout = if (isGroup) null else measure(a, left)
            val nh = nameLayout?.size?.height?.toFloat() ?: 0f
            val nw = nameLayout?.size?.width?.toFloat() ?: 0f
            val lineY = cursor + sy * ((if (k == 0) 34 * dp else 22 * dp) + nh + 6 * dp)
            val goals = a.children
            val n = goals.size
            val open = unfolded(a)
            val uEnd = max(ux + r + 18 * dp + n * 9 * dp + 14 * dp, ux + r + 6 * dp + nw + 14 * dp)
            if (!isGroup) {
                val p = Path()
                p.moveTo(sx * ux, sy * start)
                p.lineTo(sx * ux, lineY - sy * r)
                p.quadraticTo(sx * ux, lineY, sx * (ux + r), lineY)
                p.lineTo(sx * uEnd, lineY)
                finishPath(a, p)
                a.label = nameLayout
                // The name lies on the side towards the middle: under the line at the top, above it at the bottom.
                val inner = ux + r + 6 * dp
                val lx = if (left) -(inner + nw) else inner
                val ly = if (sy < 0) lineY + 8 * dp else lineY - 8 * dp - nh
                a.labelAt = Offset(lx, ly)
                a.end = Offset(sx * uEnd, lineY)
                a.folded = !open && n > 0
            }
            cursor = lineY + sy * 4 * dp
            if (open) {
                goals.forEachIndexed { i, g ->
                    g.visible = true
                    val ub = if (isGroup) ux + (n - 1 - i) * 9 * dp else ux + r + 18 * dp + (n - 1 - i) * 9 * dp
                    val gl = measure(g, left)
                    val lw = gl.size.width.toFloat()
                    val lh = gl.size.height.toFloat()
                    val uge = max(ub + r2 + 6 * dp + lw + 14 * dp, if (isGroup) 0f else uEnd + 22 * dp)
                    val endX = sx * uge
                    // Its unfolded sub-goals, sideways from the end of its line.
                    val sub = if (unfolded(g) && g.hasChildren) measureSideways(g, left) else 0f to 0f
                    val relTop = min(-(lh + 6 * dp), sub.first)
                    val relBottom = max(4 * dp, sub.second)
                    val gap = if (i == 0) 16 * dp else 12 * dp
                    val yg = if (sy < 0) cursor - gap - relBottom else cursor + gap - relTop
                    cursor = if (sy < 0) yg + relTop else yg + relBottom
                    val fromY = if (isGroup) sy * start else lineY
                    val p = Path()
                    p.moveTo(sx * ub, fromY)
                    p.lineTo(sx * ub, yg - sy * r2)
                    p.quadraticTo(sx * ub, yg, sx * (ub + r2), yg)
                    p.lineTo(endX, yg)
                    finishPath(g, p)
                    g.label = gl
                    val inner = ub + r2 + 6 * dp
                    g.labelAt = Offset(if (left) -(inner + lw) else inner, yg - 6 * dp - lh)
                    g.end = Offset(endX, yg)
                    g.folded = !unfolded(g) && g.hasChildren
                    if (unfolded(g) && g.hasChildren) placeSideways(g, Offset(endX, yg), left)
                }
            }
            cursor += sy * 26 * dp
        }
    }

    // ---------- Sideways trees ----------

    /** Returns the space a node's children take above (negative) and below its line. */
    private fun measureSideways(n: MapNode, left: Boolean): Pair<Float, Float> {
        val h = n.children.sumOf { blockOf(it, left).let { (t, b) -> (b - t).toDouble() } }.toFloat() +
            (n.children.size - 1).coerceAtLeast(0) * 6 * dp
        return -h / 2 to h / 2
    }

    private fun blockOf(c: MapNode, left: Boolean): Pair<Float, Float> {
        val lh = measure(c, left).size.height.toFloat()
        val ownH = max(lh, if (c.kind == NodeKind.Task) 26 * dp else 0f)
        val sub = if (unfolded(c) && c.hasChildren) measureSideways(c, left) else 0f to 0f
        return min(-(ownH + 6 * dp), sub.first) to max(6 * dp, sub.second)
    }

    private fun placeSideways(n: MapNode, p: Offset, left: Boolean) {
        val sx = if (left) -1f else 1f
        val (top, bottom) = measureSideways(n, left)
        var cur = p.y + top
        for (c in n.children) {
            c.visible = true
            val (bt, bb) = blockOf(c, left)
            val ly = cur - bt
            cur = ly + bb + 6 * dp
            val lab = measure(c, left)
            val lw = lab.size.width.toFloat()
            val lh = lab.size.height.toFloat()
            val circle = if (c.kind == NodeKind.Task) 26 * dp else 0f
            val bend = 28 * dp
            val len = bend + 6 * dp + circle + lw + 14 * dp
            val path = Path()
            path.moveTo(p.x, p.y)
            path.cubicTo(p.x + sx * bend / 2, p.y, p.x + sx * bend / 2, ly, p.x + sx * bend, ly)
            path.lineTo(p.x + sx * len, ly)
            finishPath(c, path)
            c.label = lab
            val inner = bend + 6 * dp + circle
            c.labelAt = Offset(if (left) p.x - inner - lw else p.x + inner, ly - 6 * dp - lh)
            if (c.kind == NodeKind.Task) c.circle = Offset(p.x + sx * (bend + 6 * dp + 11 * dp), ly - 6 * dp - lh / 2)
            val end = Offset(p.x + sx * len, ly)
            c.end = end
            c.folded = !unfolded(c) && c.hasChildren
            if (unfolded(c) && c.hasChildren) placeSideways(c, end, left)
        }
    }

    // ---------- Wide: parts of life to the left and right ----------

    private fun layoutWide(root: MapNode) {
        val sides = arrayOf(ArrayList<MapNode>(), ArrayList<MapNode>())
        val load = IntArray(2)
        for (a in root.children) {
            val s = if (load[1] < load[0]) 1 else 0
            sides[s] += a
            load[s] += a.children.size + 1
        }
        for (s in 0..1) {
            val left = s == 0
            val holder = MapNode("side$s", NodeKind.Root, "", "", 0f, null)
            holder.children.addAll(sides[s])
            if (holder.children.isEmpty()) continue
            val sx = if (left) -1f else 1f
            // A part of life with no name (goals without one) is skipped: its goals hang on the middle.
            placeSideways(holder, Offset(sx * 56 * dp, 0f), left)
            for (a in sides[s]) if (a.title.isEmpty()) { a.path = null; a.label = null }
        }
    }

    // ---------- Measuring ----------

    private fun boundsOf(n: MapNode): Rect {
        var r: Rect? = null
        n.path?.getBounds()?.let { r = it }
        n.label?.let { l ->
            val lr = Rect(n.labelAt, androidx.compose.ui.geometry.Size(l.size.width.toFloat(), l.size.height.toFloat()))
            r = r?.let { union(it, lr) } ?: lr
        }
        n.circle?.let { c -> val cr = Rect(c, 13 * dp); r = r?.let { union(it, cr) } ?: cr }
        return r ?: Rect(-40 * dp, -40 * dp, 40 * dp, 40 * dp)
    }

    /** How many names cover another; it should always be 0. */
    private fun countOverlaps(nodes: List<MapNode>): Int {
        val rects = nodes.mapNotNull { n -> n.label?.let { Rect(n.labelAt, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())).deflate(1f) } }
        var count = 0
        for (i in rects.indices) for (j in i + 1 until rects.size) if (rects[i].overlaps(rects[j])) count++
        return count
    }
}

fun union(a: Rect, b: Rect) = Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))
