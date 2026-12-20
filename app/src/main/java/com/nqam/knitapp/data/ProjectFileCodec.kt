package com.nqam.knitapp.data

import com.nqam.knitapp.domain.model.SweaterProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class KnitProjectFileEnvelope(
    val formatVersion: Int = 1,
    val app: String = "KnitPattern Studio",
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val project: SweaterProject,
)

object ProjectFileCodec {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeProject(project: SweaterProject): String {
        val envelope = KnitProjectFileEnvelope(
            formatVersion = 1,
            exportedAtMillis = System.currentTimeMillis(),
            project = project,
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
