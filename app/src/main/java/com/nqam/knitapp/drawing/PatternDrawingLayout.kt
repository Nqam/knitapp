package com.nqam.knitapp.drawing

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class Box2D(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun intersects(other: Box2D, gap: Float = 0f): Boolean =
        left - gap < other.right &&
            right + gap > other.left &&
            top - gap < other.bottom &&
            bottom + gap > other.top

    fun overlapArea(other: Box2D): Float {
        val ix = (min(right, other.right) - max(left, other.left)).coerceAtLeast(0f)
        val iy = (min(bottom, other.bottom) - max(top, other.top)).coerceAtLeast(0f)
        return ix * iy
    }
}

data class DrawingLayoutMetrics(
    val effectiveScale: Float,
    val padX: Float,
    val padTop: Float,
    val padBottom: Float,
    val availW: Float,
    val availH: Float,
    val labelTextSize: Float,
    val titleTextSize: Float,
    val subtitleTextSize: Float,
)

data class PlacedLabel(
    val cx: Float,
    val cy: Float,
    val box: Box2D,
    val movedFromAnchor: Boolean,
)

data class PieceViewportTransform(
    val pieceId: String,
    val maxStitches: Int,
    val maxWidthCm: Double,
    val maxHeightCm: Double,
    val originX: Float,
    val originBottomY: Float,
    val drawW: Float,
    val drawH: Float,
    val pxPerCm: Float,
    val handleY: Float,
    val effectiveScale: Float,
)

object PatternDrawingLayout {

    fun computeMetrics(
        boundsW: Float,
        boundsH: Float,
        textScale: Float,
    ): DrawingLayoutMetrics {
        val effectiveScale = (min(boundsW, boundsH) / 380f).coerceIn(0.62f, 1.25f) * textScale
        val padX = max(84f * effectiveScale, boundsW * 0.155f)
        val padTop = max(84f * effectiveScale, 76f)
        val padBottom = max(34f * effectiveScale, 30f)
        val availW = (boundsW - 2f * padX).coerceAtLeast(40f)
        val availH = (boundsH - padTop - padBottom).coerceAtLeast(40f)
        return DrawingLayoutMetrics(
            effectiveScale = effectiveScale,
            padX = padX,
            padTop = padTop,
            padBottom = padBottom,
            availW = availW,
            availH = availH,
            labelTextSize = 7.6f * effectiveScale,
            titleTextSize = 12.5f * effectiveScale,
            subtitleTextSize = 8.6f * effectiveScale,
        )
    }

    fun computePieceTransform(
        pieceId: String,
        maxStitches: Int,
        maxWidthCm: Double,
        maxHeightCm: Double,
        boundsLeft: Float,
        boundsTop: Float,
        boundsW: Float,
        boundsH: Float,
        textScale: Float,
        forcedPxPerCm: Float? = null,
    ): PieceViewportTransform {
        val m = computeMetrics(boundsW, boundsH, textScale)
        val pxPerCm = forcedPxPerCm ?: min(
            m.availW / maxWidthCm.toFloat().coerceAtLeast(1f),
            m.availH / maxHeightCm.toFloat().coerceAtLeast(1f),
        )
        val drawW = maxWidthCm.toFloat() * pxPerCm
        val drawH = maxHeightCm.toFloat() * pxPerCm
        val originX = boundsLeft + (boundsW - drawW) / 2f
        val originBottomY = boundsTop + m.padTop + (m.availH - drawH) / 2f + drawH
        val handleY = originBottomY - drawH * 0.72f
        return PieceViewportTransform(
            pieceId = pieceId,
            maxStitches = maxStitches,
            maxWidthCm = maxWidthCm,
            maxHeightCm = maxHeightCm,
            originX = originX,
            originBottomY = originBottomY,
            drawW = drawW,
            drawH = drawH,
            pxPerCm = pxPerCm,
            handleY = handleY,
            effectiveScale = m.effectiveScale,
        )
    }

    fun computeUniformPxPerCm(
        boundsW: Float,
        boundsH: Float,
        maxPieceW: Double,
        maxPieceH: Double,
        textScale: Float,
    ): Float {
        val m = computeMetrics(boundsW, boundsH, textScale)
        return min(
            m.availW / maxPieceW.toFloat().coerceAtLeast(1f),
            m.availH / maxPieceH.toFloat().coerceAtLeast(1f),
        )
    }

    fun placeLabel(
        anchorX: Float,
        anchorY: Float,
        boxW: Float,
        boxH: Float,
        preferredDx: Float,
        preferredDy: Float,
        clipBounds: Box2D,
        placed: MutableList<Box2D>,
        gap: Float = 2.5f,
    ): PlacedLabel {
        val halfW = boxW / 2f
        val halfH = boxH / 2f
        val minCx = clipBounds.left + halfW
        val maxCx = (clipBounds.right - halfW).coerceAtLeast(minCx)
        val minCy = clipBounds.top + halfH
        val maxCy = (clipBounds.bottom - halfH).coerceAtLeast(minCy)

        fun clampedBox(rawX: Float, rawY: Float): Triple<Float, Float, Box2D> {
            val cx = rawX.coerceIn(minCx, maxCx)
            val cy = rawY.coerceIn(minCy, maxCy)
            return Triple(
                cx,
                cy,
                Box2D(cx - halfW, cy - halfH, cx + halfW, cy + halfH),
            )
        }

        val stepX = (if (kotlin.math.abs(preferredDx) > 1f) kotlin.math.abs(preferredDx) else (boxW * 0.48f + gap)).coerceAtLeast(8f)
        val stepY = (if (kotlin.math.abs(preferredDy) > 1f) kotlin.math.abs(preferredDy) else (boxH + gap + 2f)).coerceAtLeast(8f)

        val candidates = ArrayList<Pair<Float, Float>>(48)
        candidates.add(anchorX to anchorY)

        if (kotlin.math.abs(preferredDx) > 0.5f || kotlin.math.abs(preferredDy) > 0.5f) {
            for (k in 1..6) {
                candidates.add((anchorX + preferredDx * k) to (anchorY + preferredDy * k))
            }
            for (k in 1..4) {
                candidates.add((anchorX - preferredDx * k) to (anchorY - preferredDy * k))
            }
        }

        for (k in 1..5) {
            candidates.add(anchorX to (anchorY - stepY * k))
            candidates.add(anchorX to (anchorY + stepY * k))
            candidates.add((anchorX - stepX * k) to anchorY)
            candidates.add((anchorX + stepX * k) to anchorY)
        }

        for (k in 1..4) {
            candidates.add((anchorX - stepX * k) to (anchorY - stepY * k))
            candidates.add((anchorX + stepX * k) to (anchorY - stepY * k))
            candidates.add((anchorX - stepX * k) to (anchorY + stepY * k))
            candidates.add((anchorX + stepX * k) to (anchorY + stepY * k))
        }

        var best: Triple<Float, Float, Box2D>? = null
        var bestScore = Float.MAX_VALUE

        for ((candX, candY) in candidates) {
            val triple = clampedBox(candX, candY)
            val box = triple.third
            if (placed.none { it.intersects(box, gap) }) {
                placed.add(box)
                val moved = hypot(triple.first - anchorX, triple.second - anchorY) > 6f
                return PlacedLabel(triple.first, triple.second, box, moved)
            }
            val overlap = placed.sumOf { it.overlapArea(box).toDouble() }.toFloat()
            val dist = hypot(triple.first - anchorX, triple.second - anchorY)
            val score = overlap * 1000f + dist
            if (score < bestScore) {
                bestScore = score
                best = triple
            }
        }

        val chosen = best ?: clampedBox(anchorX, anchorY)
        placed.add(chosen.third)
        val moved = hypot(chosen.first - anchorX, chosen.second - anchorY) > 6f
        return PlacedLabel(chosen.first, chosen.second, chosen.third, moved)
    }
}
