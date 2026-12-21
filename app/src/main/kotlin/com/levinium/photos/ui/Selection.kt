package com.levinium.photos.ui

import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.unit.dp
import com.levinium.photos.EditorViewModel
import com.levinium.photos.TextDraft
import com.levinium.photos.model.Angles
import com.levinium.photos.model.ArrowOp
import com.levinium.photos.model.DrawOp
import com.levinium.photos.model.Geometry
import com.levinium.photos.model.Op
import com.levinium.photos.model.P
import com.levinium.photos.model.RectOp
import com.levinium.photos.model.RegionOp
import com.levinium.photos.model.Shapes
import com.levinium.photos.model.StepOp
import com.levinium.photos.model.StrokeOp
import com.levinium.photos.model.TextOp
import com.levinium.photos.model.Turn
import com.levinium.photos.model.withReplaced
import com.levinium.photos.render.Renderer

/** How far a picked mark's frame stands off the mark. */
val FRAME_PAD = 12.dp

/** How far above its frame the turn handle sits. */
val TURN_GAP = 34.dp

/** A turn this close to upright or a quarter turn lands on it. */
private const val SNAP_DEGREES = 4f

/** The smallest a handle can scale something down to in one drag, against how it started. */
private const val MIN_SCALE = 0.15f

/** The smallest a shape's side can be dragged to, in screen pixels. */
private const val MIN_SIDE_PX = 24f

/** What part of the selected mark a touch took hold of. */
sealed interface Grab {
    data object Move : Grab
    data object Turn : Grab
    data class Corner(val index: Int) : Grab
    data object ArrowFrom : Grab
    data object ArrowTo : Grab
    data object Tail : Grab
}

/** Where source pixels are on screen, for one gesture or one frame. */
class SourceView(val map: ViewMap, val g: Geometry) {
    fun src(o: Offset): P = g.toSource(map.toOriented(o))
    fun screen(p: P): Offset = map.toScreen(g.toOriented(p))

    /** A displacement on screen, in source pixels. */
    fun srcVector(o: Offset): P = g.vectorToSource(P(o.x / map.scale, o.y / map.scale))

    /** -1 when the photo is shown mirrored, so a clockwise turn on screen is anticlockwise in source pixels. */
    val handedness: Float
        get() {
            val x = g.vectorToSource(P(1f, 0f))
            val y = g.vectorToSource(P(0f, 1f))
            return if (x.x * y.y - x.y * y.x < 0) -1f else 1f
        }
}

/**
 * The corners a mark is picked up by, in source pixels (top-left, top-right, bottom-right,
 * bottom-left of the mark's own upright box), or null for an arrow, which has its ends instead.
 */
fun frameOf(op: DrawOp): List<P>? = when (op) {
    is RectOp -> Shapes.corners(op.rect, op.angle)
    is RegionOp -> Shapes.corners(op.rect, 0f)
    is TextOp -> {
        val b = Renderer.textBox(op)
        val pts = floatArrayOf(b.l, b.t, b.r, b.t, b.r, b.b, b.l, b.b)
        Renderer.textMatrix(op).mapPoints(pts)
        pts.toList().chunked(2) { P(it[0], it[1]) }
    }
    is StepOp -> {
        val r = op.radius
        val t = com.levinium.photos.model.Affine(op.lin[0], op.lin[1], op.lin[2], op.lin[LIN_D], op.at.x, op.at.y)
        listOf(P(-r, -r), P(r, -r), P(r, r), P(-r, r)).map(t::map)
    }
    is StrokeOp -> opBounds(op)?.let { Shapes.corners(it, 0f) }
    is ArrowOp -> null
}

/** The point a mark turns and scales about. */
fun pivotOf(op: DrawOp): P = frameOf(op)?.let(Shapes::middle)
    ?: (op as? ArrowOp)?.let { P((it.from.x + it.to.x) / 2, (it.from.y + it.to.y) / 2) }
    ?: P(0f, 0f)

/** Whether the mark has a turn handle. Blur areas stay upright; arrows turn by their ends. */
fun turns(op: DrawOp) = op !is RegionOp && op !is ArrowOp

/** The last of a linear transform's four numbers (a, b, c, d). */
private const val LIN_D = 3

/**
 * How the handles sit, in screen pixels: how near a touch must be to take one ([slop]), how far
 * above the frame the turn handle is ([gap]), and how far the frame stands off the mark ([pad]),
 * so the handles of a small mark are not on top of it.
 */
class HandleLayout(val slop: Float, val gap: Float, val pad: Float)

/**
 * The handle of [op] under [at], or [Grab.Move] on its body; null when [at] misses it. A touch
 * inside the mark moves it even when a corner handle is in reach.
 */
fun grabOf(op: DrawOp, view: SourceView, at: Offset, layout: HandleLayout): Grab? {
    val pts = frameOf(op)?.let { screenFrame(view, it, layout.pad) }
    val p = view.src(at)
    fun near(o: Offset) = (o - at).getDistance() <= layout.slop
    val points = buildList {
        if (pts != null && turns(op)) add(turnHandle(pts, layout.gap) to Grab.Turn)
        if (op is ArrowOp) {
            add(view.screen(op.to) to Grab.ArrowTo)
            add(view.screen(op.from) to Grab.ArrowFrom)
        }
        (op as? TextOp)?.pointer?.let { add(view.screen(it) to Grab.Tail) }
    }
    val corners = pts.orEmpty().mapIndexed { i, c -> c to Grab.Corner(i) }
    return points.firstOrNull { near(it.first) }?.second
        ?: Grab.Move.takeIf { hitTest(listOf(op), p, 0f) != null }
        ?: corners.firstOrNull { near(it.first) }?.second
        ?: Grab.Move.takeIf { hitTest(listOf(op), p, layout.slop / view.map.scale) != null }
}

/** [op] with [grab] dragged from [from] to [to] (screen). */
private fun dragged(op: DrawOp, grab: Grab, view: SourceView, from: Offset, to: Offset): DrawOp {
    val s0 = view.src(from)
    val s1 = view.src(to)
    val pivot = pivotOf(op)
    val min = MIN_SIDE_PX / view.map.scale
    return when (grab) {
        // A bubble's body moves; its point stays on what it points at.
        Grab.Move -> op.moved(s1 - s0).let { if (op is TextOp) (it as TextOp).copy(tail = op.tail) else it }
        Grab.ArrowFrom -> (op as ArrowOp).copy(from = s1)
        Grab.ArrowTo -> (op as ArrowOp).copy(to = s1)
        Grab.Tail -> (op as TextOp).copy(tail = s1)
        Grab.Turn -> Shapes.turned(op, Turn(pivot, 1f, turnDegrees(op, view, from, to)))
        is Grab.Corner -> when (op) {
            // The handle stands off the corner: the corner moves as far as the finger did.
            is RectOp -> op.copy(rect = Shapes.resized(op.rect, op.angle, grab.index, cornerTo(op, grab, s0, s1), min))
            is RegionOp -> op.copy(rect = Shapes.resized(op.rect, 0f, grab.index, cornerTo(op, grab, s0, s1), min))
            else -> {
                val factor = Shapes.distance(pivot, s1) / Shapes.distance(pivot, s0).coerceAtLeast(1f)
                Shapes.turned(op, Turn(pivot, factor.coerceAtLeast(MIN_SCALE)))
            }
        }
    }
}

/** Where corner [grab] of [op] goes when the finger moves from [s0] to [s1] (source pixels). */
private fun cornerTo(op: DrawOp, grab: Grab.Corner, s0: P, s1: P): P =
    frameOf(op)?.get(grab.index)?.let { it + (s1 - s0) } ?: s1

/** How far to turn [op] for a drag of its turn handle, snapping its top edge level or upright on screen. */
private fun turnDegrees(op: DrawOp, view: SourceView, from: Offset, to: Offset): Float {
    val frame = frameOf(op) ?: return 0f
    val c = view.screen(Shapes.middle(frame))
    fun ang(o: Offset) = Angles.angle(P(c.x, c.y), P(o.x, o.y))
    val top0 = view.screen(frame[0])
    val top1 = view.screen(frame[1])
    val was = Angles.angle(P(top0.x, top0.y), P(top1.x, top1.y))
    val wanted = Angles.snapped(Angles.normalized(was + ang(to) - ang(from)), SNAP_DEGREES)
    return Angles.normalized(wanted - was) * view.handedness
}

/** The mark being pinched by two fingers, and the document it started from. */
class Pinched(val op: DrawOp, val base: List<Op>)

/**
 * Drags [grab] of the selected [op]. A tap on a text or bubble that was already selected opens it
 * for editing. A second finger hands the mark over to [onPinch].
 */
internal suspend fun AwaitPointerEventScope.dragSelection(
    ctx: GestureCtx,
    vm: EditorViewModel,
    view: SourceView,
    op: DrawOp,
    grab: Grab,
    down: PointerInputChange,
) {
    val wasSelected = vm.selectedId == op.id
    vm.selectedId = op.id
    down.consume()
    val base = vm.ops
    var changed: DrawOp = op
    var far = false
    val lifted = track(ctx, down) { pos ->
        if (!far && (pos - down.position).getDistance() <= TAP_MOVE_PX) return@track
        far = true
        changed = dragged(op, grab, view, down.position, pos)
        vm.setLive(base.withReplaced(changed))
    }
    when {
        lifted == null -> ctx.pinched = Pinched(changed, base)
        changed != op -> vm.commit(base.withReplaced(changed))
        else -> {
            vm.setLive(null)
            if (!far && wasSelected && op is TextOp) {
                vm.textDraft = TextDraft(op.at, op.lin, op.text, op.id, op.isBubble, op.kind)
            }
        }
    }
}

/** Two fingers on a selected mark: pinch to scale it, twist to turn it, move to move it. */
internal suspend fun AwaitPointerEventScope.pinchSelection(vm: EditorViewModel, view: SourceView, start: Pinched) {
    var cur = start.op
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.none { it.pressed }) break
        val turn = Turn(pivotOf(cur), event.calculateZoom(), event.calculateRotation() * view.handedness)
        val moved = cur.moved(view.srcVector(event.calculatePan()))
        cur = Shapes.turned(if (cur is TextOp) (moved as TextOp).copy(tail = cur.tail) else moved, turn)
        vm.setLive(start.base.withReplaced(cur))
        event.changes.forEach { it.consume() }
    }
    val original = start.base.firstOrNull { it.id == cur.id }
    if (cur != original) vm.commit(start.base.withReplaced(cur)) else vm.setLive(null)
}

