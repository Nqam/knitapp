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
enum class GarmentGender(
    val titleRu: String,
    val shortRu: String,
) {
    FEMALE("Женский", "Женский"),
    MALE("Мужской", "Мужской"),
}

@Serializable
enum class SizePreset(
    val titleRu: String,
    val euSize: String,
) {
    CUSTOM("Свой размер", "—"),
    XS("XS", "42"),
    S("S", "44"),
    M("M", "46–48"),
    L("L", "50"),
    XL("XL", "52–54"),
    XXL("XXL", "56"),
    XXXL("3XL", "58"),
    XXXXL("4XL", "60"),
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
    val waistCircumferenceCm: Double = 80.0,
    val useWaistShaping: Boolean = false,
    val totalLengthCm: Double = 61.0,
    val hemRibHeightCm: Double = 5.0,
    val armholeDepthCm: Double = 19.5,
    val shoulderWidthCm: Double = 13.2,
    val shoulderSlopeCm: Double = 3.0,
    val neckWidthCm: Double = 18.5,
    val frontNeckDepthCm: Double = 8.5,
    val backNeckDepthCm: Double = 2.5,
    val collarHeightCm: Double = 14.0,
    val sleeveLengthCm: Double = 59.0,
    val cuffRibHeightCm: Double = 5.0,
    val wristCircumferenceCm: Double = 18.5,
    val upperArmCircumferenceCm: Double = 29.5,
    val sleeveEaseCm: Double = 5.0,
    val sleeveCapHeightCm: Double = 13.0,
)

enum class MeasurementField(
    val titleRu: String,
    val hintRu: String = "",
) {
    GAUGE("Плотность вязания (Пп × Пр)", "Число петель и рядов в 1 см после ВТО"),
    CHEST_WIDTH("Обхват груди и свобода", "(Ог + Пр_об) / 2 — ширина спинки и переда"),
    HEM_WIDTH("Обхват низа", "Ширина по нижнему краю (резинка)"),
    WAIST_WIDTH("Обхват талии", "Ширина полотна на уровне талии"),
    TOTAL_LENGTH("Общая длина изделия", "Высота от нижнего края до вершины плеча"),
    HEM_RIB_HEIGHT("Высота резинки низа", "Нижняя планка / резинка"),
    ARMHOLE_DEPTH("Глубина проймы", "Высота выреза под рукав от подреза до плеча"),
    SHOULDER_WIDTH("Ширина плеча", "Длина плечевого шва одной стороны"),
    SHOULDER_SLOPE("Скос плеча", "Перепад высоты плеча от проймы к горловине"),
    NECK_WIDTH("Ширина горловины", "Общая ширина выреза между плечами"),
    FRONT_NECK_DEPTH("Глубина горловины переда", "Глубина выреза от линии плеча вниз"),
    BACK_NECK_DEPTH("Росток спинки", "Углубление горловины спинки"),
    COLLAR_HEIGHT("Высота стойки воротника", "Высота воротника-гольф / стойки"),
    SLEEVE_LENGTH("Длина рукава", "Полная длина от манжеты до вершины оката"),
    CUFF_RIB_HEIGHT("Высота манжеты", "Нижняя резинка рукава"),
    WRIST_WIDTH("Обхват запястья", "Ширина рукава по манжете"),
    UPPER_ARM_WIDTH("Обхват бицепса + свобода рукава", "Ширина рукава в самой широкой верхней части"),
    SLEEVE_CAP_HEIGHT("Высота оката рукава", "Верхняя закругленная часть втачного рукава"),
}

@Serializable
data class SweaterProject(
    val id: String,
    val name: String,
    val notes: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val construction: ConstructionType = ConstructionType.SET_IN,
    val neckline: NecklineType = NecklineType.ROUND,
    val knittingMode: KnittingMode = KnittingMode.BOTH,
    val gender: GarmentGender = GarmentGender.FEMALE,
    val sizePreset: SizePreset = SizePreset.CUSTOM,
    val gauge: Gauge = Gauge(),
    val measurements: BodyMeasurements = BodyMeasurements(),
    val trackerRows: Map<String, Int> = emptyMap(),
    val machineVerticalSplitColumn: Int? = null,
    val pieceSplitLines: Map<String, List<Int>> = emptyMap(),
)

@Serializable
data class TrashedProject(
    val project: SweaterProject,
    val deletedAtMillis: Long,
)
