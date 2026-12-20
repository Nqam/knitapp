package com.nqam.knitapp.ui.components

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.drawing.BlueprintStyle
import com.nqam.knitapp.drawing.PatternDrawingRenderer

@Composable
fun PatternCanvasView(
    pattern: CalculatedPattern,
    selectedPiece: PiecePattern?,
    style: BlueprintStyle,
    unitMode: DrawingUnitMode,
    showGrid: Boolean,
    modifier: Modifier = Modifier,
    highlightedField: MeasurementField? = null,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current.density

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(0.75f, 4.0f)
                    scale = newScale
                    offset = if (newScale <= 1.01f) {
                        Offset.Zero
                    } else {
                        offset + pan
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawIntoCanvas { composeCanvas ->
                val nativeCanvas = composeCanvas.nativeCanvas
                nativeCanvas.save()
                nativeCanvas.translate(size.width / 2f + offset.x, size.height / 2f + offset.y)
                nativeCanvas.scale(scale, scale)
                nativeCanvas.translate(-size.width / 2f, -size.height / 2f)

                val bounds = RectF(0f, 0f, size.width, size.height)
                val textScale = (density * 0.65f).coerceIn(1.0f, 1.8f)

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
                        showMachineNeedles = pattern.project.knittingMode != com.nqam.knitapp.domain.model.KnittingMode.HAND,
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
