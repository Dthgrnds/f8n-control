package app.liuku

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

/** Press and hold, with a fill that grows. Letting go or sliding off cancels. With 0 ms it acts at the touch. */
@Composable
fun Hold(ms: Int, enabled: Boolean, label: String, onShort: () -> Unit, onHeld: () -> Unit, modifier: Modifier = Modifier,
         content: @Composable BoxScope.(progress: Float) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val fill = remember { Animatable(0f) }
    val short by rememberUpdatedState(onShort)
    val held by rememberUpdatedState(onHeld)
    LaunchedEffect(pressed) { if (pressed) fill.animateTo(1f, tween(ms, easing = LinearEasing)) else fill.snapTo(0f) }
    Box(modifier.semantics {
        contentDescription = label; role = Role.Button
        if (enabled) onLongClick(label) { held(); true } else disabled()
    }.pointerInput(enabled, ms) {
        if (enabled) awaitEachGesture {
            awaitFirstDown()
            if (ms == 0) { held(); waitForUpOrCancellation(); return@awaitEachGesture }
            pressed = true
            try {
                val up = withTimeout(ms.toLong()) { waitForUpOrCancellation() }
                if (up != null) short()
            } catch (_: PointerEventTimeoutCancellationException) {
                held()
                pressed = false
                waitForUpOrCancellation()
            } finally { pressed = false }
        }
    }, Alignment.Center) { content(fill.value) }
}

@Composable
fun Modifier.press(enabled: Boolean = true, label: String? = null, onClick: () -> Unit) =
    clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)

/** Takes taps without doing anything, so they never reach what lies underneath. */
@Composable
fun Modifier.dead() = clickable(remember { MutableInteractionSource() }, null, onClick = {}).clearAndSetSemantics {}

@Composable
fun Choice(on: Boolean, enabled: Boolean, label: String, modifier: Modifier, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.heightIn(min = 60.dp).clip(shape).border(if (on) 3.dp else 1.dp, if (on) C.ink else C.line, shape)
        .press(enabled, label, onClick).semantics { selected = on }.alpha(if (enabled) 1f else .4f).padding(6.dp),
        Arrangement.Center, Alignment.CenterHorizontally, content)
}

/**
 * The bar shows what the recorder has confirmed; the outline shows where the finger is asking it to go.
 * The outline is twice as tall and rises above the finger, which hides the rest.
 * Dragging moves from the present value, so a touch never causes a jump.
 */
@Composable
fun Level(title: String, label: String, value: Int?, max: Int, text: (Int) -> String, onChange: (Int) -> Unit) {
    var target by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val c = C
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = label
        if (value != null) {
            stateDescription = text(value)
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..max.toFloat())
            setProgress { change(Math.round(it)); true }
        }
    }) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(title, color = c.dim, fontSize = 14.sp)
            Text(value?.let(text) ?: "–", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Canvas(Modifier.fillMaxWidth().height(48.dp).onSizeChanged { width = it.width.toFloat() }.draggable(rememberDraggableState { dx ->
            // The first movement can arrive before onDragStarted would run, so the start is taken here.
            val from = target ?: now?.toFloat() ?: return@rememberDraggableState
            val t = (from + dx / width * max).coerceIn(0f, max.toFloat())
            target = t
            if (Math.round(t) != Math.round(from)) change(Math.round(t))
        }, Orientation.Horizontal, enabled = value != null, onDragStopped = { target = null })) {
            val r = CornerRadius(8.dp.toPx())
            val h = 32.dp.toPx(); val top = (size.height - h) / 2
            drawRoundRect(c.panel, Offset(0f, top), Size(size.width, h), r)
            drawRoundRect(c.line, Offset(0f, top), Size(size.width, h), r, Stroke(1.dp.toPx()))
            val cap = 12.dp.toPx()
            fun x(v: Float) = v / max * (size.width - cap)
            if (value != null) drawRoundRect(c.cap, Offset(x(value.toFloat()), top - 4.dp.toPx()), Size(cap, h + 8.dp.toPx()), CornerRadius(3.dp.toPx()))
            target?.let { val tall = (h + 8.dp.toPx()) * 2; drawRoundRect(c.ink, Offset(x(it), top + h + 4.dp.toPx() - tall), Size(cap, tall), CornerRadius(3.dp.toPx()), Stroke(3.dp.toPx())) }
        }
    }
}
