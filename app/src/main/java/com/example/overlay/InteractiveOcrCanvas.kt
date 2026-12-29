package com.example.overlay

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ocr.DetectedQrCode
import com.example.ocr.OcrUnit
import com.example.ocr.SelectionMode
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.SuccessTeal
import com.example.ui.theme.TealGlow
import kotlin.math.max
import kotlin.math.min

/** Computes the drawn rectangle of a bitmap laid out with [ContentScale.Fit] inside [containerSize]. */
private fun computeFitRect(imageWidth: Int, imageHeight: Int, containerSize: IntSize): Rect {
  if (imageWidth <= 0 || imageHeight <= 0 || containerSize.width <= 0 || containerSize.height <= 0) {
    return Rect.Zero
  }
  val cw = containerSize.width.toFloat()
  val ch = containerSize.height.toFloat()
  val iw = imageWidth.toFloat()
  val ih = imageHeight.toFloat()
  val scale = min(cw / iw, ch / ih)
  val dw = iw * scale
  val dh = ih * scale
  val left = (cw - dw) / 2f
  val top = (ch - dh) / 2f
  return Rect(left, top, left + dw, top + dh)
}

private fun normalizedToScreenRect(box: android.graphics.RectF, fitRect: Rect): Rect =
  Rect(
    left = fitRect.left + box.left * fitRect.width,
    top = fitRect.top + box.top * fitRect.height,
    right = fitRect.left + box.right * fitRect.width,
    bottom = fitRect.top + box.bottom * fitRect.height,
  )

@Composable
fun InteractiveOcrCanvas(
  bitmap: Bitmap,
  units: List<OcrUnit>,
  qrCodes: List<DetectedQrCode>,
  selectedIds: Set<Int>,
  mode: SelectionMode,
  isScanning: Boolean,
  zoomScale: Float,
  panOffset: Offset,
  onTransformChange: (Float, Offset) -> Unit,
  onToggleUnit: (Int) -> Unit,
  onSelectUnits: (Set<Int>) -> Unit,
  onQrClick: (DetectedQrCode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
  var containerSize by remember { mutableStateOf(IntSize.Zero) }
  var lassoStart by remember { mutableStateOf<Offset?>(null) }
  var lassoCurrent by remember { mutableStateOf<Offset?>(null) }
  var paintAddedIds by remember { mutableStateOf<Set<Int>>(emptySet()) }

  val currentUnits by rememberUpdatedState(units)
  val currentQrCodes by rememberUpdatedState(qrCodes)
  val currentSelected by rememberUpdatedState(selectedIds)
  val currentMode by rememberUpdatedState(mode)
  val currentScale by rememberUpdatedState(zoomScale)
  val currentPan by rememberUpdatedState(panOffset)
  val currentOnTransform by rememberUpdatedState(onTransformChange)
  val currentOnToggle by rememberUpdatedState(onToggleUnit)
  val currentOnSelect by rememberUpdatedState(onSelectUnits)
  val currentOnQrClick by rememberUpdatedState(onQrClick)

  val fitRect =
    remember(bitmap, containerSize) {
      computeFitRect(bitmap.width, bitmap.height, containerSize)
    }

  val scanProgress =
    if (isScanning) {
      val transition = rememberInfiniteTransition(label = "ocr_scan_beam")
      transition
        .animateFloat(
          initialValue = 0.05f,
          targetValue = 0.95f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 900, easing = LinearEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "beam_y",
        )
        .value
    } else {
      0f
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .onSizeChanged { containerSize = it }
        // Multi-touch pinch-to-zoom and two-finger pan
        .pointerInput(containerSize) {
          awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
              val event = awaitPointerEvent()
              val pressedCount = event.changes.count { it.pressed }
              if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                val nextScale = (currentScale * zoomChange).coerceIn(1f, 4f)
                val maxPanX = containerSize.width * (nextScale - 1f) / 2f
                val maxPanY = containerSize.height * (nextScale - 1f) / 2f
                val nextPan =
                  if (nextScale <= 1.01f) {
                    Offset.Zero
                  } else {
                    Offset(
                      x = (currentPan.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                      y = (currentPan.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                    )
                  }
                currentOnTransform(nextScale, nextPan)
                event.changes.forEach { it.consume() }
              }
            } while (event.changes.any { it.pressed })
          }
        },
  ) {
    // Inner content receives single-finger taps/drags inside the SAME transformed coordinate space
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .graphicsLayer {
            scaleX = zoomScale
            scaleY = zoomScale
            translationX = panOffset.x
            translationY = panOffset.y
          }
          .pointerInput(fitRect, isScanning) {
            if (isScanning || fitRect.isEmpty) return@pointerInput
            detectTapGestures(
              onDoubleTap = {
                if (currentScale > 1.05f) {
                  currentOnTransform(1f, Offset.Zero)
                } else {
                  currentOnTransform(2.2f, Offset.Zero)
                }
              },
              onTap = { tapOffset ->
                val qrHit =
                  currentQrCodes.firstOrNull { qr ->
                    val r = normalizedToScreenRect(qr.normalizedBox, fitRect)
                    val pad = 10.dp.toPx() / currentScale.coerceAtLeast(1f)
                    tapOffset.x in (r.left - pad)..(r.right + pad) &&
                      tapOffset.y in (r.top - pad)..(r.bottom + pad)
                  }
                if (qrHit != null) {
                  currentOnQrClick(qrHit)
                  return@detectTapGestures
                }

                val pad = 8.dp.toPx() / currentScale.coerceAtLeast(1f)
                val hit =
                  currentUnits.firstOrNull { unit ->
                    val r = normalizedToScreenRect(unit.normalizedBox, fitRect)
                    tapOffset.x in (r.left - pad)..(r.right + pad) &&
                      tapOffset.y in (r.top - pad)..(r.bottom + pad)
                  }
                if (hit != null) {
                  currentOnToggle(hit.id)
                }
              },
            )
          }
          .pointerInput(fitRect, isScanning) {
            if (isScanning || fitRect.isEmpty) return@pointerInput
            detectDragGestures(
              onDragStart = { startOffset ->
                if (currentMode == SelectionMode.LASSO) {
                  lassoStart = startOffset
                  lassoCurrent = startOffset
                } else {
                  paintAddedIds = emptySet()
                  val pad = 10.dp.toPx() / currentScale.coerceAtLeast(1f)
                  val hit =
                    currentUnits.firstOrNull { unit ->
                      val r = normalizedToScreenRect(unit.normalizedBox, fitRect)
                      startOffset.x in (r.left - pad)..(r.right + pad) &&
                        startOffset.y in (r.top - pad)..(r.bottom + pad)
                    }
                  if (hit != null) {
                    paintAddedIds = setOf(hit.id)
                    currentOnSelect(currentSelected + hit.id)
                  }
                }
              },
              onDrag = { change, _ ->
                if (change.pressed) {
                  val pos = change.position
                  change.consume()
                  if (currentMode == SelectionMode.LASSO) {
                    lassoCurrent = pos
                    val start = lassoStart ?: return@detectDragGestures
                    val lassoRect =
                      Rect(
                        left = min(start.x, pos.x),
                        top = min(start.y, pos.y),
                        right = max(start.x, pos.x),
                        bottom = max(start.y, pos.y),
                      )
                    val insideIds =
                      currentUnits
                        .filter { unit ->
                          val r = normalizedToScreenRect(unit.normalizedBox, fitRect)
                          lassoRect.overlaps(r)
                        }
                        .map { it.id }
                        .toSet()
                    currentOnSelect(insideIds)
                  } else {
                    val pad = 10.dp.toPx() / currentScale.coerceAtLeast(1f)
                    val hitIds =
                      currentUnits
                        .filter { unit ->
                          val r = normalizedToScreenRect(unit.normalizedBox, fitRect)
                          pos.x in (r.left - pad)..(r.right + pad) &&
                            pos.y in (r.top - pad)..(r.bottom + pad)
                        }
                        .map { it.id }
                        .toSet()
                    if (hitIds.isNotEmpty()) {
                      val newlyAdded = hitIds - paintAddedIds
                      if (newlyAdded.isNotEmpty()) {
                        paintAddedIds = paintAddedIds + newlyAdded
                        currentOnSelect(currentSelected + newlyAdded)
                      }
                    }
                  }
                }
              },
              onDragEnd = {
                lassoStart = null
                lassoCurrent = null
                paintAddedIds = emptySet()
              },
              onDragCancel = {
                lassoStart = null
                lassoCurrent = null
                paintAddedIds = emptySet()
              },
            )
          },
    ) {
      Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
      )

      Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(color = Color.Black.copy(alpha = if (isScanning) 0.42f else 0.28f))
        if (fitRect.isEmpty) return@Canvas

        val invScale = 1f / zoomScale.coerceAtLeast(1f)

        // Viewfinder corner brackets
        val bracketLen = 22.dp.toPx() * invScale
        val bracketStroke = 2.5.dp.toPx() * invScale
        val bracketColor = TealGlow.copy(alpha = 0.85f)
        val bPad = 6.dp.toPx() * invScale
        val l = fitRect.left + bPad
        val t = fitRect.top + bPad
        val r = fitRect.right - bPad
        val b = fitRect.bottom - bPad

        drawLine(bracketColor, Offset(l, t), Offset(l + bracketLen, t), bracketStroke)
        drawLine(bracketColor, Offset(l, t), Offset(l, t + bracketLen), bracketStroke)
        drawLine(bracketColor, Offset(r, t), Offset(r - bracketLen, t), bracketStroke)
        drawLine(bracketColor, Offset(r, t), Offset(r, t + bracketLen), bracketStroke)
        drawLine(bracketColor, Offset(l, b), Offset(l + bracketLen, b), bracketStroke)
        drawLine(bracketColor, Offset(l, b), Offset(l, b - bracketLen), bracketStroke)
        drawLine(bracketColor, Offset(r, b), Offset(r - bracketLen, b), bracketStroke)
        drawLine(bracketColor, Offset(r, b), Offset(r, b - bracketLen), bracketStroke)

        if (isScanning) {
          val beamY = fitRect.top + fitRect.height * scanProgress
          val beamBand = 72.dp.toPx()
          drawRect(
            brush =
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color.Transparent,
                    TealGlow.copy(alpha = 0.35f),
                    Color.Transparent,
                  ),
                startY = beamY - beamBand / 2f,
                endY = beamY + beamBand / 2f,
              ),
            topLeft = Offset(fitRect.left, (beamY - beamBand / 2f).coerceAtLeast(fitRect.top)),
            size = Size(fitRect.width, beamBand),
          )
          drawLine(
            color = TealGlow,
            start = Offset(fitRect.left, beamY),
            end = Offset(fitRect.right, beamY),
            strokeWidth = 2.dp.toPx(),
          )
        } else {
          // Detected QR/Barcode boxes in emerald green
          val qrCorner = CornerRadius(10.dp.toPx() * invScale, 10.dp.toPx() * invScale)
          qrCodes.forEach { qr ->
            val box = normalizedToScreenRect(qr.normalizedBox, fitRect)
            drawRoundRect(
              color = SuccessTeal.copy(alpha = 0.22f),
              topLeft = Offset(box.left, box.top),
              size = Size(box.width.coerceAtLeast(8f), box.height.coerceAtLeast(8f)),
              cornerRadius = qrCorner,
            )
            drawRoundRect(
              color = SuccessTeal,
              topLeft = Offset(box.left, box.top),
              size = Size(box.width.coerceAtLeast(8f), box.height.coerceAtLeast(8f)),
              cornerRadius = qrCorner,
              style =
                Stroke(
                  width = 2.4.dp.toPx() * invScale,
                  pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f * invScale, 8f * invScale), 0f),
                ),
            )
          }

          // Detected text unit boxes
          val corner = CornerRadius(6.dp.toPx() * invScale, 6.dp.toPx() * invScale)
          val padPx = 2.dp.toPx() * invScale
          units.forEach { unit ->
            val box = normalizedToScreenRect(unit.normalizedBox, fitRect)
            val selected = unit.id in selectedIds
            val fill =
              if (selected) AmberHighlight.copy(alpha = 0.36f)
              else TealGlow.copy(alpha = 0.14f)
            val stroke =
              if (selected) AmberHighlight.copy(alpha = 0.96f)
              else TealGlow.copy(alpha = 0.62f)
            val strokeWidth = (if (selected) 2.dp.toPx() else 1.dp.toPx()) * invScale

            val topLeft = Offset(box.left - padPx, box.top - padPx)
            val size =
              Size(
                (box.width + padPx * 2).coerceAtLeast(4f),
                (box.height + padPx * 2).coerceAtLeast(4f),
              )

            drawRoundRect(color = fill, topLeft = topLeft, size = size, cornerRadius = corner)
            drawRoundRect(
              color = stroke,
              topLeft = topLeft,
              size = size,
              cornerRadius = corner,
              style = Stroke(width = strokeWidth),
            )
          }
        }

        // Active lasso rectangle
        val start = lassoStart
        val cur = lassoCurrent
        if (start != null && cur != null) {
          val left = min(start.x, cur.x)
          val top = min(start.y, cur.y)
          val width = max(start.x, cur.x) - left
          val height = max(start.y, cur.y) - top
          drawRoundRect(
            color = AmberHighlight.copy(alpha = 0.18f),
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(10.dp.toPx() * invScale, 10.dp.toPx() * invScale),
          )
          drawRoundRect(
            color = AmberHighlight,
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(10.dp.toPx() * invScale, 10.dp.toPx() * invScale),
            style =
              Stroke(
                width = 2.dp.toPx() * invScale,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f * invScale, 10f * invScale), 0f),
              ),
          )
        }
      }
    }
  }
}
