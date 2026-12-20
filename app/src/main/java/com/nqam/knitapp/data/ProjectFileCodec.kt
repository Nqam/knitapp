package com.nqam.knitapp.data

import com.nqam.knitapp.domain.engine.PatternCalculator
import com.nqam.knitapp.domain.model.FitValidationWarning
import com.nqam.knitapp.domain.model.SweaterProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class ExportedPatternWarning(
    val severity: String,
    val title: String,
    val message: String,
    val consequences: String = "",
    val recommendation: String = "",
)

@Serializable
data class KnitProjectFileEnvelope(
    val formatVersion: Int = 2,
    val app: String = "KnitPattern Studio",
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val project: SweaterProject,
    val warnings: List<ExportedPatternWarning>? = null,
)

object ProjectFileCodec {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encodeProject(
        project: SweaterProject,
        warnings: List<FitValidationWarning> = PatternCalculator.calculate(project).warnings,
    ): String {
        val envelope = KnitProjectFileEnvelope(
            formatVersion = 2,
            exportedAtMillis = System.currentTimeMillis(),
            project = project,
            warnings = warnings.takeIf { it.isNotEmpty() }?.map { w ->
                ExportedPatternWarning(
                    severity = w.severity.name,
                    title = w.title,
                    message = w.message,
                    consequences = w.consequences,
                    recommendation = w.recommendation,
                )
            },
        )
        return json.encodeToString(envelope)
    }

    fun decodeProject(rawJson: String): SweaterProject {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Файл проекта пуст" }

        val decoded = runCatching {
            json.decodeFromString<KnitProjectFileEnvelope>(trimmed).project
        }.getOrElse {
            runCatching {
                json.decodeFromString<SweaterProject>(trimmed)
            }.getOrElse {
                throw IllegalArgumentException("Неверный формат файла проекта выкройки")
            }
        }

        require(decoded.name.isNotBlank()) { "В файле отсутствует название проекта" }
        require(decoded.gauge.stitchesPerCm > 0.0 && decoded.gauge.rowsPerCm > 0.0) {
            "Некорректная плотность вязания в файле"
        }

        return decoded.copy(
            id = decoded.id.ifBlank { UUID.randomUUID().toString() },
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    fun suggestedFileName(project: SweaterProject): String {
        val safe = project.name
            .replace(Regex("[^a-zA-Z0-9а-яА-Я_-]+"), "_")
            .trim('_')
            .ifEmpty { "sweater_pattern" }
        return "$safe.knitapp.json"
    }
}
