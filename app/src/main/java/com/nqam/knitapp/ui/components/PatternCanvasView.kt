package com.nqam.knitapp.ui.components

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.domain.engine.PieceSplitter
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.drawing.BlueprintStyle
import com.nqam.knitapp.drawing.PatternDrawingLayout
import com.nqam.knitapp.drawing.PatternDrawingRenderer
import com.nqam.knitapp.drawing.PieceViewportTransform
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun PatternCanvasView(
    pattern: CalculatedPattern,
    selectedPiece: PiecePattern?,
    style: BlueprintStyle,
    unitMode: DrawingUnitMode,
    showGrid: Boolean,
    modifier: Modifier = Modifier,
    highlightedField: MeasurementField? = null,
    pieceSplitLines: Map<String, List<Int>> = emptyMap(),
    interactiveSplitEnabled: Boolean = false,
    useBasePiecesInGrid: Boolean = false,
    onAddSplitLine: ((pieceId: String, maxStitches: Int) -> Unit)? = null,
    onMoveSplitLine: ((pieceId: String, cutIndex: Int, newStitch: Int, maxStitches: Int) -> Unit)? = null,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var activeDragCut by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var showAddCutMenu by remember { mutableStateOf(false) }

    val density = LocalDensity.current.density
    val textScale = (density * 0.65f).coerceIn(1.0f, 1.8f)

    val latestPattern by rememberUpdatedState(pattern)
    val latestSelected by rememberUpdatedState(selectedPiece)
    val latestSplits by rememberUpdatedState(pieceSplitLines)
    val latestInteractive by rememberUpdatedState(interactiveSplitEnabled)
    val latestUseBase by rememberUpdatedState(useBasePiecesInGrid)
    val latestOnMove by rememberUpdatedState(onMoveSplitLine)

    BoxWithConstraints(
        modifier = modifier.clipToBounds(),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }

        fun computeTransforms(): List<PieceViewportTransform> {
            val sel = latestSelected
            if (sel != null) {
                return listOf(
                    PatternDrawingLayout.computePieceTransform(
                        pieceId = sel.id,
                        maxStitches = sel.maxStitches,
                        maxWidthCm = sel.maxWidthCm,
                        maxHeightCm = sel.maxHeightCm,
                        boundsLeft = 0f,
                        boundsTop = 0f,
                        boundsW = widthPx,
                        boundsH = heightPx,
                        textScale = textScale,
                    )
                )
            }
            val list = if (latestUseBase) latestPattern.basePieces else latestPattern.pieces
            if (list.isEmpty()) return emptyList()
            val aspect = widthPx / heightPx.coerceAtLeast(1f)
            val cols = when {
                list.size == 1 -> 1
                aspect >= 1.45f && list.size >= 3 -> 3
                aspect <= 0.72f && widthPx < 700f -> 1
                else -> 2
            }
            val rows = (list.size + cols - 1) / cols
            val cellW = widthPx / cols
            val cellH = heightPx / rows
            val maxPieceW = list.maxOf { it.maxWidthCm }.coerceAtLeast(10.0)
            val maxPieceH = list.maxOf { it.maxHeightCm }.coerceAtLeast(10.0)
            val uniformPx = PatternDrawingLayout.computeUniformPxPerCm(
                boundsW = cellW,
                boundsH = cellH,
                maxPieceW = maxPieceW,
                maxPieceH = maxPieceH,
                textScale = textScale,
            )
            return list.mapIndexed { idx, p ->
                val col = idx % cols
                val row = idx / cols
                PatternDrawingLayout.computePieceTransform(
                    pieceId = p.id,
                    maxStitches = p.maxStitches,
                    maxWidthCm = p.maxWidthCm,
                    maxHeightCm = p.maxHeightCm,
                    boundsLeft = col * cellW,
                    boundsTop = row * cellH,
                    boundsW = cellW,
                    boundsH = cellH,
                    textScale = textScale,
                    forcedPxPerCm = uniformPx,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    val handleHitRadiusPx = 34.dp.toPx()
                    val lineHitDistPx = 18.dp.toPx()

                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        var draggedTarget: Pair<PieceViewportTransform, Int>? = null

                        if (latestInteractive && latestOnMove != null) {
                            val unzoomedX = (firstDown.position.x - widthPx / 2f - offset.x) / scale + widthPx / 2f
                            val unzoomedY = (firstDown.position.y - heightPx / 2f - offset.y) / scale + heightPx / 2f
                            val transforms = computeTransforms()
                            var bestScore = Float.MAX_VALUE

                            for (tr in transforms) {
                                val cuts = PieceSplitter.sanitizeCuts(
                                    latestSplits[tr.pieceId].orEmpty(),
                                    tr.maxStitches,
                                )
                                cuts.forEachIndexed { idx, cutSts ->
                                    val cutX = tr.originX + (cutSts.toFloat() / tr.maxStitches.coerceAtLeast(1)) * tr.drawW
                                    val handleDist = hypot(unzoomedX - cutX, unzoomedY - tr.handleY)
                                    val alongLine = abs(unzoomedX - cutX) <= lineHitDistPx &&
                                        unzoomedY >= (tr.originBottomY - tr.drawH - 20f) &&
                                        unzoomedY <= (tr.originBottomY + 12f)
                                    if (handleDist <= handleHitRadiusPx || alongLine) {
                                        val score = handleDist
                                        if (score < bestScore) {
                                            bestScore = score
                                            draggedTarget = tr to idx
                                        }
                                    }
                                }
                            }
                        }

                        if (draggedTarget != null) {
                            val (tr, cutIdx) = draggedTarget
                            activeDragCut = tr.pieceId to cutIdx
                            firstDown.consume()

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == firstDown.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                if (change.positionChanged()) {
                                    val unzoomedX = (change.position.x - widthPx / 2f - offset.x) / scale + widthPx / 2f
                                    val frac = ((unzoomedX - tr.originX) / tr.drawW.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    val rawSts = (frac * tr.maxStitches).roundToInt().coerceIn(1, tr.maxStitches - 1)
                                    latestOnMove?.invoke(tr.pieceId, cutIdx, rawSts, tr.maxStitches)
                                    change.consume()
                                }
                            }
                            activeDragCut = null
                        } else {
                            // Normal pan/zoom gesture
                            while (true) {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (zoom != 1f || pan != Offset.Zero) {
                                    val newScale = (scale * zoom).coerceIn(0.75f, 4.0f)
                                    scale = newScale
                                    offset = if (newScale <= 1.01f) Offset.Zero else offset + pan
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                                if (event.changes.none { it.pressed }) break
                            }
                        }
                    }
                },
        ) {
            drawIntoCanvas { composeCanvas ->
                val nativeCanvas = composeCanvas.nativeCanvas
                nativeCanvas.save()
                nativeCanvas.translate(size.width / 2f + offset.x, size.height / 2f + offset.y)
                nativeCanvas.scale(scale, scale)
                nativeCanvas.translate(-size.width / 2f, -size.height / 2f)

                val bounds = RectF(0f, 0f, size.width, size.height)
                if (selectedPiece == null) {
                    PatternDrawingRenderer.drawAllPiecesGrid(
                        canvas = nativeCanvas,
                        bounds = bounds,
                        pattern = pattern,
                        style = style,
                        unitMode = unitMode,
                        showGrid = showGrid,
                        textScale = textScale,
                        highlightedField = highlightedField,
                        useBasePieces = useBasePiecesInGrid,
                        pieceSplitLines = pieceSplitLines,
                        activeDragCut = activeDragCut,
                    )
                } else {
                    PatternDrawingRenderer.drawSinglePiece(
                        canvas = nativeCanvas,
                        bounds = bounds,
                        piece = selectedPiece,
                        style = style,
                        unitMode = unitMode,
                        showGrid = showGrid,
                        textScale = textScale,
                        highlightedField = highlightedField,
                        showMachineNeedles = pattern.project.knittingMode != KnittingMode.HAND,
                        cutLines = pieceSplitLines[selectedPiece.id].orEmpty(),
                        activeDragCutIndex = if (activeDragCut?.first == selectedPiece.id) activeDragCut?.second else null,
                    )
                }
                nativeCanvas.restore()
            }
        }

        if (highlightedField != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                tonalElevation = 4.dp,
            ) {
                Text(
                    text = "Подсветка: ${highlightedField.titleRu}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Interactive "+ Отсечение" button in bottom-start when enabled
        if (interactiveSplitEnabled && onAddSplitLine != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        val sel = selectedPiece
                        if (sel != null) {
                            onAddSplitLine(sel.id, sel.maxStitches)
                        } else {
                            showAddCutMenu = true
                        }
                    },
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (selectedPiece != null) "+ Отсечение" else "+ Отсечение детали")
                }

                DropdownMenu(
                    expanded = showAddCutMenu,
                    onDismissRequest = { showAddCutMenu = false },
                ) {
                    pattern.basePieces.forEach { basePiece ->
                        val count = pieceSplitLines[basePiece.id].orEmpty().size
                        DropdownMenuItem(
                            text = {
                                val badge = if (count > 0) " (отсечений: $count)" else ""
                                Text("${basePiece.title} (${basePiece.maxStitches} п.)$badge")
                            },
                            onClick = {
                                showAddCutMenu = false
                                onAddSplitLine(basePiece.id, basePiece.maxStitches)
                            },
                        )
                    }
                }
            }
        }

        // Zoom toolbar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 4.dp,
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = { scale = (scale - 0.25f).coerceAtLeast(0.75f) }) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Уменьшить")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "${(scale * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Spacer(Modifier.width(4.dp))
                FilledTonalIconButton(onClick = { scale = (scale + 0.25f).coerceAtMost(4.0f) }) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Увеличить")
                }
                Spacer(Modifier.width(4.dp))
                FilledTonalIconButton(
                    onClick = {
                        scale = 1f
                        offset = Offset.Zero
                    },
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Сбросить масштаб")
                }
            }
        }
    }
}
