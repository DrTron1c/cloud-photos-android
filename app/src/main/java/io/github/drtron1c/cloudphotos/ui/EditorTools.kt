package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.drtron1c.cloudphotos.ai.SubjectMask
import kotlin.math.min
import kotlin.math.roundToInt

/** The editor's colours: Edit › ••• › Appearance (System, Dark or Light), as on iPhone. */
class EditColors(
    val bg: Color, val fg: Color, val chip: Color, val chip2: Color,
    val dim: Color, val dim2: Color, val ring: Color, val icon: Color,
) {
    companion object {
        val Dark = EditColors(
            Color.Black, Color.White, Color(0xFF2C2C2E), Color(0xFF3A3A3C),
            Color(0xFF888888), Color(0xFFCCCCCC), Color(0xFF636366), Color(0xFFAEAEB2),
        )
        val Light = EditColors(
            Color(0xFFF2F2F7), Color.Black, Color(0xFFE5E5EA), Color(0xFFD1D1D6),
            Color(0xFF8E8E93), Color(0xFF6C6C70), Color(0xFFC7C7CC), Color(0xFF3C3C43),
        )
    }
}

val LocalEditColors = staticCompositionLocalOf { EditColors.Dark }

/** The editor's on-device AI tools (iOS 27's Tools). */
enum class AiTool(val title: String) { CleanUp("Clean Up"), Extend("Extend"), Reframe("Reframe") }

/** One Clean Up brush line: points as fractions of the photo, and the brush's radius (a fraction of its width). */
class BrushMark(val points: FloatArray, val radius: Float)

/** Clean Up's marks as "fill in here" pixels for a [w]×[h] photo. */
fun maskFrom(marks: List<BrushMark>, w: Int, h: Int): BooleanArray {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
    val c = android.graphics.Canvas(bmp)
    for (m in marks) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
            strokeWidth = (m.radius * 2f * w).coerceAtLeast(2f)
            color = android.graphics.Color.BLACK
        }
        val p = m.points
        if (p.size == 2) {
            paint.style = android.graphics.Paint.Style.FILL
            c.drawCircle(p[0] * w, p[1] * h, m.radius * w, paint)
        } else if (p.size >= 4) {
            c.drawPath(EditRender.path(p, w.toFloat(), h.toFloat()), paint)
        }
    }
    val buf = java.nio.ByteBuffer.allocate(bmp.rowBytes * h)
    bmp.copyPixelsToBuffer(buf)
    val row = bmp.rowBytes
    bmp.recycle()
    val a = buf.array()
    return BooleanArray(w * h) { i -> (a[(i / w) * row + i % w].toInt() and 0xff) > 24 }
}

/** The subject (where [mask] says) as "fill in here" pixels for a [w]×[h] photo, a little wider. */
fun maskFrom(mask: SubjectMask, w: Int, h: Int): BooleanArray {
    val on = BooleanArray(w * h) { i -> mask.at((i % w + 0.5f) / w, (i / w + 0.5f) / h) > 0.2f }
    io.github.drtron1c.cloudphotos.ai.PhotoTools.dilate(on, w, h, maxOf(2, (maxOf(w, h) * 0.01f).roundToInt()))
    return on
}

/**
 * The photo itself (before cropping), for Clean Up, Extend and Reframe: brush over or tap what to
 * remove; see how far Extend goes; drag the subject to Reframe.
 */
@Composable
internal fun ToolsCanvas(
    image: ImageBitmap,
    mode: AiTool,
    brush: Float,
    busy: Boolean,
    extend: Float,
    subject: ImageBitmap?,
    subjectBox: android.graphics.RectF?,
    reframe: Offset,
    onMark: (BrushMark) -> Unit,
    onTap: (Offset) -> Unit,
    onReframe: (Offset) -> Unit,
) {
    val ec = LocalEditColors.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val cw = with(density) { maxWidth.toPx() }
        val ch = with(density) { maxHeight.toPx() }
        val iw = image.width.toFloat()
        val ih = image.height.toFloat()
        val scale = min(cw / iw, ch / ih)
        val dw = iw * scale
        val dh = ih * scale
        val ox = (cw - dw) / 2f
        val oy = (ch - dh) / 2f
        val live = remember { mutableStateListOf<Float>() }
        val latestReframe by rememberUpdatedState(reframe)
        val brushPx = brush * dw
        val gestures = Modifier.pointerInput(mode, dw, dh, ox, oy, brush, busy) {
            if (busy) return@pointerInput
            fun norm(o: Offset) = Offset(((o.x - ox) / dw).coerceIn(0f, 1f), ((o.y - oy) / dh).coerceIn(0f, 1f))
            awaitEachGesture {
                val down = awaitFirstDown()
                when (mode) {
                    AiTool.CleanUp -> {
                        live.clear()
                        val n0 = norm(down.position)
                        live += n0.x; live += n0.y
                        var moved = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            val n = norm(c.position)
                            live += n.x; live += n.y
                        }
                        if (moved) onMark(BrushMark(live.toFloatArray(), brush)) else onTap(n0)
                        live.clear()
                    }
                    AiTool.Reframe -> {
                        val start = latestReframe
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            val d = c.position - down.position
                            onReframe(Offset(start.x + d.x / dw, start.y + d.y / dh))
                        }
                    }
                    AiTool.Extend -> Unit
                }
            }
        }
        Canvas(Modifier.fillMaxSize().then(gestures)) {
            if (mode == AiTool.Extend && extend > 0f) {
                // The new edges to fill: a checkerboard round the photo, shrunk to fit.
                val k = 1f / (1f + 2f * extend)
                val cell = 10.dp.toPx()
                var y = oy
                var row = 0
                while (y < oy + dh) {
                    var x = ox
                    var col = 0
                    while (x < ox + dw) {
                        drawRect(if ((row + col) % 2 == 0) Color(0xFF8E8E93) else Color(0xFFC7C7CC), Offset(x, y), Size(min(cell, ox + dw - x), min(cell, oy + dh - y)))
                        x += cell; col++
                    }
                    y += cell; row++
                }
                val iw2 = dw * k
                val ih2 = dh * k
                drawImage(
                    image, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset((ox + (dw - iw2) / 2).roundToInt(), (oy + (dh - ih2) / 2).roundToInt()),
                    dstSize = IntSize(iw2.roundToInt().coerceAtLeast(1), ih2.roundToInt().coerceAtLeast(1)),
                )
            } else {
                drawImage(
                    image, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()), dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                )
            }
            if (mode == AiTool.CleanUp && live.size >= 2) {
                // The brush: a soft white glow where you paint, as on iPhone.
                val path = Path()
                path.moveTo(ox + live[0] * dw, oy + live[1] * dh)
                var i = 2
                while (i + 1 < live.size) { path.lineTo(ox + live[i] * dw, oy + live[i + 1] * dh); i += 2 }
                drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(width = brushPx * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (mode == AiTool.Reframe && subject != null && subjectBox != null) {
                val r = subjectBox
                drawImage(
                    subject, srcOffset = IntOffset.Zero, srcSize = IntSize(subject.width, subject.height),
                    dstOffset = IntOffset((ox + (r.left + reframe.x) * dw).roundToInt(), (oy + (r.top + reframe.y) * dh).roundToInt()),
                    dstSize = IntSize((r.width() * dw).roundToInt().coerceAtLeast(1), (r.height() * dh).roundToInt().coerceAtLeast(1)),
                )
            }
        }
        if (busy) {
            Box(Modifier.fillMaxSize().background(ec.bg.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(30.dp), color = ec.fg, strokeWidth = 2.5.dp)
            }
        }
    }
}

/** Markup › Text: what to write. */
@Composable
internal fun MarkTextDialog(initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Text") },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onDone(text.trim()) else onDismiss() }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Markup › Signature: use one you made before, or sign with your finger (it's then kept on this
 * device for next time); Remove takes a saved one away.
 */
@Composable
internal fun SignatureDialog(saved: List<Signature>, onRemove: (Int) -> Unit, onDismiss: () -> Unit, onDone: (Signature, Boolean) -> Unit) {
    val lines = remember { mutableStateListOf<FloatArray>() }
    val live = remember { mutableStateListOf<Float>() }
    var padSize by remember { mutableStateOf(IntSize(1, 1)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Signature") },
        text = {
            Column {
                if (saved.isNotEmpty()) {
                    Text("Your signatures", color = Color.Gray)
                    for ((i, sig) in saved.withIndex()) {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)
                                    .clickable(onClickLabel = "Use this signature") { onDone(sig, false) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    // Fitted into the row, keeping its shape.
                                    val bw = min(size.width, size.height * sig.aspect)
                                    val bh = bw / sig.aspect
                                    drawSignature(sig.lines, Offset(0f, (size.height - bh) / 2f), Size(bw, bh), 2.dp.toPx())
                                }
                            }
                            TextButton(onClick = { onRemove(i) }) { Text("Remove", color = Color(0xFFFF3B30)) }
                        }
                    }
                    Text("Or sign below.", color = Color.Gray, modifier = Modifier.padding(top = 10.dp))
                } else {
                    Text("Sign with your finger.", color = Color.Gray)
                }
                Box(
                    Modifier.fillMaxWidth().height(160.dp).padding(top = 8.dp).background(Color.White)
                        .onSizeChanged { padSize = it }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                live.clear()
                                live += down.position.x / size.width; live += down.position.y / size.height
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    c.consume()
                                    live += (c.position.x / size.width).coerceIn(0f, 1f); live += (c.position.y / size.height).coerceIn(0f, 1f)
                                }
                                if (live.size >= 4) lines += live.toFloatArray()
                                live.clear()
                            }
                        },
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        fun draw(p: FloatArray) {
                            val path = Path()
                            path.moveTo(p[0] * size.width, p[1] * size.height)
                            var i = 2
                            while (i + 1 < p.size) { path.lineTo(p[i] * size.width, p[i + 1] * size.height); i += 2 }
                            drawPath(path, Color.Black, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        lines.forEach { draw(it) }
                        if (live.size >= 4) draw(live.toFloatArray())
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (lines.isEmpty()) { onDismiss(); return@TextButton }
                // Fitted to its own box, lines separated by NaN; its shape measured in real pixels.
                val all = lines.flatMap { it.toList() }
                val xs = all.filterIndexed { i, _ -> i % 2 == 0 }
                val ys = all.filterIndexed { i, _ -> i % 2 == 1 }
                val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
                val sw = (maxX - minX).coerceAtLeast(0.001f); val sh = (maxY - minY).coerceAtLeast(0.001f)
                val out = ArrayList<Float>()
                for (l in lines) {
                    var i = 0
                    while (i + 1 < l.size) { out += (l[i] - minX) / sw; out += (l[i + 1] - minY) / sh; i += 2 }
                    out += Float.NaN; out += Float.NaN
                }
                val aspect = ((sw * padSize.width) / (sh * padSize.height).coerceAtLeast(1f)).coerceIn(0.2f, 12f)
                onDone(Signature(out.toFloatArray(), aspect), true)
            }) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = { if (lines.isNotEmpty()) lines.clear() else onDismiss() }) { Text(if (lines.isNotEmpty()) "Clear" else "Cancel") }
        },
    )
}

/** A signature's lines (fractions of its box, NaN between lines) drawn into the box at [at], [box]. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSignature(p: FloatArray, at: Offset, box: Size, width: Float) {
    val path = Path()
    var pen = false
    var i = 0
    while (i + 1 < p.size) {
        if (p[i].isNaN()) pen = false
        else {
            val x = at.x + p[i] * box.width; val y = at.y + p[i + 1] * box.height
            if (pen) path.lineTo(x, y) else { path.moveTo(x, y); pen = true }
        }
        i += 2
    }
    drawPath(path, Color.Black, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
