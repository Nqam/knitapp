package com.nqam.knitapp.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ConstructionType(
    val titleRu: String,
    val subtitleRu: String,
) {
    SET_IN(
        titleRu = "Втачной рукав",
        subtitleRu = "Классическая пройма и анатомический окат рукава",
    ),
    DROP_SHOULDER(
        titleRu = "Спущенное плечо",
        subtitleRu = "Прямой силуэт, без вывязанной проймы и оката",
    ),
    RAGLAN(
        titleRu = "Реглан",
        subtitleRu = "Диагональные линии от подреза до горловины + росток",
    ),
}

@Serializable
enum class NecklineType(
    val titleRu: String,
    val subtitleRu: String,
) {
    ROUND(
        titleRu = "Круглый вырез",
        subtitleRu = "Классическое плавное скругление",
    ),
    V_NECK(
        titleRu = "V-образный вырез",
        subtitleRu = "Равномерный мыс к центру переда",
    ),
    BOAT(
        titleRu = "Лодочка",
        subtitleRu = "Широкий неглубокий вырез по плечам",
    ),
    SQUARE(
        titleRu = "Каре (квадратный)",
        subtitleRu = "Прямоугольный вырез с вертикальными сторонами",
    ),
    TURTLENECK(
        titleRu = "Стойка / Гольф",
        subtitleRu = "Анатомическая горловина + воротник-стойка",
    ),
}

@Serializable
enum class KnittingMode(
    val titleRu: String,
    val shortRu: String,
) {
    HAND("Ручное вязание (спицы)", "Спицы"),
    MACHINE("Вязальная машина", "Машина"),
    BOTH("Универсальный (спицы + машина)", "Спицы + Машина"),
}

@Serializable
enum class SizePreset(
    val titleRu: String,
    val euSize: String,
) {
    XS("XS", "42"),
    S("S", "44"),
    M("M", "46–48"),
    L("L", "50"),
    XL("XL", "52–54"),
    XXL("XXL", "56"),
    CUSTOM("Свои мерки", "—"),
}

@Serializable
data class Gauge(
    val stitchesPerCm: Double = 2.2,
    val rowsPerCm: Double = 3.0,
    val ribStitchesFactor: Double = 1.0,
)

@Serializable
data class BodyMeasurements(
    val chestCircumferenceCm: Double = 96.0,
    val easeCm: Double = 8.0,
    val hemCircumferenceCm: Double = 100.0,
    val waistCircumferenceCm: Double = 86.0,
    val useWaistShaping: Boolean = false,
    val totalLengthCm: Double = 62.0,
    val hemRibHeightCm: Double = 5.0,
    val armholeDepthCm: Double = 21.0,
    val shoulderWidthCm: Double = 13.5,
    val shoulderSlopeCm: Double = 3.5,
    val neckWidthCm: Double = 19.0,
    val frontNeckDepthCm: Double = 9.0,
    val backNeckDepthCm: Double = 2.5,
    val collarHeightCm: Double = 14.0,
    val sleeveLengthCm: Double = 60.0,
    val cuffRibHeightCm: Double = 5.0,
    val wristCircumferenceCm: Double = 20.0,
    val upperArmCircumferenceCm: Double = 36.0,
    val sleeveCapHeightCm: Double = 14.0,
)

@Serializable
data class SweaterProject(
    val id: String,
    val name: String,
    val notes: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val construction: ConstructionType = ConstructionType.SET_IN,
    val neckline: NecklineType = NecklineType.ROUND,
    val knittingMode: KnittingMode = KnittingMode.BOTH,
    val sizePreset: SizePreset = SizePreset.M,
    val gauge: Gauge = Gauge(),
    val measurements: BodyMeasurements = BodyMeasurements(),
    val trackerRows: Map<String, Int> = emptyMap(),
)
