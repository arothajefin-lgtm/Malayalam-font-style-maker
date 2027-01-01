package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.drawing.DrawTool
import com.example.ui.drawing.DrawingCanvasEngine
import com.example.ui.drawing.PasteLayer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GuideAscender
import com.example.ui.theme.GuideBaseline
import com.example.ui.theme.GuideCapHeight
import com.example.ui.theme.GuideDescender
import com.example.ui.theme.GuideMidline
import com.example.ui.theme.StudioBorder
import kotlin.math.roundToInt

@Composable
fun DrawingCanvasCard(
    drawingEngine: DrawingCanvasEngine,
    inkVersion: Int,
    ghostBitmap: Bitmap?,
    pasteLayer: PasteLayer?,
    activeTool: DrawTool,
    brushSize: Int,
    smoothLevel: Int,
    nibAngle: Int,
    onInkUpdated: () -> Unit,
    onDragPaste: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canvasLogicSize = DrawingCanvasEngine.CANVAS_SIZE.toFloat()
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
    val dotEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 8f), 0f) }
    val inkImageBitmap = remember(inkVersion) { drawingEngine.inkBitmap.asImageBitmap() }
    val ghostImageBitmap = remember(ghostBitmap) { ghostBitmap?.asImageBitmap() }
    val pasteImageBitmap = remember(pasteLayer?.cachedBitmap) { pasteLayer?.cachedBitmap?.asImageBitmap() }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, 380.dp)
        Box(
            modifier = Modifier
                .widthIn(max = side)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .border(2.dp, StudioBorder, RoundedCornerShape(16.dp))
                .testTag("drawing_canvas"),
        ) {
            // 1. Static Typography Guidelines
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                drawRect(
                    color = Color(0x6664748B),
                    topLeft = Offset(w * 0.06f, h * 0.12f),
                    size = Size(w * 0.88f, h * 0.83f),
                    style = Stroke(width = 2f, pathEffect = dashEffect),
                )
                drawLine(
                    color = Color(0x5994A3B8),
                    start = Offset(w * 0.50f, h * 0.12f),
                    end = Offset(w * 0.50f, h * 0.95f),
                    strokeWidth = 2f,
                    pathEffect = dotEffect,
                )
                drawLine(
                    color = GuideAscender.copy(alpha = 0.45f),
                    start = Offset(0f, h * 0.16f),
                    end = Offset(w, h * 0.16f),
                    strokeWidth = 2f,
                    pathEffect = dashEffect,
                )
                drawLine(
                    color = GuideCapHeight.copy(alpha = 0.60f),
                    start = Offset(0f, h * 0.38f),
                    end = Offset(w, h * 0.38f),
                    strokeWidth = 2.5f,
                    pathEffect = dashEffect,
                )
                drawLine(
                    color = GuideMidline.copy(alpha = 0.45f),
                    start = Offset(0f, h * 0.58f),
                    end = Offset(w, h * 0.58f),
                    strokeWidth = 2f,
                    pathEffect = dotEffect,
                )
                drawLine(
                    color = GuideBaseline.copy(alpha = 0.75f),
                    start = Offset(0f, h * 0.78f),
                    end = Offset(w, h * 0.78f),
                    strokeWidth = 3f,
                    pathEffect = dashEffect,
                )
                drawLine(
                    color = GuideDescender.copy(alpha = 0.55f),
                    start = Offset(0f, h * 0.93f),
                    end = Offset(w, h * 0.93f),
                    strokeWidth = 2f,
                    pathEffect = dashEffect,
                )
            }

            GuidelineLabel("മുകൾ വര", GuideAscender, 0.13f)
            GuidelineLabel("അക്ഷര ഉയരം", GuideCapHeight, 0.35f)
            GuidelineLabel("അടിവര", GuideBaseline, 0.75f)
            GuidelineLabel("വാലറ്റം", GuideDescender, 0.90f)

            // 2. Ghost Watermark + Active Ink + Floating Paste Layer + Touch Input
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pasteLayer != null, activeTool, brushSize, smoothLevel, nibAngle) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val scaleX = canvasLogicSize / size.width.toFloat().coerceAtLeast(1f)
                            val scaleY = canvasLogicSize / size.height.toFloat().coerceAtLeast(1f)

                            if (pasteLayer != null) {
                                var prevX = down.position.x * scaleX
                                var prevY = down.position.y * scaleY
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val curX = change.position.x * scaleX
                                    val curY = change.position.y * scaleY
                                    if (curX != prevX || curY != prevY) {
                                        onDragPaste(curX - prevX, curY - prevY)
                                        prevX = curX
                                        prevY = curY
                                    }
                                    change.consume()
                                }
                            } else {
                                val isStylus = down.type == PointerType.Stylus
                                drawingEngine.beginStroke(
                                    x = down.position.x * scaleX,
                                    y = down.position.y * scaleY,
                                    pressure = down.pressure,
                                    isStylus = isStylus,
                                    tool = activeTool,
                                    brushSize = brushSize,
                                    nibAngle = nibAngle,
                                )
                                onInkUpdated()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        drawingEngine.endStroke(activeTool, nibAngle)
                                        onInkUpdated()
                                        break
                                    }
                                    val hist = change.historical
                                    for (h in hist) {
                                        drawingEngine.moveStroke(
                                            x = h.position.x * scaleX,
                                            y = h.position.y * scaleY,
                                            pressure = change.pressure,
                                            isStylus = change.type == PointerType.Stylus,
                                            tool = activeTool,
                                            brushSize = brushSize,
                                            smoothLevel = smoothLevel,
                                            nibAngle = nibAngle,
                                        )
                                    }
                                    drawingEngine.moveStroke(
                                        x = change.position.x * scaleX,
                                        y = change.position.y * scaleY,
                                        pressure = change.pressure,
                                        isStylus = change.type == PointerType.Stylus,
                                        tool = activeTool,
                                        brushSize = brushSize,
                                        smoothLevel = smoothLevel,
                                        nibAngle = nibAngle,
                                    )
                                    change.consume()
                                    onInkUpdated()
                                }
                            }
                        }
                    },
            ) {
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())

                if (ghostImageBitmap != null) {
                    drawImage(
                        image = ghostImageBitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = dstSize,
                    )
                }

                drawImage(
                    image = inkImageBitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = dstSize,
                )

                if (pasteLayer != null) {
                    val sx = size.width / canvasLogicSize
                    val sy = size.height / canvasLogicSize
                    if (pasteImageBitmap != null) {
                        val px = ((pasteLayer.x - pasteLayer.cachedPad) * sx).roundToInt()
                        val py = ((pasteLayer.y - pasteLayer.cachedPad) * sy).roundToInt()
                        val pw = (pasteImageBitmap.width * sx).roundToInt()
                        val ph = (pasteImageBitmap.height * sy).roundToInt()
                        drawImage(
                            image = pasteImageBitmap,
                            dstOffset = IntOffset(px, py),
                            dstSize = IntSize(pw, ph),
                        )
                    }
                    drawRect(
                        color = ElectricCyan,
                        topLeft = Offset(pasteLayer.x * sx, pasteLayer.y * sy),
                        size = Size(pasteLayer.w * sx, pasteLayer.h * sy),
                        style = Stroke(width = 3f, pathEffect = dashEffect),
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.GuidelineLabel(
    text: String,
    color: Color,
    yFraction: Float,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(end = 6.dp),
    ) {
        Text(
            text = text,
            color = color.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = (yFraction * 330f).dp)
                .background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(3.dp))
                .padding(horizontal = 3.dp),
        )
    }
}
