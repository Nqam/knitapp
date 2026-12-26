package com.nqam.knitapp.domain.model

enum class AnnotationOrientation {
    HORIZONTAL_BOTTOM,
    HORIZONTAL_TOP,
    VERTICAL_LEFT,
    VERTICAL_RIGHT,
    INTERNAL_HORIZONTAL,
    INTERNAL_VERTICAL,
}

enum class WarningSeverity {
    INFO,
    WARNING,
    ERROR,
}

enum class DrawingUnitMode(val titleRu: String) {
    BOTH("см + петли/ряды"),
    CM("Только см"),
    STITCHES_ROWS("Только петли и ряды"),
    MACHINE_NEEDLES("Иглы машины (Л—П)"),
}

data class Point2D(
    val xCm: Double,
    val yCm: Double,
    val xStitches: Int = 0,
    val yRows: Int = 0,
)

sealed interface HighlightOverlay {
    data class Segment(val start: Point2D, val end: Point2D, val label: String) : HighlightOverlay
    data class Polyline(val points: List<Point2D>, val label: String) : HighlightOverlay
    data class Band(val x1Cm: Double, val y1Cm: Double, val x2Cm: Double, val y2Cm: Double, val label: String) : HighlightOverlay
}

data class DimensionAnnotation(
    val start: Point2D,
    val end: Point2D,
    val labelCm: String,
    val labelStitchesOrRows: String,
    val labelNeedles: String? = null,
    val orientation: AnnotationOrientation,
    val offsetMm: Float = 14f,
    val prefix: String = "",
    val field: MeasurementField? = null,
)

data class ShapingStep(
    val startRow: Int,
    val endRow: Int,
    val everyNRows: Int,
    val repeatCount: Int,
    val stitchesPerAction: Int,
    val isIncrease: Boolean,
    val bothSides: Boolean,
    val handText: String,
    val machineText: String,
)

data class RowInstruction(
    val rowNumber: Int,
    val heightCm: Double,
    val widthCm: Double,
    val totalStitches: Int,
    val needleRange: String,
    val handAction: String,
    val machineAction: String,
    val isMilestone: Boolean = false,
)

data class ControlCheckpoint(
    val label: String,
    val heightCm: Double,
    val rowNumber: Int,
    val widthCm: Double,
    val stitches: Int,
    val needleRange: String,
)

data class FormulaEntry(
    val category: String,
    val title: String,
    val symbolicFormula: String,
    val substitutedFormula: String,
    val resultText: String,
    val note: String = "",
)

data class FitValidationWarning(
    val severity: WarningSeverity,
    val title: String,
    val message: String,
    val consequences: String = "",
    val recommendation: String = "",
    val affectedFields: List<MeasurementField> = emptyList(),
)

data class PiecePattern(
    val id: String,
    val title: String,
    val quantity: Int,
    val maxWidthCm: Double,
    val maxHeightCm: Double,
    val castOnStitches: Int,
    val maxStitches: Int,
    val totalRows: Int,
    val castOnNeedles: String,
    val contourPoints: List<Point2D>,
    val internalGuides: List<Pair<Point2D, Point2D>>,
    val annotations: List<DimensionAnnotation>,
    val shapingSteps: List<ShapingStep>,
    val rowTable: List<RowInstruction>,
    val checkpoints: List<ControlCheckpoint>,
    val summaryNotes: List<String>,
    val highlightTargets: Map<MeasurementField, List<HighlightOverlay>> = emptyMap(),
    val isSplitPart: Boolean = false,
    val parentPieceId: String = id,
    val partNumber: Int = 1,
    val totalParts: Int = 1,
    val seamAllowanceStitches: Int = 0,
)

data class CalculatedPattern(
    val project: SweaterProject,
    val pieces: List<PiecePattern>,
    val formulas: List<FormulaEntry>,
    val warnings: List<FitValidationWarning>,
    val estimatedTotalStitchesArea: Long,
    val armholePerimeterCm: Double? = null,
    val sleeveCapPerimeterCm: Double? = null,
    val hasMachineOversizedPiece: Boolean = false,
    val maxUnSplitWidthStitches: Int = 0,
    val effectiveMachineSplitColumn: Int? = null,
    val oversizedPieceTitles: List<String> = emptyList(),
    val basePieces: List<PiecePattern> = pieces,
)
