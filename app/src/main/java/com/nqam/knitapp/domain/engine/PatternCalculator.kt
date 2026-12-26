package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.engine.ShapingAlgorithms.distributeCurvedShaping
import com.nqam.knitapp.domain.engine.ShapingAlgorithms.distributeEvenShaping
import com.nqam.knitapp.domain.engine.ShapingAlgorithms.distributeShoulderSlope
import com.nqam.knitapp.domain.engine.ShapingAlgorithms.formatNeedleRange
import com.nqam.knitapp.domain.engine.ShapingAlgorithms.roundToEven
import com.nqam.knitapp.domain.engine.ShapingAlgorithms.roundToEvenRows
import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.BodyMeasurements
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.ControlCheckpoint
import com.nqam.knitapp.domain.model.DimensionAnnotation
import com.nqam.knitapp.domain.model.FitValidationWarning
import com.nqam.knitapp.domain.model.FormulaEntry
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.HighlightOverlay
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.domain.model.Point2D
import com.nqam.knitapp.domain.model.RowInstruction
import com.nqam.knitapp.domain.model.ShapingStep
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.domain.model.WarningSeverity
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object PatternCalculator {

    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun f2(v: Double): String = String.format(Locale.US, "%.2f", v)

    fun calculate(project: SweaterProject): CalculatedPattern {
        val m = sanitize(project.measurements)
        val pp = project.gauge.stitchesPerCm.coerceIn(0.4, 15.0)
        val pr = project.gauge.rowsPerCm.coerceIn(0.4, 20.0)
        val construction = project.construction
        val neckline = project.neckline

        val warnings = validateInputs(m, pp, pr, construction, neckline, project.gender, project.knittingMode).toMutableList()
        val formulas = mutableListOf<FormulaEntry>()

        // 1. Base body dimensions
        val bodyWidthCm = (m.chestCircumferenceCm + m.easeCm) / 2.0
        val bodyWidthSts = roundToEven(bodyWidthCm * pp, 20)
        val hemWidthCm = m.hemCircumferenceCm / 2.0
        val hemWidthSts = roundToEven(hemWidthCm * pp, 20)

        val rawTotalRows = roundToEvenRows(m.totalLengthCm * pr, 20)
        val hemRibRows = roundToEvenRows(m.hemRibHeightCm * pr, 2)
        val armholeRows = roundToEvenRows(m.armholeDepthCm * pr, 10)
        val shoulderSlopeRows = if (construction == ConstructionType.RAGLAN) 0 else roundToEvenRows(m.shoulderSlopeCm * pr, 4)
        val bodyToArmholeRows = max(4, rawTotalRows - armholeRows - shoulderSlopeRows)
        val totalRows = bodyToArmholeRows + armholeRows + shoulderSlopeRows

        val neckWidthCmEffective = if (neckline == NecklineType.BOAT) {
            max(m.neckWidthCm, bodyWidthCm * 0.48).coerceAtMost(bodyWidthCm * 0.72)
        } else {
            m.neckWidthCm.coerceAtMost(bodyWidthCm * 0.65)
        }
        val neckWidthSts = roundToEven(neckWidthCmEffective * pp, 8).coerceAtMost(bodyWidthSts - 8)

        val frontNeckDepthCmEffective = when (neckline) {
            NecklineType.BOAT -> min(m.frontNeckDepthCm, 5.0).coerceAtLeast(2.5)
            NecklineType.V_NECK -> max(m.frontNeckDepthCm, m.armholeDepthCm * 0.75)
            else -> m.frontNeckDepthCm
        }.coerceAtMost(m.totalLengthCm - m.hemRibHeightCm - 2.0)

        val frontNeckRows = roundToEvenRows(frontNeckDepthCmEffective * pr, 4)
        val backNeckRows = roundToEvenRows(m.backNeckDepthCm.coerceAtLeast(1.5) * pr, 4)

        // Formulas: Base
        formulas.add(
            FormulaEntry(
                category = "Базовые мерки и плотность",
                title = "Ширина полочки / спинки",
                symbolicFormula = "Ш_дет = (Ог + Пр_об) / 2 × Пп",
                substitutedFormula = "(${f1(m.chestCircumferenceCm)} + ${f1(m.easeCm)}) / 2 × ${f2(pp)}",
                resultText = "${f1(bodyWidthCm)} см = $bodyWidthSts п.",
                note = "Округлено до четного для симметрии",
            )
        )
        formulas.add(
            FormulaEntry(
                category = "Базовые мерки и плотность",
                title = "Набор по низу (резинка)",
                symbolicFormula = "П_низ = (Обхват_низа / 2) × Пп",
                substitutedFormula = "(${f1(m.hemCircumferenceCm)} / 2) × ${f2(pp)}",
                resultText = "${f1(hemWidthCm)} см = $hemWidthSts п.",
            )
        )
        formulas.add(
            FormulaEntry(
                category = "Базовые мерки и плотность",
                title = "Общая высота изделия",
                symbolicFormula = "Р_общ = Д_изд × Пр",
                substitutedFormula = "${f1(m.totalLengthCm)} × ${f2(pr)}",
                resultText = "${f1(m.totalLengthCm)} см = $totalRows р.",
                note = "Резинка низа: $hemRibRows р. (${f1(m.hemRibHeightCm)} см)",
            )
        )
        formulas.add(
            FormulaEntry(
                category = "Базовые мерки и плотность",
                title = "Высота до проймы, пройма и скос плеча",
                symbolicFormula = if (construction == ConstructionType.RAGLAN) {
                    "Р_до_пр = Р_общ - Р_реглана"
                } else {
                    "Р_до_пр = Р_общ - Р_проймы - Р_скоса"
                },
                substitutedFormula = if (construction == ConstructionType.RAGLAN) {
                    "$totalRows - $armholeRows"
                } else {
                    "$totalRows - $armholeRows - $shoulderSlopeRows"
                },
                resultText = "До проймы: $bodyToArmholeRows р., пройма: $armholeRows р." +
                    if (shoulderSlopeRows > 0) ", скос: $shoulderSlopeRows р." else "",
                note = "Глубина проймы считается строго до начала скоса плеча",
            )
        )

        // Construction-specific armhole/shoulder/raglan calculations
        val armholeIndentStsPerSide: Int
        val shoulderStsPerSide: Int
        val underarmBindOffSts: Int
        val raglanTopBodySts: Int

        when (construction) {
            ConstructionType.SET_IN -> {
                val baseNeckSts = roundToEven(m.neckWidthCm.coerceAtMost(bodyWidthCm * 0.65) * pp, 8)
                    .coerceAtMost(bodyWidthSts - 8)
                val boatExtraPerSide = if (neckline == NecklineType.BOAT) max(0, (neckWidthSts - baseNeckSts) / 2) else 0
                val maxShoulderAvailable = ((bodyWidthSts - neckWidthSts) / 2) - 3
                val desiredShoulderSts = max(4, (m.shoulderWidthCm * pp).roundToInt() - boatExtraPerSide)
                val clampedShoulder = min(maxShoulderAvailable.coerceAtLeast(4), desiredShoulderSts)
                armholeIndentStsPerSide = max(2, (bodyWidthSts - neckWidthSts - 2 * clampedShoulder) / 2)
                // Enforce exact conservation: 2*armholeIndent + 2*shoulder + neck == bodyWidthSts
                shoulderStsPerSide = max(4, (bodyWidthSts - neckWidthSts - 2 * armholeIndentStsPerSide) / 2)
                underarmBindOffSts = max(2, (armholeIndentStsPerSide * 0.42).roundToInt())
                raglanTopBodySts = neckWidthSts + 2 * shoulderStsPerSide
                formulas.add(
                    FormulaEntry(
                        category = "Пройма и плечо (Втачной рукав)",
                        title = "Глубина выемки проймы (с каждой стороны)",
                        symbolicFormula = "П_проймы = (Ш_дет - Ш_горл - 2 × Ш_плеча) / 2",
                        substitutedFormula = "($bodyWidthSts - $neckWidthSts - 2 × $shoulderStsPerSide) / 2",
                        resultText = "$armholeIndentStsPerSide п. (${f1(armholeIndentStsPerSide / pp)} см)",
                        note = "Подрез: $underarmBindOffSts п., далее плавное скругление",
                    )
                )
            }
            ConstructionType.DROP_SHOULDER -> {
                armholeIndentStsPerSide = 0
                underarmBindOffSts = 0
                shoulderStsPerSide = max(4, (bodyWidthSts - neckWidthSts) / 2)
                raglanTopBodySts = bodyWidthSts
                formulas.add(
                    FormulaEntry(
                        category = "Плечо (Спущенное плечо)",
                        title = "Ширина плеча",
                        symbolicFormula = "П_плеча = (Ш_дет - Ш_горл) / 2",
                        substitutedFormula = "($bodyWidthSts - $neckWidthSts) / 2",
                        resultText = "$shoulderStsPerSide п. (${f1(shoulderStsPerSide / pp)} см)",
                        note = "Прямой силуэт без выреза проймы",
                    )
                )
            }
            ConstructionType.RAGLAN -> {
                underarmBindOffSts = max(2, (bodyWidthSts * 0.05).roundToInt())
                // Top of body ends at neckWidthSts (+ small raglan seam allowance)
                raglanTopBodySts = neckWidthSts
                armholeIndentStsPerSide = max(4, (bodyWidthSts - raglanTopBodySts) / 2)
                shoulderStsPerSide = 0
                formulas.add(
                    FormulaEntry(
                        category = "Линия реглана",
                        title = "Убавки по линии реглана (с каждой стороны)",
                        symbolicFormula = "Уб_регл = (Ш_дет - Ш_горл) / 2 - Подрез",
                        substitutedFormula = "($bodyWidthSts - $raglanTopBodySts) / 2 - $underarmBindOffSts",
                        resultText = "${armholeIndentStsPerSide - underarmBindOffSts} п. за $armholeRows р.",
                        note = "Подрез у проймы: $underarmBindOffSts п. с каждой стороны",
                    )
                )
            }
        }

        formulas.add(
            FormulaEntry(
                category = "Горловина (${neckline.titleRu})",
                title = "Ширина и глубина горловины переда",
                symbolicFormula = "П_горл = Ш_горл × Пп; Р_горл = Гл_горл × Пр",
                substitutedFormula = "${f1(neckWidthCmEffective)} × ${f2(pp)}; ${f1(frontNeckDepthCmEffective)} × ${f2(pr)}",
                resultText = "$neckWidthSts п. в ширину, $frontNeckRows р. в глубину",
            )
        )

        // Build BACK piece
        val backPiece = buildBodyPiece(
            id = "back",
            title = "Спинка",
            isFront = false,
            m = m,
            pp = pp,
            pr = pr,
            construction = construction,
            neckline = neckline,
            hemWidthSts = hemWidthSts,
            bodyWidthSts = bodyWidthSts,
            totalRows = totalRows,
            hemRibRows = hemRibRows,
            bodyToArmholeRows = bodyToArmholeRows,
            armholeRows = armholeRows,
            armholeIndentStsPerSide = armholeIndentStsPerSide,
            underarmBindOffSts = underarmBindOffSts,
            shoulderStsPerSide = shoulderStsPerSide,
            shoulderSlopeRows = shoulderSlopeRows,
            neckWidthSts = neckWidthSts,
            neckDepthRows = backNeckRows,
        )

        // Build FRONT piece
        val frontPiece = buildBodyPiece(
            id = "front",
            title = "Перед",
            isFront = true,
            m = m,
            pp = pp,
            pr = pr,
            construction = construction,
            neckline = neckline,
            hemWidthSts = hemWidthSts,
            bodyWidthSts = bodyWidthSts,
            totalRows = totalRows,
            hemRibRows = hemRibRows,
            bodyToArmholeRows = bodyToArmholeRows,
            armholeRows = armholeRows,
            armholeIndentStsPerSide = armholeIndentStsPerSide,
            underarmBindOffSts = underarmBindOffSts,
            shoulderStsPerSide = shoulderStsPerSide,
            shoulderSlopeRows = shoulderSlopeRows,
            neckWidthSts = neckWidthSts,
            neckDepthRows = frontNeckRows,
        )

        // Build SLEEVE piece
        val sleevePiece = buildSleevePiece(
            m = m,
            pp = pp,
            pr = pr,
            construction = construction,
            underarmBindOffSts = underarmBindOffSts,
            armholeRows = armholeRows,
            formulas = formulas,
        )

        val pieces = mutableListOf(backPiece, frontPiece, sleevePiece)

        // Optional COLLAR piece for Turtleneck or neckband info
        if (neckline == NecklineType.TURTLENECK) {
            pieces.add(
                buildCollarPiece(
                    m = m,
                    pp = pp,
                    pr = pr,
                    neckWidthCm = neckWidthCmEffective,
                    frontNeckDepthCm = frontNeckDepthCmEffective,
                    backNeckDepthCm = m.backNeckDepthCm,
                    formulas = formulas,
                )
            )
        }

        // Fit comparison for Set-in Sleeve: exact polyline Armhole perimeter vs Sleeve Cap perimeter
        var armholePerimCm: Double? = null
        var capPerimCm: Double? = null
        if (construction == ConstructionType.SET_IN) {
            val underarmCm = underarmBindOffSts / pp
            val armholeIndentCm = armholeIndentStsPerSide / pp
            val armholeOnlyCm = (bodyToArmholeRows + armholeRows) / pr - (bodyToArmholeRows / pr)
            armholePerimCm = computeSetInArmholePolylineCm(
                underarmCm = underarmCm,
                armholeIndentCm = armholeIndentCm,
                armholeDepthCm = armholeOnlyCm,
            ) * 2.0
            capPerimCm = computeSleeveCapPolylineCm(
                upperWidthCm = sleevePiece.maxWidthCm,
                topWidthCm = sleevePiece.checkpoints.last().widthCm,
                capHeightCm = m.sleeveCapHeightCm,
            )
            val easeDiff = capPerimCm - armholePerimCm
            formulas.add(
                FormulaEntry(
                    category = "Контроль втачивания рукава",
                    title = "Посадка оката в пройму",
                    symbolicFormula = "Посадка = L_оката - L_проймы",
                    substitutedFormula = "${f1(capPerimCm)} - ${f1(armholePerimCm)}",
                    resultText = "${if (easeDiff >= 0) "+" else ""}${f1(easeDiff)} см (норма для трикотажа 0..+4.5 см)",
                )
            )
            if (easeDiff < -1.0) {
                warnings.add(
                    FitValidationWarning(
                        severity = WarningSeverity.WARNING,
                        title = "Малая посадка оката рукава",
                        message = "Длина оката (${f1(capPerimCm)} см) заметно меньше длины проймы (${f1(armholePerimCm)} см): посадка ${f1(easeDiff)} см при норме для трикотажа 0..+4.5 см.",
                        consequences = "При втачивании рукава может не хватить длины оката: пройма будет тянуть, образуются заломы в подмышке и на плече.",
                        recommendation = "Увеличьте обхват бицепса или свободу рукава на 2–3 см, либо высоту оката на 1–2 см.",
                        affectedFields = listOf(
                            MeasurementField.UPPER_ARM_WIDTH,
                            MeasurementField.SLEEVE_CAP_HEIGHT,
                            MeasurementField.ARMHOLE_DEPTH,
                        ),
                    )
                )
            } else if (easeDiff > 7.0) {
                warnings.add(
                    FitValidationWarning(
                        severity = WarningSeverity.WARNING,
                        title = "Избыточная посадка оката",
                        message = "Окат длиннее проймы на ${f1(easeDiff)} см (норма для трикотажа 0..+4.5 см) — возможны складки при втачивании.",
                        consequences = "Излишек полотна по окату не удастся равномерно припосадить: на головке рукава появятся грубые складки или «фонарик».",
                        recommendation = "Уменьшите свободу рукава или высоту оката на 1.5–3 см, либо увеличьте глубину проймы на 1–2 см.",
                        affectedFields = listOf(
                            MeasurementField.UPPER_ARM_WIDTH,
                            MeasurementField.SLEEVE_CAP_HEIGHT,
                            MeasurementField.ARMHOLE_DEPTH,
                        ),
                    )
                )
            }
        } else if (construction == ConstructionType.DROP_SHOULDER) {
            val armholeSpanCm = m.armholeDepthCm * 2.0
            val diff = sleevePiece.maxWidthCm - armholeSpanCm
            if (kotlin.math.abs(diff) > 6.5) {
                warnings.add(
                    FitValidationWarning(
                        severity = WarningSeverity.WARNING,
                        title = "Несовпадение ширины рукава и проймы",
                        message = "Ширина верха рукава (${f1(sleevePiece.maxWidthCm)} см) отличается от двойной глубины проймы (${f1(armholeSpanCm)} см) на ${f1(kotlin.math.abs(diff))} см.",
                        consequences = "При вшивании прямого рукава в открытую пройму детали не сойдутся по длине шва — край придется стягивать или оставлять лишний напуск.",
                        recommendation = "Для спущенного плеча рекомендуется глубина проймы ≈ ${f1(sleevePiece.maxWidthCm / 2.0)} см или корректировка свободы рукава.",
                        affectedFields = listOf(MeasurementField.UPPER_ARM_WIDTH, MeasurementField.ARMHOLE_DEPTH),
                    )
                )
            }
        }

        val basePieces = pieces.toList()
        val totalAreaStitches = basePieces.sumOf { p ->
            (p.maxStitches.toLong() * p.totalRows.toLong() * p.quantity)
        }

        val finalPieces = mutableListOf<PiecePattern>()
        var anySplit = false
        val splitSummaries = mutableListOf<String>()

        for (piece in basePieces) {
            val rawCuts = project.pieceSplitLines[piece.id].orEmpty()
            val effectiveCuts = if (rawCuts.isEmpty() &&
                project.pieceSplitLines.isEmpty() &&
                project.knittingMode == KnittingMode.MACHINE &&
                project.machineVerticalSplitColumn != null &&
                piece.maxStitches > PieceSplitter.MACHINE_MAX_NEEDLES
            ) {
                listOf(project.machineVerticalSplitColumn)
            } else {
                rawCuts
            }
            val sanitized = PieceSplitter.sanitizeCuts(effectiveCuts, piece.maxStitches)
            if (sanitized.isNotEmpty()) {
                anySplit = true
                val parts = PieceSplitter.splitPieceIntoParts(piece, sanitized, pp, pr)
                finalPieces.addAll(parts)
                val partsSummary = parts.joinToString(", ") { "Ч.${it.partNumber}: ${it.maxStitches} п." }
                splitSummaries.add("${piece.title} (${sanitized.joinToString(", ") { "$it п." }}) → $partsSummary")
            } else {
                finalPieces.add(piece)
            }
        }

        if (anySplit) {
            formulas.add(
                FormulaEntry(
                    category = "Разделение деталей на части",
                    title = "Вертикальные линии отсечения (+1 п. на шов с каждой стороны)",
                    symbolicFormula = "Ч_k = (X_k - X_{k-1}) + П_шва (по +1 п. на каждый край отсечения)",
                    substitutedFormula = splitSummaries.joinToString("; "),
                    resultText = "Всего деталей к печати/вязанию: ${finalPieces.size} (каждая часть на отдельном листе)",
                    note = "При сшивании по 1 кромочной/шовной петле уходит в шов с каждой стороны",
                )
            )
        }

        // Per-piece >200-stitch recommendation warnings
        for (piece in finalPieces) {
            if (piece.maxStitches > PieceSplitter.MACHINE_MAX_NEEDLES) {
                val field = if (piece.parentPieceId == "sleeve") {
                    MeasurementField.UPPER_ARM_WIDTH
                } else {
                    MeasurementField.CHEST_WIDTH
                }
                warnings.add(
                    FitValidationWarning(
                        severity = WarningSeverity.WARNING,
                        title = "Рекомендуется разделить: ${piece.title} (${piece.maxStitches} п.)",
                        message = "Ширина детали «${piece.title}» составляет ${piece.maxStitches} п., что превышает ${PieceSplitter.MACHINE_MAX_NEEDLES} петель.",
                        consequences = "Полотно шире ${PieceSplitter.MACHINE_MAX_NEEDLES} петель не помещается целиком на стандартную игольницу (${PieceSplitter.MACHINE_MAX_NEEDLES} игл) и неудобно для вязания одним полотном.",
                        recommendation = "Добавьте линию отсечения для «${piece.title}» на предпросмотре чертежа или в панели слева (к каждой отсечённой части автоматически добавится +1 п. на шов).",
                        affectedFields = listOf(field, MeasurementField.GAUGE),
                    )
                )
            }
        }

        val oversizedBase = basePieces.filter { it.maxStitches > PieceSplitter.MACHINE_MAX_NEEDLES }
        return CalculatedPattern(
            project = project,
            pieces = finalPieces,
            formulas = formulas,
            warnings = warnings,
            estimatedTotalStitchesArea = totalAreaStitches,
            armholePerimeterCm = armholePerimCm,
            sleeveCapPerimeterCm = capPerimCm,
            hasMachineOversizedPiece = oversizedBase.isNotEmpty(),
            maxUnSplitWidthStitches = oversizedBase.maxOfOrNull { it.maxStitches } ?: 0,
            effectiveMachineSplitColumn = null,
            oversizedPieceTitles = oversizedBase.map { it.title },
            basePieces = basePieces,
        )
    }

    private fun buildBodyPiece(
        id: String,
        title: String,
        isFront: Boolean,
        m: BodyMeasurements,
        pp: Double,
        pr: Double,
        construction: ConstructionType,
        neckline: NecklineType,
        hemWidthSts: Int,
        bodyWidthSts: Int,
        totalRows: Int,
        hemRibRows: Int,
        bodyToArmholeRows: Int,
        armholeRows: Int,
        armholeIndentStsPerSide: Int,
        underarmBindOffSts: Int,
        shoulderStsPerSide: Int,
        shoulderSlopeRows: Int,
        neckWidthSts: Int,
        neckDepthRows: Int,
    ): PiecePattern {
        val shapingSteps = mutableListOf<ShapingStep>()
        val checkpoints = mutableListOf<ControlCheckpoint>()
        val rowTable = mutableListOf<RowInstruction>()
        val guides = mutableListOf<Pair<Point2D, Point2D>>()

        val hemWidthCm = hemWidthSts / pp
        val bodyWidthCm = bodyWidthSts / pp
        val totalHeightCm = totalRows / pr
        val hemHeightCm = hemRibRows / pr
        val armholeStartCm = bodyToArmholeRows / pr
        val neckWidthCm = neckWidthSts / pp
        val neckDepthCm = neckDepthRows / pr
        val shoulderSlopeCm = shoulderSlopeRows / pr

        // Hem to body width transition
        val hemDiffOneSide = (bodyWidthSts - hemWidthSts) / 2
        if (hemDiffOneSide != 0) {
            val isInc = hemDiffOneSide > 0
            val word = if (isInc) "Прибавить" else "Убавить"
            shapingSteps.add(
                ShapingStep(
                    startRow = hemRibRows,
                    endRow = hemRibRows,
                    everyNRows = 1,
                    repeatCount = 1,
                    stitchesPerAction = kotlin.math.abs(hemDiffOneSide),
                    isIncrease = isInc,
                    bothSides = true,
                    handText = "После резинки ($hemRibRows-й р.) равномерно $word ${kotlin.math.abs(hemDiffOneSide) * 2} п. до $bodyWidthSts п.",
                    machineText = "После резинки ($hemRibRows-й р.) перенести/прибавить до ${formatNeedleRange(bodyWidthSts)}.",
                )
            )
        }

        // Waist shaping if enabled
        if (m.useWaistShaping && construction != ConstructionType.DROP_SHOULDER) {
            val waistSts = roundToEven((m.waistCircumferenceCm / 2.0) * pp, 20)
            val waistDiff = (bodyWidthSts - waistSts) / 2
            if (waistDiff >= 2) {
                val waistMidRow = hemRibRows + (bodyToArmholeRows - hemRibRows) / 2
                shapingSteps.addAll(
                    distributeEvenShaping(
                        totalStitchesOneSide = waistDiff,
                        totalRows = max(6, (waistMidRow - hemRibRows - 4)),
                        startRow = hemRibRows + 2,
                        isIncrease = false,
                        bothSides = true,
                    )
                )
                shapingSteps.addAll(
                    distributeEvenShaping(
                        totalStitchesOneSide = waistDiff,
                        totalRows = max(6, (bodyToArmholeRows - waistMidRow - 4)),
                        startRow = waistMidRow + 2,
                        isIncrease = true,
                        bothSides = true,
                    )
                )
            }
        }

        // Armhole / Raglan shaping
        val armholeEndRow = totalRows
        if (construction == ConstructionType.SET_IN && armholeIndentStsPerSide > 0) {
            val curveRows = max(6, (armholeRows * 0.42).roundToInt() / 2 * 2)
            shapingSteps.addAll(
                distributeCurvedShaping(
                    totalStitchesOneSide = armholeIndentStsPerSide,
                    totalRows = curveRows,
                    startRow = bodyToArmholeRows,
                    curveType = CurveProfile.ARMHOLE_CONCAVE,
                    startBindOffStitches = underarmBindOffSts,
                    bothSides = true,
                )
            )
        } else if (construction == ConstructionType.RAGLAN) {
            if (underarmBindOffSts > 0) {
                shapingSteps.add(
                    ShapingStep(
                        startRow = bodyToArmholeRows,
                        endRow = bodyToArmholeRows,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = underarmBindOffSts,
                        isIncrease = false,
                        bothSides = true,
                        handText = "Подрез реглана: закрыть $underarmBindOffSts п. с обеих сторон в $bodyToArmholeRows-м р.",
                        machineText = "Подрез реглана: закрыть $underarmBindOffSts п. с обеих сторон (р. $bodyToArmholeRows).",
                    )
                )
            }
            val raglanDecOneSide = max(1, armholeIndentStsPerSide - underarmBindOffSts)
            shapingSteps.addAll(
                distributeEvenShaping(
                    totalStitchesOneSide = raglanDecOneSide,
                    totalRows = max(4, armholeRows - 4),
                    startRow = bodyToArmholeRows + 2,
                    isIncrease = false,
                    bothSides = true,
                )
            )
        }

        // Neckline shaping
        val neckStartRow = (totalRows - neckDepthRows).coerceIn(hemRibRows + 2, totalRows - 2)
        val effectiveNeck = if (!isFront && neckline != NecklineType.BOAT) NecklineType.ROUND else neckline
        val sideNeckSts = neckWidthSts / 2

        when (effectiveNeck) {
            NecklineType.ROUND, NecklineType.TURTLENECK -> {
                val centerBo = roundToEven(neckWidthSts * 0.38, 4).coerceAtMost(neckWidthSts - 4)
                val eachSideSts = (neckWidthSts - centerBo) / 2
                shapingSteps.add(
                    ShapingStep(
                        startRow = neckStartRow,
                        endRow = neckStartRow,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = centerBo,
                        isIncrease = false,
                        bothSides = false,
                        handText = "Горловина: в $neckStartRow-м р. закрыть центральные $centerBo п., далее каждую сторону вязать отдельно.",
                        machineText = "Горловина: в $neckStartRow-м р. закрыть/вывести в ПНП центральные $centerBo игл, довязать половины раздельно.",
                    )
                )
                if (eachSideSts > 0) {
                    shapingSteps.addAll(
                        distributeCurvedShaping(
                            totalStitchesOneSide = eachSideSts,
                            totalRows = max(4, neckDepthRows - 2),
                            startRow = neckStartRow + 2,
                            curveType = CurveProfile.NECKLINE_ROUND,
                            startBindOffStitches = 0,
                            bothSides = false,
                        )
                    )
                }
            }
            NecklineType.V_NECK -> {
                val centerSplit = 2
                val eachSideSts = max(2, (neckWidthSts - centerSplit) / 2)
                shapingSteps.add(
                    ShapingStep(
                        startRow = neckStartRow,
                        endRow = neckStartRow,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = centerSplit,
                        isIncrease = false,
                        bothSides = false,
                        handText = "V-вырез: в $neckStartRow-м р. закрыть центральные $centerSplit п. (или разделить полотно пополам).",
                        machineText = "V-вырез: в $neckStartRow-м р. разделить полотно по центру (убрать $centerSplit п.), левую/правую части вязать отдельно.",
                    )
                )
                shapingSteps.addAll(
                    distributeEvenShaping(
                        totalStitchesOneSide = eachSideSts,
                        totalRows = max(4, neckDepthRows - 2),
                        startRow = neckStartRow + 2,
                        isIncrease = false,
                        bothSides = false,
                    )
                )
            }
            NecklineType.BOAT -> {
                val centerBo = roundToEven(neckWidthSts * 0.60, 6).coerceAtMost(neckWidthSts - 4)
                val eachSideSts = (neckWidthSts - centerBo) / 2
                shapingSteps.add(
                    ShapingStep(
                        startRow = neckStartRow,
                        endRow = neckStartRow,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = centerBo,
                        isIncrease = false,
                        bothSides = false,
                        handText = "Вырез лодочка: в $neckStartRow-м р. закрыть центральные $centerBo п.",
                        machineText = "Вырез лодочка: в $neckStartRow-м р. закрыть/вывести в ПНП центральные $centerBo п.",
                    )
                )
                if (eachSideSts > 0) {
                    shapingSteps.addAll(
                        distributeCurvedShaping(
                            totalStitchesOneSide = eachSideSts,
                            totalRows = max(2, neckDepthRows - 2),
                            startRow = neckStartRow + 2,
                            curveType = CurveProfile.NECKLINE_ROUND,
                            startBindOffStitches = 0,
                            bothSides = false,
                        )
                    )
                }
            }
            NecklineType.SQUARE -> {
                shapingSteps.add(
                    ShapingStep(
                        startRow = neckStartRow,
                        endRow = neckStartRow,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = neckWidthSts,
                        isIncrease = false,
                        bothSides = false,
                        handText = "Вырез каре: в $neckStartRow-м р. закрыть сразу центральные $neckWidthSts п., далее вязать левую и правую части прямо вверх $neckDepthRows р.",
                        machineText = "Вырез каре: в $neckStartRow-м р. закрыть $neckWidthSts центральных петель, плечи довязать прямо вверх $neckDepthRows р.",
                    )
                )
            }
        }

        // Shoulder slope
        if (construction != ConstructionType.RAGLAN && shoulderStsPerSide > 0) {
            val slopeStartRow = (totalRows - shoulderSlopeRows).coerceIn(bodyToArmholeRows + 2, totalRows - 2)
            shapingSteps.addAll(
                distributeShoulderSlope(
                    shoulderStitches = shoulderStsPerSide,
                    slopeRows = shoulderSlopeRows,
                    startRow = slopeStartRow,
                )
            )
        }

        // Build clean 2D contour (bottom-left origin: x in [0..maxWidth], y in [0..totalHeight])
        val maxWidthCm = max(bodyWidthCm, hemWidthCm)
        val halfBody = bodyWidthCm / 2.0
        val halfHem = hemWidthCm / 2.0
        val cx = maxWidthCm / 2.0
        val topHalfWidth = when (construction) {
            ConstructionType.SET_IN -> (bodyWidthSts - 2 * armholeIndentStsPerSide) / pp / 2.0
            ConstructionType.DROP_SHOULDER -> halfBody
            ConstructionType.RAGLAN -> (neckWidthCm / 2.0)
        }
        val armholeIndentCm = armholeIndentStsPerSide / pp
        val halfNeck = neckWidthCm / 2.0
        val shoulderOuterY = totalHeightCm - shoulderSlopeCm

        val contour = mutableListOf<Point2D>()
        // Bottom-left -> hem -> waist (if shaping) -> armhole -> shoulder -> neckline -> shoulder -> armhole -> waist -> hem
        contour.add(Point2D(cx - halfHem, 0.0))
        contour.add(Point2D(cx - halfHem, hemHeightCm))
        contour.add(Point2D(cx - halfBody, hemHeightCm))
        if (m.useWaistShaping && construction != ConstructionType.DROP_SHOULDER) {
            val waistHalfCm = (m.waistCircumferenceCm / 2.0) / 2.0
            val waistY = (hemHeightCm + armholeStartCm) / 2.0
            contour.add(Point2D(cx - waistHalfCm, waistY))
        }
        contour.add(Point2D(cx - halfBody, armholeStartCm))

        when (construction) {
            ConstructionType.SET_IN -> {
                val underarmCm = underarmBindOffSts / pp
                contour.add(Point2D(cx - halfBody + underarmCm, armholeStartCm))
                // Smooth concave armhole curve
                val steps = 6
                val curveHeight = (shoulderOuterY - armholeStartCm).coerceAtLeast(1.0) * 0.45
                for (i in 1..steps) {
                    val t = i.toDouble() / steps
                    val dx = (armholeIndentCm - underarmCm) * sin(t * PI / 2.0)
                    val dy = curveHeight * (1.0 - cos(t * PI / 2.0))
                    contour.add(Point2D(cx - halfBody + underarmCm + dx, armholeStartCm + dy))
                }
                contour.add(Point2D(cx - topHalfWidth, shoulderOuterY))
            }
            ConstructionType.DROP_SHOULDER -> {
                contour.add(Point2D(cx - halfBody, shoulderOuterY))
            }
            ConstructionType.RAGLAN -> {
                val underarmCm = underarmBindOffSts / pp
                contour.add(Point2D(cx - halfBody + underarmCm, armholeStartCm))
                contour.add(Point2D(cx - halfNeck, totalHeightCm))
            }
        }

        // Neckline left -> center -> right
        if (construction != ConstructionType.RAGLAN) {
            contour.add(Point2D(cx - halfNeck, totalHeightCm))
        }
        val neckStartY = neckStartRow / pr
        val actualNeckDepthCm = totalHeightCm - neckStartY
        when (effectiveNeck) {
            NecklineType.ROUND, NecklineType.TURTLENECK, NecklineType.BOAT -> {
                val steps = 8
                for (i in 1 until steps) {
                    val t = i.toDouble() / steps
                    val x = cx - halfNeck * cos(t * PI / 2.0)
                    val y = totalHeightCm - actualNeckDepthCm * sin(t * PI / 2.0)
                    contour.add(Point2D(x, y))
                }
                contour.add(Point2D(cx, neckStartY))
                for (i in 1 until steps) {
                    val t = i.toDouble() / steps
                    val x = cx + halfNeck * sin(t * PI / 2.0)
                    val y = totalHeightCm - actualNeckDepthCm * cos(t * PI / 2.0)
                    contour.add(Point2D(x, y))
                }
            }
            NecklineType.V_NECK -> {
                contour.add(Point2D(cx, neckStartY))
            }
            NecklineType.SQUARE -> {
                contour.add(Point2D(cx - halfNeck, neckStartY))
                contour.add(Point2D(cx + halfNeck, neckStartY))
            }
        }
        if (construction != ConstructionType.RAGLAN) {
            contour.add(Point2D(cx + halfNeck, totalHeightCm))
        }

        // Right side mirror
        when (construction) {
            ConstructionType.SET_IN -> {
                val underarmCm = underarmBindOffSts / pp
                contour.add(Point2D(cx + topHalfWidth, shoulderOuterY))
                val steps = 6
                val curveHeight = (shoulderOuterY - armholeStartCm).coerceAtLeast(1.0) * 0.45
                for (i in steps downTo 1) {
                    val t = i.toDouble() / steps
                    val dx = (armholeIndentCm - underarmCm) * sin(t * PI / 2.0)
                    val dy = curveHeight * (1.0 - cos(t * PI / 2.0))
                    contour.add(Point2D(cx + halfBody - underarmCm - dx, armholeStartCm + dy))
                }
                contour.add(Point2D(cx + halfBody - underarmCm, armholeStartCm))
            }
            ConstructionType.DROP_SHOULDER -> {
                contour.add(Point2D(cx + halfBody, shoulderOuterY))
            }
            ConstructionType.RAGLAN -> {
                val underarmCm = underarmBindOffSts / pp
                contour.add(Point2D(cx + halfNeck, totalHeightCm))
                contour.add(Point2D(cx + halfBody - underarmCm, armholeStartCm))
            }
        }

        contour.add(Point2D(cx + halfBody, armholeStartCm))
        if (m.useWaistShaping && construction != ConstructionType.DROP_SHOULDER) {
            val waistHalfCm = (m.waistCircumferenceCm / 2.0) / 2.0
            val waistY = (hemHeightCm + armholeStartCm) / 2.0
            contour.add(Point2D(cx + waistHalfCm, waistY))
        }
        contour.add(Point2D(cx + halfBody, hemHeightCm))
        contour.add(Point2D(cx + halfHem, hemHeightCm))
        contour.add(Point2D(cx + halfHem, 0.0))

        // Internal construction guides
        guides.add(Point2D(cx - halfHem, hemHeightCm) to Point2D(cx + halfHem, hemHeightCm))
        guides.add(Point2D(cx - halfBody, armholeStartCm) to Point2D(cx + halfBody, armholeStartCm))
        if (construction != ConstructionType.RAGLAN) {
            guides.add(Point2D(cx - topHalfWidth, shoulderOuterY) to Point2D(cx + topHalfWidth, shoulderOuterY))
        }

        // Complete ГОСТ/ЕСКД dimension annotations (inner breakdowns closer, totals further out)
        val armholeOnlyCm = shoulderOuterY - armholeStartCm
        val bodyBeforeArmholeCm = armholeStartCm - hemHeightCm
        val annotations = mutableListOf(
            // Bottom: Hem cast-on width
            DimensionAnnotation(
                start = Point2D(cx - halfHem, 0.0),
                end = Point2D(cx + halfHem, 0.0),
                labelCm = "${f1(hemWidthCm)} см",
                labelStitchesOrRows = "$hemWidthSts п.",
                labelNeedles = formatNeedleRange(hemWidthSts),
                orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                offsetMm = 14f,
                prefix = "Низ",
                field = MeasurementField.HEM_WIDTH,
            ),
            // Left inner chain: hem rib + rib-to-armhole
            DimensionAnnotation(
                start = Point2D(cx - halfBody, 0.0),
                end = Point2D(cx - halfBody, hemHeightCm),
                labelCm = "${f1(hemHeightCm)} см",
                labelStitchesOrRows = "$hemRibRows р.",
                orientation = AnnotationOrientation.VERTICAL_LEFT,
                offsetMm = 14f,
                prefix = "Рез.",
                field = MeasurementField.HEM_RIB_HEIGHT,
            ),
            DimensionAnnotation(
                start = Point2D(cx - halfBody, hemHeightCm),
                end = Point2D(cx - halfBody, armholeStartCm),
                labelCm = "${f1(bodyBeforeArmholeCm)} см",
                labelStitchesOrRows = "${bodyToArmholeRows - hemRibRows} р.",
                orientation = AnnotationOrientation.VERTICAL_LEFT,
                offsetMm = 14f,
                prefix = "Тело",
            ),
            // Left outer total: total length
            DimensionAnnotation(
                start = Point2D(cx - halfBody, 0.0),
                end = Point2D(cx - halfBody, totalHeightCm),
                labelCm = "${f1(totalHeightCm)} см",
                labelStitchesOrRows = "$totalRows р.",
                orientation = AnnotationOrientation.VERTICAL_LEFT,
                offsetMm = 32f,
                prefix = "Длина",
                field = MeasurementField.TOTAL_LENGTH,
            ),
            // Right inner chain: bottom-to-armhole + armhole depth (WITHOUT shoulder slope) + shoulder slope
            DimensionAnnotation(
                start = Point2D(cx + halfBody, 0.0),
                end = Point2D(cx + halfBody, armholeStartCm),
                labelCm = "${f1(armholeStartCm)} см",
                labelStitchesOrRows = "$bodyToArmholeRows р.",
                orientation = AnnotationOrientation.VERTICAL_RIGHT,
                offsetMm = 14f,
                prefix = "До пр.",
            ),
            DimensionAnnotation(
                start = Point2D(cx + halfBody, armholeStartCm),
                end = Point2D(
                    if (construction == ConstructionType.RAGLAN) cx + halfNeck else cx + topHalfWidth,
                    if (construction == ConstructionType.RAGLAN) totalHeightCm else shoulderOuterY,
                ),
                labelCm = "${f1(if (construction == ConstructionType.RAGLAN) totalHeightCm - armholeStartCm else armholeOnlyCm)} см",
                labelStitchesOrRows = "$armholeRows р.",
                orientation = AnnotationOrientation.VERTICAL_RIGHT,
                offsetMm = 14f,
                prefix = if (construction == ConstructionType.RAGLAN) "Регл." else "Пройма",
                field = MeasurementField.ARMHOLE_DEPTH,
            ),
            // Top inner: neckline width
            DimensionAnnotation(
                start = Point2D(cx - halfNeck, totalHeightCm),
                end = Point2D(cx + halfNeck, totalHeightCm),
                labelCm = "${f1(neckWidthCm)} см",
                labelStitchesOrRows = "$neckWidthSts п.",
                labelNeedles = formatNeedleRange(neckWidthSts),
                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                offsetMm = 13f,
                prefix = "Горл.",
                field = MeasurementField.NECK_WIDTH,
            ),
            // Internal chest width
            DimensionAnnotation(
                start = Point2D(cx - halfBody, (hemHeightCm + armholeStartCm) * 0.55),
                end = Point2D(cx + halfBody, (hemHeightCm + armholeStartCm) * 0.55),
                labelCm = "${f1(bodyWidthCm)} см",
                labelStitchesOrRows = "$bodyWidthSts п.",
                labelNeedles = formatNeedleRange(bodyWidthSts),
                orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                prefix = "Грудь",
                field = MeasurementField.CHEST_WIDTH,
            ),
            // Internal neckline depth
            DimensionAnnotation(
                start = Point2D(cx, neckStartY),
                end = Point2D(cx, totalHeightCm),
                labelCm = "${f1(actualNeckDepthCm)} см",
                labelStitchesOrRows = "$neckDepthRows р.",
                orientation = AnnotationOrientation.INTERNAL_VERTICAL,
                prefix = if (isFront) "Вырез" else "Росток",
                field = if (isFront) MeasurementField.FRONT_NECK_DEPTH else MeasurementField.BACK_NECK_DEPTH,
            ),
        )

        if (armholeIndentStsPerSide > 0 && armholeIndentCm > 0.35) {
            annotations.add(
                DimensionAnnotation(
                    start = Point2D(cx + topHalfWidth, if (construction == ConstructionType.RAGLAN) totalHeightCm else shoulderOuterY),
                    end = Point2D(cx + halfBody, armholeStartCm),
                    labelCm = "${f1(armholeIndentCm)} см",
                    labelStitchesOrRows = "$armholeIndentStsPerSide п.",
                    orientation = AnnotationOrientation.HORIZONTAL_TOP,
                    offsetMm = 29f,
                    prefix = if (construction == ConstructionType.RAGLAN) "Уб. регл." else "Выемка",
                )
            )
        }
        if (construction != ConstructionType.RAGLAN) {
            if (shoulderSlopeRows > 0) {
                annotations.add(
                    DimensionAnnotation(
                        start = Point2D(cx + topHalfWidth, shoulderOuterY),
                        end = Point2D(cx + halfNeck, totalHeightCm),
                        labelCm = "${f1(shoulderSlopeCm)} см",
                        labelStitchesOrRows = "$shoulderSlopeRows р.",
                        orientation = AnnotationOrientation.VERTICAL_RIGHT,
                        offsetMm = 14f,
                        prefix = "Скос",
                        field = MeasurementField.SHOULDER_SLOPE,
                    )
                )
            }
            val shoulderCm = shoulderStsPerSide / pp
            annotations.add(
                DimensionAnnotation(
                    start = Point2D(cx - topHalfWidth, totalHeightCm),
                    end = Point2D(cx - halfNeck, totalHeightCm),
                    labelCm = "${f1(shoulderCm)} см",
                    labelStitchesOrRows = "$shoulderStsPerSide п.",
                    orientation = AnnotationOrientation.HORIZONTAL_TOP,
                    offsetMm = 29f,
                    prefix = "Плечо",
                    field = MeasurementField.SHOULDER_WIDTH,
                )
            )
            val totalShouldersSts = neckWidthSts + 2 * shoulderStsPerSide
            annotations.add(
                DimensionAnnotation(
                    start = Point2D(cx - topHalfWidth, totalHeightCm),
                    end = Point2D(cx + topHalfWidth, totalHeightCm),
                    labelCm = "${f1(topHalfWidth * 2.0)} см",
                    labelStitchesOrRows = "$totalShouldersSts п.",
                    labelNeedles = formatNeedleRange(totalShouldersSts),
                    orientation = AnnotationOrientation.HORIZONTAL_TOP,
                    offsetMm = 45f,
                    prefix = "Плечи",
                )
            )
        }
        if (m.useWaistShaping && construction != ConstructionType.DROP_SHOULDER) {
            val waistHalfCm = (m.waistCircumferenceCm / 2.0) / 2.0
            val waistSts = roundToEven((m.waistCircumferenceCm / 2.0) * pp, 20)
            val waistY = (hemHeightCm + armholeStartCm) * 0.35
            annotations.add(
                DimensionAnnotation(
                    start = Point2D(cx - waistHalfCm, waistY),
                    end = Point2D(cx + waistHalfCm, waistY),
                    labelCm = "${f1(m.waistCircumferenceCm / 2.0)} см",
                    labelStitchesOrRows = "$waistSts п.",
                    orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                    prefix = "Талия",
                    field = MeasurementField.WAIST_WIDTH,
                )
            )
        }

        // Control checkpoints
        val topRemainingSts = if (construction == ConstructionType.RAGLAN) 0 else shoulderStsPerSide * 2
        val topRemainingWidthCm = topRemainingSts / pp
        checkpoints.add(ControlCheckpoint("Набор (низ)", 0.0, 1, hemWidthCm, hemWidthSts, formatNeedleRange(hemWidthSts)))
        checkpoints.add(ControlCheckpoint("Конец резинки", hemHeightCm, hemRibRows, bodyWidthCm, bodyWidthSts, formatNeedleRange(bodyWidthSts)))
        checkpoints.add(ControlCheckpoint("Начало проймы", armholeStartCm, bodyToArmholeRows, bodyWidthCm, bodyWidthSts, formatNeedleRange(bodyWidthSts)))
        checkpoints.add(ControlCheckpoint("Начало горловины", neckStartY, neckStartRow, topHalfWidth * 2.0, (topHalfWidth * 2.0 * pp).roundToInt(), formatNeedleRange((topHalfWidth * 2.0 * pp).roundToInt())))
        checkpoints.add(ControlCheckpoint("Верх плеча", totalHeightCm, totalRows, topRemainingWidthCm, topRemainingSts, if (topRemainingSts > 0) formatNeedleRange(topRemainingSts) else "Закрыто"))

        // Build chronological row table (every milestone + every 10 rows)
        val milestoneRows = sortedSetOf(1, hemRibRows, bodyToArmholeRows, neckStartRow, totalRows)
        for (step in shapingSteps) {
            milestoneRows.add(step.startRow.coerceIn(1, totalRows))
            milestoneRows.add(step.endRow.coerceIn(1, totalRows))
        }
        for (r in 10 until totalRows step 10) {
            milestoneRows.add(r)
        }

        for (r in milestoneRows) {
            val hCm = r / pr
            val sts = estimateBodyStitchesAtRow(
                row = r,
                hemRibRows = hemRibRows,
                hemWidthSts = hemWidthSts,
                bodyWidthSts = bodyWidthSts,
                waistSts = if (m.useWaistShaping && construction != ConstructionType.DROP_SHOULDER) {
                    roundToEven((m.waistCircumferenceCm / 2.0) * pp, 20)
                } else {
                    bodyWidthSts
                },
                bodyToArmholeRows = bodyToArmholeRows,
                armholeRows = armholeRows,
                armholeIndentStsPerSide = armholeIndentStsPerSide,
                construction = construction,
                neckStartRow = neckStartRow,
                neckWidthSts = neckWidthSts,
                totalRows = totalRows,
            )
            val stepsForRow = shapingSteps.filter { r in it.startRow..it.endRow && ((r - it.startRow) % it.everyNRows == 0) }
            val handAct = when {
                r == 1 -> "Набор $hemWidthSts п., вязать резинкой"
                r == hemRibRows -> "Конец резинки, переход на основной узор ($bodyWidthSts п.)"
                stepsForRow.isNotEmpty() -> stepsForRow.joinToString(" + ") { it.handText }
                r == totalRows -> "Закрыть оставшиеся петли / завершить деталь"
                else -> "Контроль полотна (прямое вязание)"
            }
            val machAct = when {
                r == 1 -> "Выставить ${formatNeedleRange(hemWidthSts)}, набрать, резинка"
                r == hemRibRows -> "Перейти на кулирную гладь (${formatNeedleRange(bodyWidthSts)})"
                stepsForRow.isNotEmpty() -> stepsForRow.joinToString(" + ") { it.machineText }
                r == totalRows -> "Сглаживающий ряд, закрыть петли"
                else -> "Контроль счетчика рядов"
            }
            rowTable.add(
                RowInstruction(
                    rowNumber = r,
                    heightCm = hCm,
                    widthCm = sts / pp,
                    totalStitches = sts,
                    needleRange = formatNeedleRange(sts),
                    handAction = handAct,
                    machineAction = machAct,
                    isMilestone = stepsForRow.isNotEmpty() || r == 1 || r == hemRibRows || r == bodyToArmholeRows || r == neckStartRow || r == totalRows,
                )
            )
        }

        val notes = buildList {
            add("Конструкция: ${construction.titleRu}, вырез: ${effectiveNeck.titleRu}")
            add("Набор: $hemWidthSts п. (${formatNeedleRange(hemWidthSts)})")
            if (shoulderStsPerSide > 0) {
                add("Плечо: $shoulderStsPerSide п. (${f1(shoulderStsPerSide / pp)} см), скос $shoulderSlopeRows р.")
            }
            add("Горловина: $neckWidthSts п. (${f1(neckWidthCm)} см), глубина $neckDepthRows р. (${f1(neckDepthCm)} см)")
        }

        val highlights = mutableMapOf<MeasurementField, List<HighlightOverlay>>()
        highlights[MeasurementField.CHEST_WIDTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx - halfBody, armholeStartCm),
                Point2D(cx + halfBody, armholeStartCm),
                "${f1(bodyWidthCm)} см ($bodyWidthSts п.)",
            )
        )
        highlights[MeasurementField.HEM_WIDTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx - halfHem, 0.0),
                Point2D(cx + halfHem, 0.0),
                "${f1(hemWidthCm)} см ($hemWidthSts п.)",
            )
        )
        if (m.useWaistShaping) {
            val waistHalfCm = (m.waistCircumferenceCm / 2.0) / 2.0
            val waistY = (hemHeightCm + armholeStartCm) / 2.0
            highlights[MeasurementField.WAIST_WIDTH] = listOf(
                HighlightOverlay.Segment(
                    Point2D(cx - waistHalfCm, waistY),
                    Point2D(cx + waistHalfCm, waistY),
                    "${f1(m.waistCircumferenceCm / 2.0)} см",
                )
            )
        }
        highlights[MeasurementField.TOTAL_LENGTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx, 0.0),
                Point2D(cx, totalHeightCm),
                "${f1(totalHeightCm)} см ($totalRows р.)",
            )
        )
        highlights[MeasurementField.HEM_RIB_HEIGHT] = listOf(
            HighlightOverlay.Band(
                cx - halfHem,
                0.0,
                cx + halfHem,
                hemHeightCm,
                "Резинка ${f1(hemHeightCm)} см ($hemRibRows р.)",
            )
        )
        val armholeEndHighlightY = if (construction == ConstructionType.RAGLAN) totalHeightCm else shoulderOuterY
        highlights[MeasurementField.ARMHOLE_DEPTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx + halfBody, armholeStartCm),
                Point2D(cx + halfBody, armholeEndHighlightY),
                "Пройма ${f1(armholeEndHighlightY - armholeStartCm)} см ($armholeRows р.)",
            )
        )
        if (construction != ConstructionType.RAGLAN) {
            highlights[MeasurementField.SHOULDER_WIDTH] = listOf(
                HighlightOverlay.Segment(
                    Point2D(cx - topHalfWidth, shoulderOuterY),
                    Point2D(cx - halfNeck, totalHeightCm),
                    "${f1(shoulderStsPerSide / pp)} см ($shoulderStsPerSide п.)",
                ),
                HighlightOverlay.Segment(
                    Point2D(cx + halfNeck, totalHeightCm),
                    Point2D(cx + topHalfWidth, shoulderOuterY),
                    "${f1(shoulderStsPerSide / pp)} см",
                ),
            )
            highlights[MeasurementField.SHOULDER_SLOPE] = listOf(
                HighlightOverlay.Band(
                    cx - topHalfWidth,
                    shoulderOuterY,
                    cx - halfNeck,
                    totalHeightCm,
                    "Скос ${f1(shoulderSlopeCm)} см ($shoulderSlopeRows р.)",
                ),
                HighlightOverlay.Band(
                    cx + halfNeck,
                    shoulderOuterY,
                    cx + topHalfWidth,
                    totalHeightCm,
                    "${f1(shoulderSlopeCm)} см",
                ),
            )
        }
        highlights[MeasurementField.NECK_WIDTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx - halfNeck, totalHeightCm),
                Point2D(cx + halfNeck, totalHeightCm),
                "${f1(neckWidthCm)} см ($neckWidthSts п.)",
            )
        )
        val depthField = if (isFront) MeasurementField.FRONT_NECK_DEPTH else MeasurementField.BACK_NECK_DEPTH
        highlights[depthField] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx, totalHeightCm),
                Point2D(cx, neckStartY),
                "${f1(actualNeckDepthCm)} см ($neckDepthRows р.)",
            )
        )

        return PiecePattern(
            id = id,
            title = title,
            quantity = 1,
            maxWidthCm = maxWidthCm,
            maxHeightCm = totalHeightCm,
            castOnStitches = hemWidthSts,
            maxStitches = max(bodyWidthSts, hemWidthSts),
            totalRows = totalRows,
            castOnNeedles = formatNeedleRange(hemWidthSts),
            contourPoints = contour,
            internalGuides = guides,
            annotations = annotations,
            shapingSteps = shapingSteps,
            rowTable = rowTable,
            checkpoints = checkpoints,
            summaryNotes = notes,
            highlightTargets = highlights,
        )
    }

    private fun buildSleevePiece(
        m: BodyMeasurements,
        pp: Double,
        pr: Double,
        construction: ConstructionType,
        underarmBindOffSts: Int,
        armholeRows: Int,
        formulas: MutableList<FormulaEntry>,
    ): PiecePattern {
        val cuffSts = roundToEven(m.wristCircumferenceCm * pp, 16)
        val upperArmWithEaseCm = (m.upperArmCircumferenceCm + m.sleeveEaseCm).coerceAtLeast(m.wristCircumferenceCm + 2.0)
        val upperArmSts = roundToEven(upperArmWithEaseCm * pp, cuffSts + 4)
        val cuffRows = roundToEvenRows(m.cuffRibHeightCm * pr, 2)
        val totalSleeveRows = roundToEvenRows(m.sleeveLengthCm * pr, 20)

        formulas.add(
            FormulaEntry(
                category = "Рукав",
                title = "Ширина рукава вверху (свобода облегания)",
                symbolicFormula = "Ш_рукава = (Обхват_бицепса + Свобода_рукава) × Пп",
                substitutedFormula = "(${f1(m.upperArmCircumferenceCm)} + ${f1(m.sleeveEaseCm)}) × ${f2(pp)}",
                resultText = "${f1(upperArmWithEaseCm)} см = $upperArmSts п.",
                note = "Свобода рукава: ${if (m.sleeveEaseCm >= 0) "+" else ""}${f1(m.sleeveEaseCm)} см",
            )
        )

        val capRows = when (construction) {
            ConstructionType.SET_IN -> roundToEvenRows(m.sleeveCapHeightCm * pr, 8).coerceAtMost(totalSleeveRows - cuffRows - 4)
            ConstructionType.DROP_SHOULDER -> 0
            ConstructionType.RAGLAN -> armholeRows
        }
        val taperRows = max(4, totalSleeveRows - cuffRows - capRows)

        val shapingSteps = mutableListOf<ShapingStep>()
        val increasePerSide = (upperArmSts - cuffSts) / 2
        if (increasePerSide > 0) {
            shapingSteps.addAll(
                distributeEvenShaping(
                    totalStitchesOneSide = increasePerSide,
                    totalRows = taperRows,
                    startRow = cuffRows + 2,
                    isIncrease = true,
                    bothSides = true,
                )
            )
        }

        formulas.add(
            FormulaEntry(
                category = "Рукав",
                title = "Расширение рукава (скосы)",
                symbolicFormula = "Приб_сторона = (П_верх - П_манж) / 2 за Р_скоса",
                substitutedFormula = "($upperArmSts - $cuffSts) / 2 за $taperRows р.",
                resultText = "+$increasePerSide п. с каждой стороны",
            )
        )

        val capStartRow = cuffRows + taperRows
        val topBindOffSts = when (construction) {
            ConstructionType.SET_IN -> roundToEven(upperArmSts * 0.22, 6)
            ConstructionType.DROP_SHOULDER -> upperArmSts
            ConstructionType.RAGLAN -> roundToEven(upperArmSts * 0.20, 4)
        }

        when (construction) {
            ConstructionType.SET_IN -> {
                val capDecPerSide = max(2, (upperArmSts - topBindOffSts) / 2)
                val z1Rows = max(4, (capRows * 0.30).roundToInt() / 2 * 2)
                val z2Rows = max(4, (capRows * 0.45).roundToInt() / 2 * 2)
                val z3Rows = max(2, capRows - z1Rows - z2Rows)

                val z1Sts = max(2, (capDecPerSide * 0.38).roundToInt())
                val z3Sts = max(2, (capDecPerSide * 0.28).roundToInt())
                val z2Sts = max(1, capDecPerSide - z1Sts - z3Sts)

                shapingSteps.addAll(
                    distributeCurvedShaping(
                        totalStitchesOneSide = z1Sts,
                        totalRows = z1Rows,
                        startRow = capStartRow,
                        curveType = CurveProfile.SLEEVE_CAP_BOTTOM,
                        startBindOffStitches = min(underarmBindOffSts, z1Sts),
                        bothSides = true,
                    )
                )
                shapingSteps.addAll(
                    distributeEvenShaping(
                        totalStitchesOneSide = z2Sts,
                        totalRows = z2Rows,
                        startRow = capStartRow + z1Rows,
                        isIncrease = false,
                        bothSides = true,
                    )
                )
                shapingSteps.addAll(
                    distributeCurvedShaping(
                        totalStitchesOneSide = z3Sts,
                        totalRows = z3Rows,
                        startRow = capStartRow + z1Rows + z2Rows,
                        curveType = CurveProfile.SLEEVE_CAP_TOP,
                        startBindOffStitches = 0,
                        bothSides = true,
                    )
                )
                shapingSteps.add(
                    ShapingStep(
                        startRow = totalSleeveRows,
                        endRow = totalSleeveRows,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = topBindOffSts,
                        isIncrease = false,
                        bothSides = false,
                        handText = "Закрыть оставшиеся $topBindOffSts п. вершины оката в $totalSleeveRows-м р.",
                        machineText = "Сглаживающий ряд (если ЧВ), закрыть $topBindOffSts п. вершины оката в $totalSleeveRows-м р.",
                    )
                )
            }
            ConstructionType.DROP_SHOULDER -> {
                shapingSteps.add(
                    ShapingStep(
                        startRow = totalSleeveRows,
                        endRow = totalSleeveRows,
                        everyNRows = 1,
                        repeatCount = 1,
                        stitchesPerAction = upperArmSts,
                        isIncrease = false,
                        bothSides = false,
                        handText = "Прямой верх рукава: закрыть все $upperArmSts п. в $totalSleeveRows-м р.",
                        machineText = "Закрыть все $upperArmSts п. (${formatNeedleRange(upperArmSts)}) в $totalSleeveRows-м р.",
                    )
                )
            }
            ConstructionType.RAGLAN -> {
                if (underarmBindOffSts > 0) {
                    shapingSteps.add(
                        ShapingStep(
                            startRow = capStartRow,
                            endRow = capStartRow,
                            everyNRows = 1,
                            repeatCount = 1,
                            stitchesPerAction = underarmBindOffSts,
                            isIncrease = false,
                            bothSides = true,
                            handText = "Подрез рукава: закрыть $underarmBindOffSts п. с обеих сторон в $capStartRow-м р.",
                            machineText = "Подрез рукава: закрыть $underarmBindOffSts п. с обеих сторон (р. $capStartRow).",
                        )
                    )
                }
                val raglanDec = max(2, (upperArmSts - topBindOffSts) / 2 - underarmBindOffSts)
                shapingSteps.addAll(
                    distributeEvenShaping(
                        totalStitchesOneSide = raglanDec,
                        totalRows = max(4, capRows - 2),
                        startRow = capStartRow + 2,
                        isIncrease = false,
                        bothSides = true,
                    )
                )
            }
        }

        val cuffWidthCm = cuffSts / pp
        val upperWidthCm = upperArmSts / pp
        val topWidthCm = topBindOffSts / pp
        val totalHeightCm = totalSleeveRows / pr
        val cuffHeightCm = cuffRows / pr
        val capStartHeightCm = capStartRow / pr

        val cx = upperWidthCm / 2.0
        val halfCuff = cuffWidthCm / 2.0
        val halfUpper = upperWidthCm / 2.0
        val halfTop = topWidthCm / 2.0

        val contour = mutableListOf<Point2D>()
        contour.add(Point2D(cx - halfCuff, 0.0))
        contour.add(Point2D(cx - halfCuff, cuffHeightCm))
        contour.add(Point2D(cx - halfUpper, capStartHeightCm))

        when (construction) {
            ConstructionType.SET_IN -> {
                val capH = totalHeightCm - capStartHeightCm
                val steps = 8
                for (i in 1..steps) {
                    val t = i.toDouble() / steps
                    // Classic S-curve for set-in sleeve cap
                    val x = (cx - halfUpper) + (halfUpper - halfTop) * (0.5 - 0.5 * cos(t * PI))
                    val y = capStartHeightCm + capH * t
                    contour.add(Point2D(x, y))
                }
                contour.add(Point2D(cx + halfTop, totalHeightCm))
                for (i in steps downTo 1) {
                    val t = i.toDouble() / steps
                    val x = (cx + halfUpper) - (halfUpper - halfTop) * (0.5 - 0.5 * cos(t * PI))
                    val y = capStartHeightCm + capH * t
                    contour.add(Point2D(x, y))
                }
            }
            ConstructionType.DROP_SHOULDER -> {
                contour.add(Point2D(cx - halfUpper, totalHeightCm))
                contour.add(Point2D(cx + halfUpper, totalHeightCm))
            }
            ConstructionType.RAGLAN -> {
                val underarmCm = underarmBindOffSts / pp
                contour.add(Point2D(cx - halfUpper + underarmCm, capStartHeightCm))
                contour.add(Point2D(cx - halfTop, totalHeightCm))
                contour.add(Point2D(cx + halfTop, totalHeightCm))
                contour.add(Point2D(cx + halfUpper - underarmCm, capStartHeightCm))
            }
        }

        contour.add(Point2D(cx + halfUpper, capStartHeightCm))
        contour.add(Point2D(cx + halfCuff, cuffHeightCm))
        contour.add(Point2D(cx + halfCuff, 0.0))

        val guides = mutableListOf(
            Point2D(cx - halfCuff, cuffHeightCm) to Point2D(cx + halfCuff, cuffHeightCm),
        )
        if (capRows > 0) {
            guides.add(Point2D(cx - halfUpper, capStartHeightCm) to Point2D(cx + halfUpper, capStartHeightCm))
        }

        val taperHeightCm = capStartHeightCm - cuffHeightCm
        val capHeightCm = totalHeightCm - capStartHeightCm
        val annotations = mutableListOf(
            DimensionAnnotation(
                start = Point2D(cx - halfCuff, 0.0),
                end = Point2D(cx + halfCuff, 0.0),
                labelCm = "${f1(cuffWidthCm)} см",
                labelStitchesOrRows = "$cuffSts п.",
                labelNeedles = formatNeedleRange(cuffSts),
                orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                offsetMm = 14f,
                prefix = "Манж.",
                field = MeasurementField.WRIST_WIDTH,
            ),
            DimensionAnnotation(
                start = Point2D(cx - halfTop, totalHeightCm),
                end = Point2D(cx + halfTop, totalHeightCm),
                labelCm = "${f1(topWidthCm)} см",
                labelStitchesOrRows = "$topBindOffSts п.",
                labelNeedles = formatNeedleRange(topBindOffSts),
                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                offsetMm = 14f,
                prefix = if (construction == ConstructionType.DROP_SHOULDER) "Верх" else "Окат",
            ),
            DimensionAnnotation(
                start = Point2D(cx - halfUpper, capStartHeightCm),
                end = Point2D(cx + halfUpper, capStartHeightCm),
                labelCm = "${f1(upperWidthCm)} см",
                labelStitchesOrRows = "$upperArmSts п.",
                labelNeedles = formatNeedleRange(upperArmSts),
                orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                prefix = "Бицепс",
                field = MeasurementField.UPPER_ARM_WIDTH,
            ),
            DimensionAnnotation(
                start = Point2D(cx - halfUpper, 0.0),
                end = Point2D(cx - halfUpper, totalHeightCm),
                labelCm = "${f1(totalHeightCm)} см",
                labelStitchesOrRows = "$totalSleeveRows р.",
                orientation = AnnotationOrientation.VERTICAL_LEFT,
                offsetMm = 18f,
                prefix = "Длина",
                field = MeasurementField.SLEEVE_LENGTH,
            ),
            DimensionAnnotation(
                start = Point2D(cx + halfUpper, 0.0),
                end = Point2D(cx + halfUpper, cuffHeightCm),
                labelCm = "${f1(cuffHeightCm)} см",
                labelStitchesOrRows = "$cuffRows р.",
                orientation = AnnotationOrientation.VERTICAL_RIGHT,
                offsetMm = 14f,
                prefix = "Манж.",
                field = MeasurementField.CUFF_RIB_HEIGHT,
            ),
            DimensionAnnotation(
                start = Point2D(cx + halfUpper, cuffHeightCm),
                end = Point2D(cx + halfUpper, capStartHeightCm),
                labelCm = "${f1(taperHeightCm)} см",
                labelStitchesOrRows = "$taperRows р.",
                orientation = AnnotationOrientation.VERTICAL_RIGHT,
                offsetMm = 14f,
                prefix = "Скос",
            ),
        )
        if (capRows > 0) {
            annotations.add(
                DimensionAnnotation(
                    start = Point2D(cx + halfUpper, capStartHeightCm),
                    end = Point2D(cx + halfUpper, totalHeightCm),
                    labelCm = "${f1(capHeightCm)} см",
                    labelStitchesOrRows = "$capRows р.",
                    orientation = AnnotationOrientation.VERTICAL_RIGHT,
                    offsetMm = 14f,
                    prefix = if (construction == ConstructionType.RAGLAN) "Регл." else "Окат",
                    field = MeasurementField.SLEEVE_CAP_HEIGHT,
                )
            )
        }

        val checkpoints = listOf(
            ControlCheckpoint("Набор (манжета)", 0.0, 1, cuffWidthCm, cuffSts, formatNeedleRange(cuffSts)),
            ControlCheckpoint("Конец манжеты", cuffHeightCm, cuffRows, cuffWidthCm, cuffSts, formatNeedleRange(cuffSts)),
            ControlCheckpoint("Верх скоса / начало оката", capStartHeightCm, capStartRow, upperWidthCm, upperArmSts, formatNeedleRange(upperArmSts)),
            ControlCheckpoint("Вершина рукава", totalHeightCm, totalSleeveRows, topWidthCm, topBindOffSts, formatNeedleRange(topBindOffSts)),
        )

        val milestoneRows = sortedSetOf(1, cuffRows, capStartRow, totalSleeveRows)
        for (step in shapingSteps) {
            milestoneRows.add(step.startRow.coerceIn(1, totalSleeveRows))
            milestoneRows.add(step.endRow.coerceIn(1, totalSleeveRows))
        }
        for (r in 10 until totalSleeveRows step 10) milestoneRows.add(r)

        val rowTable = milestoneRows.map { r ->
            val sts = when {
                r <= cuffRows -> cuffSts
                r <= capStartRow -> {
                    val t = (r - cuffRows).toDouble() / max(1, capStartRow - cuffRows)
                    roundToEven(cuffSts + (upperArmSts - cuffSts) * t, cuffSts)
                }
                else -> {
                    val t = (r - capStartRow).toDouble() / max(1, totalSleeveRows - capStartRow)
                    roundToEven(upperArmSts - (upperArmSts - topBindOffSts) * t, topBindOffSts)
                }
            }
            val stepsForRow = shapingSteps.filter { r in it.startRow..it.endRow && ((r - it.startRow) % it.everyNRows == 0) }
            RowInstruction(
                rowNumber = r,
                heightCm = r / pr,
                widthCm = sts / pp,
                totalStitches = sts,
                needleRange = formatNeedleRange(sts),
                handAction = if (stepsForRow.isNotEmpty()) stepsForRow.joinToString(" + ") { it.handText } else if (r == 1) "Набор $cuffSts п., манжета" else "Прямое вязание / контроль",
                machineAction = if (stepsForRow.isNotEmpty()) stepsForRow.joinToString(" + ") { it.machineText } else if (r == 1) "Набрать ${formatNeedleRange(cuffSts)}, манжета" else "Контроль счетчика",
                isMilestone = stepsForRow.isNotEmpty() || r == 1 || r == cuffRows || r == capStartRow || r == totalSleeveRows,
            )
        }

        val sleeveHighlights = mutableMapOf<MeasurementField, List<HighlightOverlay>>()
        sleeveHighlights[MeasurementField.SLEEVE_LENGTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx, 0.0),
                Point2D(cx, totalHeightCm),
                "${f1(totalHeightCm)} см ($totalSleeveRows р.)",
            )
        )
        sleeveHighlights[MeasurementField.CUFF_RIB_HEIGHT] = listOf(
            HighlightOverlay.Band(
                cx - halfCuff,
                0.0,
                cx + halfCuff,
                cuffHeightCm,
                "Манжета ${f1(cuffHeightCm)} см ($cuffRows р.)",
            )
        )
        sleeveHighlights[MeasurementField.WRIST_WIDTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx - halfCuff, 0.0),
                Point2D(cx + halfCuff, 0.0),
                "${f1(cuffWidthCm)} см ($cuffSts п.)",
            )
        )
        sleeveHighlights[MeasurementField.UPPER_ARM_WIDTH] = listOf(
            HighlightOverlay.Segment(
                Point2D(cx - halfUpper, capStartHeightCm),
                Point2D(cx + halfUpper, capStartHeightCm),
                "${f1(upperWidthCm)} см ($upperArmSts п.)",
            )
        )
        if (capRows > 0) {
            sleeveHighlights[MeasurementField.SLEEVE_CAP_HEIGHT] = listOf(
                HighlightOverlay.Segment(
                    Point2D(cx, capStartHeightCm),
                    Point2D(cx, totalHeightCm),
                    "Окат ${f1(totalHeightCm - capStartHeightCm)} см ($capRows р.)",
                )
            )
        }

        return PiecePattern(
            id = "sleeve",
            title = "Рукав",
            quantity = 2,
            maxWidthCm = upperWidthCm,
            maxHeightCm = totalHeightCm,
            castOnStitches = cuffSts,
            maxStitches = upperArmSts,
            totalRows = totalSleeveRows,
            castOnNeedles = formatNeedleRange(cuffSts),
            contourPoints = contour,
            internalGuides = guides,
            annotations = annotations,
            shapingSteps = shapingSteps,
            rowTable = rowTable,
            checkpoints = checkpoints,
            summaryNotes = listOf(
                "Связать 2 симметричные детали",
                "Набор манжеты: $cuffSts п. (${formatNeedleRange(cuffSts)})",
                "Макс. ширина вверху: $upperArmSts п. (${f1(upperWidthCm)} см, бицепс + свобода ${f1(m.sleeveEaseCm)} см)",
                if (capRows > 0) "Высота оката/реглана: $capRows р. (${f1(capRows / pr)} см)" else "Прямой верх без оката",
            ),
            highlightTargets = sleeveHighlights,
        )
    }

    private fun buildCollarPiece(
        m: BodyMeasurements,
        pp: Double,
        pr: Double,
        neckWidthCm: Double,
        frontNeckDepthCm: Double,
        backNeckDepthCm: Double,
        formulas: MutableList<FormulaEntry>,
    ): PiecePattern {
        val neckPerimeterCm = 2.0 * neckWidthCm + 1.5 * (frontNeckDepthCm + backNeckDepthCm)
        val collarSts = roundToEven(neckPerimeterCm * pp * 0.92, 24)
        val collarRows = roundToEvenRows(m.collarHeightCm * pr, 8)
        val widthCm = collarSts / pp
        val heightCm = collarRows / pr

        formulas.add(
            FormulaEntry(
                category = "Воротник-стойка / Гольф",
                title = "Петли для воротника",
                symbolicFormula = "П_вор = L_горл × Пп × 0.92",
                substitutedFormula = "${f1(neckPerimeterCm)} × ${f2(pp)} × 0.92",
                resultText = "$collarSts п. × $collarRows р. (${f1(heightCm)} см)",
                note = "Коэффициент 0.92 для плотного прилегания резинки",
            )
        )

        val contour = listOf(
            Point2D(0.0, 0.0),
            Point2D(0.0, heightCm),
            Point2D(widthCm, heightCm),
            Point2D(widthCm, 0.0),
        )

        return PiecePattern(
            id = "collar",
            title = "Воротник-стойка",
            quantity = 1,
            maxWidthCm = widthCm,
            maxHeightCm = heightCm,
            castOnStitches = collarSts,
            maxStitches = collarSts,
            totalRows = collarRows,
            castOnNeedles = formatNeedleRange(collarSts),
            contourPoints = contour,
            internalGuides = listOf(Point2D(0.0, heightCm / 2.0) to Point2D(widthCm, heightCm / 2.0)),
            annotations = listOf(
                DimensionAnnotation(
                    start = Point2D(0.0, 0.0),
                    end = Point2D(widthCm, 0.0),
                    labelCm = "${f1(widthCm)} см",
                    labelStitchesOrRows = "$collarSts п.",
                    labelNeedles = formatNeedleRange(collarSts),
                    orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                    offsetMm = 14f,
                    prefix = "Длина",
                ),
                DimensionAnnotation(
                    start = Point2D(0.0, 0.0),
                    end = Point2D(0.0, heightCm),
                    labelCm = "${f1(heightCm)} см",
                    labelStitchesOrRows = "$collarRows р.",
                    orientation = AnnotationOrientation.VERTICAL_LEFT,
                    offsetMm = 14f,
                    prefix = "Высота",
                    field = MeasurementField.COLLAR_HEIGHT,
                ),
                DimensionAnnotation(
                    start = Point2D(widthCm, 0.0),
                    end = Point2D(widthCm, heightCm / 2.0),
                    labelCm = "${f1(heightCm / 2.0)} см",
                    labelStitchesOrRows = "${collarRows / 2} р.",
                    orientation = AnnotationOrientation.VERTICAL_RIGHT,
                    offsetMm = 14f,
                    prefix = "Сгиб",
                ),
            ),
            shapingSteps = listOf(
                ShapingStep(
                    startRow = 1,
                    endRow = collarRows,
                    everyNRows = 1,
                    repeatCount = collarRows,
                    stitchesPerAction = collarSts,
                    isIncrease = false,
                    bothSides = false,
                    handText = "Поднять по горловине $collarSts п., вязать резинкой 1×1 или 2×2 по кругу $collarRows р. (${f1(heightCm)} см).",
                    machineText = "Связать бейку/стойку на $collarSts игл (${formatNeedleRange(collarSts)}) резинкой $collarRows р., кеттельный шов.",
                )
            ),
            rowTable = listOf(
                RowInstruction(1, 0.0, widthCm, collarSts, formatNeedleRange(collarSts), "Набор / поднятие $collarSts п.", "Выставить ${formatNeedleRange(collarSts)}", true),
                RowInstruction(collarRows / 2, heightCm / 2, widthCm, collarSts, formatNeedleRange(collarSts), "Линия сгиба (для отворота)", "Ряд сгиба / ослабить плотность", true),
                RowInstruction(collarRows, heightCm, widthCm, collarSts, formatNeedleRange(collarSts), "Эластичное закрытие петель", "Закрыть петли / кеттлевка", true),
            ),
            checkpoints = listOf(
                ControlCheckpoint("Набор воротника", 0.0, 1, widthCm, collarSts, formatNeedleRange(collarSts)),
                ControlCheckpoint("Верх стойки", heightCm, collarRows, widthCm, collarSts, formatNeedleRange(collarSts)),
            ),
            summaryNotes = listOf(
                "Периметр горловины: ~${f1(neckPerimeterCm)} см",
                "Петли стойки: $collarSts п., высота $collarRows р.",
            ),
            highlightTargets = mapOf(
                MeasurementField.COLLAR_HEIGHT to listOf(
                    HighlightOverlay.Band(0.0, 0.0, widthCm, heightCm, "${f1(heightCm)} см ($collarRows р.)"),
                    HighlightOverlay.Segment(Point2D(widthCm / 2.0, 0.0), Point2D(widthCm / 2.0, heightCm), "${f1(heightCm)} см"),
                )
            ),
        )
    }

    private fun estimateBodyStitchesAtRow(
        row: Int,
        hemRibRows: Int,
        hemWidthSts: Int,
        bodyWidthSts: Int,
        waistSts: Int,
        bodyToArmholeRows: Int,
        armholeRows: Int,
        armholeIndentStsPerSide: Int,
        construction: ConstructionType,
        neckStartRow: Int,
        neckWidthSts: Int,
        totalRows: Int,
    ): Int {
        if (row <= hemRibRows) return hemWidthSts
        if (row <= bodyToArmholeRows) {
            val baseSts = if (waistSts < bodyWidthSts) {
                val midRow = (hemRibRows + bodyToArmholeRows) / 2
                if (row <= midRow) {
                    val t = (row - hemRibRows).toDouble() / max(1, midRow - hemRibRows)
                    roundToEven(bodyWidthSts - (bodyWidthSts - waistSts) * t, waistSts)
                } else {
                    val t = (row - midRow).toDouble() / max(1, bodyToArmholeRows - midRow)
                    roundToEven(waistSts + (bodyWidthSts - waistSts) * t, waistSts)
                }
            } else {
                bodyWidthSts
            }
            // If deep neckline starts below armhole, reflect neckline split
            return if (row >= neckStartRow) {
                val neckProgress = ((row - neckStartRow).toDouble() / max(1, totalRows - neckStartRow)).coerceIn(0.0, 1.0)
                max(8, (baseSts - neckWidthSts * neckProgress).roundToInt())
            } else {
                baseSts
            }
        }
        val armProgress = ((row - bodyToArmholeRows).toDouble() / max(1, armholeRows)).coerceIn(0.0, 1.0)
        return when (construction) {
            ConstructionType.DROP_SHOULDER -> {
                if (row >= neckStartRow) {
                    val neckProgress = ((row - neckStartRow).toDouble() / max(1, totalRows - neckStartRow)).coerceIn(0.0, 1.0)
                    max(8, (bodyWidthSts - neckWidthSts * neckProgress).roundToInt())
                } else {
                    bodyWidthSts
                }
            }
            ConstructionType.RAGLAN -> {
                // Raglan tapers from bodyWidthSts down to neckWidthSts at top
                roundToEven(bodyWidthSts - 2 * armholeIndentStsPerSide * armProgress, neckWidthSts)
            }
            ConstructionType.SET_IN -> {
                val curveProgress = min(1.0, armProgress / 0.45)
                val afterArmhole = roundToEven(bodyWidthSts - 2 * armholeIndentStsPerSide * curveProgress, 12)
                if (row >= neckStartRow) {
                    val neckProgress = ((row - neckStartRow).toDouble() / max(1, totalRows - neckStartRow)).coerceIn(0.0, 1.0)
                    max(8, (afterArmhole - neckWidthSts * neckProgress).roundToInt())
                } else {
                    afterArmhole
                }
            }
        }
    }

    private fun computeSetInArmholePolylineCm(
        underarmCm: Double,
        armholeIndentCm: Double,
        armholeDepthCm: Double,
    ): Double {
        val steps = 6
        val curveHeight = armholeDepthCm * 0.45
        var len = underarmCm
        var prevX = underarmCm
        var prevY = 0.0
        for (i in 1..steps) {
            val t = i.toDouble() / steps
            val x = underarmCm + (armholeIndentCm - underarmCm) * sin(t * PI / 2.0)
            val y = curveHeight * (1.0 - cos(t * PI / 2.0))
            len += hypot(x - prevX, y - prevY)
            prevX = x
            prevY = y
        }
        len += (armholeDepthCm - curveHeight).coerceAtLeast(0.0)
        return len
    }

    private fun computeSleeveCapPolylineCm(
        upperWidthCm: Double,
        topWidthCm: Double,
        capHeightCm: Double,
    ): Double {
        val halfUpper = upperWidthCm / 2.0
        val halfTop = topWidthCm / 2.0
        val steps = 8
        var sideLen = 0.0
        var prevX = 0.0
        var prevY = 0.0
        for (i in 1..steps) {
            val t = i.toDouble() / steps
            val x = (halfUpper - halfTop) * (0.5 - 0.5 * cos(t * PI))
            val y = capHeightCm * t
            sideLen += hypot(x - prevX, y - prevY)
            prevX = x
            prevY = y
        }
        return 2.0 * sideLen + topWidthCm
    }

    private fun sanitize(m: BodyMeasurements): BodyMeasurements = m.copy(
        chestCircumferenceCm = m.chestCircumferenceCm.coerceIn(50.0, 190.0),
        easeCm = m.easeCm.coerceIn(-10.0, 50.0),
        hemCircumferenceCm = m.hemCircumferenceCm.coerceIn(45.0, 200.0),
        totalLengthCm = m.totalLengthCm.coerceIn(30.0, 120.0),
        hemRibHeightCm = m.hemRibHeightCm.coerceIn(1.0, 18.0),
        armholeDepthCm = m.armholeDepthCm.coerceIn(12.0, 38.0),
        shoulderWidthCm = m.shoulderWidthCm.coerceIn(4.0, 35.0),
        shoulderSlopeCm = m.shoulderSlopeCm.coerceIn(0.5, 10.0),
        neckWidthCm = m.neckWidthCm.coerceIn(10.0, 40.0),
        frontNeckDepthCm = m.frontNeckDepthCm.coerceIn(2.0, 32.0),
        backNeckDepthCm = m.backNeckDepthCm.coerceIn(1.0, 10.0),
        collarHeightCm = m.collarHeightCm.coerceIn(3.0, 30.0),
        sleeveLengthCm = m.sleeveLengthCm.coerceIn(20.0, 90.0),
        cuffRibHeightCm = m.cuffRibHeightCm.coerceIn(1.0, 18.0),
        wristCircumferenceCm = m.wristCircumferenceCm.coerceIn(10.0, 45.0),
        upperArmCircumferenceCm = m.upperArmCircumferenceCm.coerceIn(16.0, 70.0),
        sleeveEaseCm = m.sleeveEaseCm.coerceIn(-6.0, 24.0),
        sleeveCapHeightCm = m.sleeveCapHeightCm.coerceIn(6.0, 26.0),
    )

    private fun validateInputs(
        m: BodyMeasurements,
        pp: Double,
        pr: Double,
        construction: ConstructionType,
        neckline: NecklineType,
        gender: GarmentGender = GarmentGender.FEMALE,
        knittingMode: KnittingMode = KnittingMode.BOTH,
    ): List<FitValidationWarning> {
        val list = mutableListOf<FitValidationWarning>()
        val bodyWidthCm = (m.chestCircumferenceCm + m.easeCm) / 2.0
        val chestWithEase = m.chestCircumferenceCm + m.easeCm
        val upperArmWithEase = m.upperArmCircumferenceCm + m.sleeveEaseCm

        // 1. Gauge sanity (10cm entered instead of 1cm, or very coarse yarn)
        if (pp > 6.5 || pr > 9.0) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Слишком высокая плотность (возможно, за 10 см?)",
                    message = "Указано ${f2(pp)} п./см × ${f2(pr)} р./см. Поля принимают значения именно в 1 см.",
                    consequences = if (knittingMode == KnittingMode.HAND) {
                        "Количество петель и рядов будет завышено примерно в 10 раз — изделие получится гигантского размера."
                    } else {
                        "Количество петель и рядов будет завышено примерно в 10 раз — изделие получится гигантским и не поместится на игольницу."
                    },
                    recommendation = "Если вы измерили образец 10×10 см, разделите значения на 10 (например, ${f2(pp / 10.0)} и ${f2(pr / 10.0)}) или нажмите «Из образца».",
                    affectedFields = listOf(MeasurementField.GAUGE),
                )
            )
        } else if (pp < 0.7 || pr < 0.7) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.INFO,
                    title = "Очень крупная пряжа",
                    message = "Низкая плотность (${f2(pp)} п/см × ${f2(pr)} р/см) дает большие округления до четных петель.",
                    consequences = "Шаг округления в 2 петли даст заметное отклонение ширины (до 3–4 см), поэтому готовый свитер может отличаться от задуманной посадки.",
                    recommendation = "Перепроверьте замер образца после ВТО через кнопку «Из образца».",
                    affectedFields = listOf(MeasurementField.GAUGE),
                )
            )
        }

        // 2. Body ease
        if (m.easeCm < 0) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.INFO,
                    title = "Отрицательная свобода облегания",
                    message = "Свитер будет сидеть в обтяжку (свобода ${f1(m.easeCm)} см при Ог ${f1(m.chestCircumferenceCm)} см).",
                    consequences = "Полотно будет растягиваться на груди; если пряжа неэластичная, свитер окажется тесным и ограничит движения.",
                    recommendation = "Для классической посадки укажите свободу +6..+10 см, для облегающей резинки оставьте ${f1(m.easeCm)} см.",
                    affectedFields = listOf(MeasurementField.CHEST_WIDTH),
                )
            )
        } else if (m.easeCm > 30.0) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.INFO,
                    title = "Экстремальный оверсайз",
                    message = "Свобода облегания ${f1(m.easeCm)} см увеличивает ширину детали до ${f1(bodyWidthCm)} см.",
                    consequences = "Линия плеча сильно съедет на руку, под проймой образуется большой объем лишней ткани, возрастет расход пряжи.",
                    recommendation = "Для комфортного оверсайза обычно достаточно +10..+20 см.",
                    affectedFields = listOf(MeasurementField.CHEST_WIDTH),
                )
            )
        }

        // 3. Hem vs Chest mismatch
        if (
            m.hemCircumferenceCm < m.chestCircumferenceCm - 12.0 ||
            (chestWithEase - m.hemCircumferenceCm) > 28.0 ||
            (m.hemCircumferenceCm - chestWithEase) > 24.0
        ) {
            val recLow = (m.chestCircumferenceCm - 4.0).coerceAtLeast(50.0)
            val recHigh = chestWithEase + 6.0
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Сильный перепад между низом и грудью",
                    message = "Обхват низа (${f1(m.hemCircumferenceCm)} см) резко не согласован с грудью (${f1(m.chestCircumferenceCm)} см, со свободой ${f1(chestWithEase)} см).",
                    consequences = "После резинки низа полотно резко расширится или сузится, образуя «пузырь» на талии или слишком узкий край, который будет задираться вверх.",
                    recommendation = "Рекомендуется задать обхват низа в диапазоне ${f1(recLow)}..${f1(recHigh)} см.",
                    affectedFields = listOf(MeasurementField.HEM_WIDTH, MeasurementField.CHEST_WIDTH),
                )
            )
        }

        // 4. Waist shaping sanity (only applies to constructions with waist shaping)
        if (m.useWaistShaping && construction != ConstructionType.DROP_SHOULDER && m.waistCircumferenceCm >= chestWithEase - 2.0) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Приталивание не имеет убавок",
                    message = "Обхват талии (${f1(m.waistCircumferenceCm)} см) не меньше обхвата груди со свободой (${f1(chestWithEase)} см).",
                    consequences = "Приталенный силуэт не сформируется — полотно останется прямым, несмотря на включенный режим приталивания.",
                    recommendation = "Уменьшите обхват талии до ${f1(chestWithEase - 8.0)} см или отключите приталивание.",
                    affectedFields = listOf(MeasurementField.WAIST_WIDTH, MeasurementField.CHEST_WIDTH),
                )
            )
        }

        // 5. Neckline width
        val maxNeckRatio = if (neckline == NecklineType.BOAT) 0.78 else 0.62
        if (m.neckWidthCm >= bodyWidthCm * maxNeckRatio) {
            val recMax = bodyWidthCm * (if (neckline == NecklineType.BOAT) 0.65 else 0.45)
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Слишком широкая горловина",
                    message = "Ширина горловины (${f1(m.neckWidthCm)} см) почти равна ширине детали (${f1(bodyWidthCm)} см) — плечи могут сползать.",
                    consequences = "Вырез откроет ключицы и плечи, свитер будет постоянно соскальзывать в сторону или обнажать плечо при движении.",
                    recommendation = "Рекомендуется уменьшить ширину горловины до ${f1(recMax.coerceAtLeast(16.0))} см или увеличить свободу по груди.",
                    affectedFields = listOf(MeasurementField.NECK_WIDTH, MeasurementField.SHOULDER_WIDTH),
                )
            )
        } else if (m.neckWidthCm < 14.0 && m.chestCircumferenceCm >= 80.0) {
            val neckRange = if (gender == GarmentGender.MALE) "18.0..23.0 см" else "17.0..22.0 см"
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Узкая горловина",
                    message = "При ширине горловины ${f1(m.neckWidthCm)} см голова может проходить с трудом.",
                    consequences = "Готовый ворот будет давить на шею или вовсе не пропустит голову без деформации кеттельного шва и растяжения края.",
                    recommendation = "Для взрослого свитера (${gender.titleRu.lowercase()}) рекомендуется ширина горловины $neckRange.",
                    affectedFields = listOf(MeasurementField.NECK_WIDTH),
                )
            )
        }

        // 6. Set-in shoulder + neck vs body width
        if (construction == ConstructionType.SET_IN && (m.neckWidthCm + 2.0 * m.shoulderWidthCm) > bodyWidthCm - 2.4) {
            val maxRecShoulder = ((bodyWidthCm - m.neckWidthCm - 4.0) / 2.0).coerceAtLeast(6.0)
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Плечи и горловина шире детали",
                    message = "Сумма (горловина ${f1(m.neckWidthCm)} + 2×плечо ${f1(m.shoulderWidthCm)} = ${f1(m.neckWidthCm + 2 * m.shoulderWidthCm)} см) не оставляет места для выемки проймы (ширина детали ${f1(bodyWidthCm)} см).",
                    consequences = "Расчет принудительно сожмет плечи или сделает выемку проймы слишком мелкой — рукав повиснет ниже естественной точки плеча.",
                    recommendation = "Уменьшите ширину плеча до ${f1(maxRecShoulder)} см или увеличьте свободу по груди.",
                    affectedFields = listOf(MeasurementField.SHOULDER_WIDTH, MeasurementField.NECK_WIDTH, MeasurementField.CHEST_WIDTH),
                )
            )
        }

        // 7. Armhole depth + shoulder slope vs total length
        val slopeUsed = if (construction == ConstructionType.RAGLAN) 0.0 else m.shoulderSlopeCm
        if (m.armholeDepthCm + slopeUsed >= m.totalLengthCm * 0.58) {
            val recArmhole = (m.totalLengthCm * 0.34).coerceIn(18.0, 26.0)
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Слишком глубокая пройма",
                    message = "Пройма (${f1(m.armholeDepthCm)} см) и скос плеча (${f1(slopeUsed)} см) занимают более 58% длины изделия (${f1(m.totalLengthCm)} см).",
                    consequences = "Участок корпуса до подмышек станет слишком коротким: пройма опустится почти до талии и будет тянуть свитер вверх при поднятии рук.",
                    recommendation = "Рекомендуемая глубина проймы для этой длины: ${f1(recArmhole - 2.0)}..${f1(recArmhole + 2.0)} см (или увеличьте длину свитера).",
                    affectedFields = listOf(MeasurementField.ARMHOLE_DEPTH, MeasurementField.SHOULDER_SLOPE, MeasurementField.TOTAL_LENGTH),
                )
            )
        }

        // 8. Hem rib height
        val bodyAvailable = m.totalLengthCm - m.armholeDepthCm - slopeUsed
        if (m.hemRibHeightCm >= bodyAvailable * 0.5) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Слишком высокая резинка низа",
                    message = "Резинка (${f1(m.hemRibHeightCm)} см) занимает половину или больше тела свитера до проймы (${f1(bodyAvailable)} см).",
                    consequences = "Нижняя планка поднимется почти до уровня груди, визуально нарушив пропорции и стянув корпус.",
                    recommendation = "Стандартная высота резинки низа — 4.0..7.0 см.",
                    affectedFields = listOf(MeasurementField.HEM_RIB_HEIGHT, MeasurementField.TOTAL_LENGTH),
                )
            )
        }

        // 9. Back vs Front neck depth
        if (m.backNeckDepthCm >= m.frontNeckDepthCm && neckline != NecklineType.BOAT) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Росток спинки не меньше выреза переда",
                    message = "Глубина ростка спинки (${f1(m.backNeckDepthCm)} см) >= глубины горловины переда (${f1(m.frontNeckDepthCm)} см).",
                    consequences = "Без анатомической разницы между передом и спинкой свитер будет «душить» спереди и перетягивать плечевые швы назад.",
                    recommendation = "Установите росток спинки 2.0..3.5 см, а глубину переда — от 7.5 см (для лодочки можно меньше).",
                    affectedFields = listOf(MeasurementField.BACK_NECK_DEPTH, MeasurementField.FRONT_NECK_DEPTH),
                )
            )
        }

        // 10. Excessive shoulder slope
        if (construction != ConstructionType.RAGLAN && (m.shoulderSlopeCm > 6.5 || m.shoulderSlopeCm > m.armholeDepthCm * 0.35)) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Крутой скос плеча",
                    message = "Скос плеча ${f1(m.shoulderSlopeCm)} см слишком велик относительно проймы (${f1(m.armholeDepthCm)} см).",
                    consequences = "Плечевой шов резко уйдет вниз, образуя диагональные заломы от шеи к руке и излишнее натяжение у основания шеи.",
                    recommendation = "Обычный скос плеча для взрослого свитера составляет 2.5..4.5 см.",
                    affectedFields = listOf(MeasurementField.SHOULDER_SLOPE),
                )
            )
        }

        // 11. Sleeve ease & wrist vs bicep
        if (m.sleeveEaseCm < 0) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.INFO,
                    title = "Отрицательная свобода рукава",
                    message = "Рукав будет плотно облегать руку (свобода ${f1(m.sleeveEaseCm)} см).",
                    consequences = "При сгибании руки в локте рукав может натягиваться, ограничивать движение и быстрее растягиваться на локтях.",
                    recommendation = "Для свободного или классического рукава рекомендуется свобода +3.0..+6.0 см.",
                    affectedFields = listOf(MeasurementField.UPPER_ARM_WIDTH),
                )
            )
        }
        if (m.wristCircumferenceCm >= upperArmWithEase - 2.0) {
            list.add(
                FitValidationWarning(
                    severity = WarningSeverity.WARNING,
                    title = "Запястье шире или равно верху рукава",
                    message = "Обхват запястья (${f1(m.wristCircumferenceCm)} см) почти равен верху рукава со свободой (${f1(upperArmWithEase)} см).",
                    consequences = "Рукав потеряет коническую форму (станет трубой или раструбом) и будет болтаться у кисти.",
                    recommendation = "Уменьшите обхват запястья до ${f1((upperArmWithEase - 8.0).coerceAtLeast(15.0))} см или увеличьте свободу рукава.",
                    affectedFields = listOf(MeasurementField.WRIST_WIDTH, MeasurementField.UPPER_ARM_WIDTH),
                )
            )
        }

        // 12. Set-in sleeve cap proportion & sleeve length
        if (construction == ConstructionType.SET_IN) {
            val idealCapLow = m.armholeDepthCm * 0.48
            val idealCapHigh = m.armholeDepthCm * 0.85
            if (m.sleeveCapHeightCm < idealCapLow || m.sleeveCapHeightCm > idealCapHigh) {
                list.add(
                    FitValidationWarning(
                        severity = WarningSeverity.WARNING,
                        title = "Непропорциональная высота оката рукава",
                        message = "Высота оката (${f1(m.sleeveCapHeightCm)} см) не согласована с глубиной проймы (${f1(m.armholeDepthCm)} см).",
                        consequences = "При слишком низком окате под рукой появятся косые заломы, а при слишком высоком — рукав будет тянуть плечо и мешать подъему руки.",
                        recommendation = "Для втачного трикотажного рукава высота оката обычно составляет 55–75% от глубины проймы: ${f1(m.armholeDepthCm * 0.55)}..${f1(m.armholeDepthCm * 0.75)} см.",
                        affectedFields = listOf(MeasurementField.SLEEVE_CAP_HEIGHT, MeasurementField.ARMHOLE_DEPTH),
                    )
                )
            }
            if (m.sleeveLengthCm <= m.cuffRibHeightCm + m.sleeveCapHeightCm + 6.0) {
                list.add(
                    FitValidationWarning(
                        severity = WarningSeverity.WARNING,
                        title = "Слишком короткий рукав для оката и манжеты",
                        message = "На расширение от манжеты (${f1(m.cuffRibHeightCm)} см) до оката (${f1(m.sleeveCapHeightCm)} см) почти не остается длины (длина рукава ${f1(m.sleeveLengthCm)} см).",
                        consequences = "Прибавки рукава будут идти слишком часто (почти в каждом ряду), край полотна станет ступенчатым и будет морщить по шву.",
                        recommendation = "Увеличьте длину рукава минимум до ${f1(m.cuffRibHeightCm + m.sleeveCapHeightCm + 15.0)} см или уменьшите манжету/окат.",
                        affectedFields = listOf(MeasurementField.SLEEVE_LENGTH, MeasurementField.CUFF_RIB_HEIGHT, MeasurementField.SLEEVE_CAP_HEIGHT),
                    )
                )
            }
        }
        return list
    }
}
