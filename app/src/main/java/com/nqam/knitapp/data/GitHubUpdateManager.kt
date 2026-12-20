package com.nqam.knitapp.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nqam.knitapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        fun parse(raw: String): SemVer? {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            val parts = cleaned.split('.')
            if (parts.isEmpty()) return null
            val maj = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val pat = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return SemVer(maj, min, pat)
        }
    }
}

@Serializable
data class GitHubAssetDto(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long = 0L,
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
)

data class ReleaseInfo(
    val tagName: String,
    val version: SemVer,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class DownloadProgress(
    val bytesRead: Long,
    val totalBytes: Long,
    val file: File? = null,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object GitHubUpdateManager {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentSemVer = SemVer.parse(BuildConfig.VERSION_NAME) ?: SemVer(1, 0, 0)
        val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

        runCatching {
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KnitPatternStudio-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = conn.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
            if (code !in 200..299) {
                val errMsg = conn.errorStream?.bufferedReader()?.readText()?.take(180) ?: "HTTP $code"
                return@withContext UpdateCheckResult.Error("Ошибка GitHub API ($code): $errMsg")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val dto = json.decodeFromString<GitHubReleaseDto>(body)
            val remoteVer = SemVer.parse(dto.tagName)
                ?: return@withContext UpdateCheckResult.Error("Некорректный формат версии: ${dto.tagName}")

            if (remoteVer > currentSemVer) {
                val apkAsset = selectReleaseApkAsset(dto.assets)
                UpdateCheckResult.UpdateAvailable(
                    ReleaseInfo(
                        tagName = dto.tagName,
                        version = remoteVer,
                        title = dto.name.ifBlank { dto.tagName },
                        changelog = dto.body.ifBlank { "Новые улучшения и исправления." },
                        htmlUrl = dto.htmlUrl,
                        apkDownloadUrl = apkAsset?.browserDownloadUrl,
                        apkSizeBytes = apkAsset?.size ?: 0L,
                    )
                )
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        }.getOrElse { ex ->
            UpdateCheckResult.Error(ex.localizedMessage ?: "Не удалось проверить обновления")
        }
    }

    fun downloadApk(context: Context, downloadUrl: String, versionTag: String): Flow<DownloadProgress> = flow {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeTag = versionTag.replace(Regex("[^a-zA-Z0-9._-]+"), "_")
        val destFile = File(updatesDir, "knitapp-$safeTag.apk")
        val tmpFile = File(updatesDir, "knitapp-$safeTag.apk.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        var currentUrl = downloadUrl
        var conn: HttpURLConnection? = null
        try {
            for (hop in 0..5) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "KnitPatternStudio-Android/${BuildConfig.VERSION_NAME}")
                }
                val code = c.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) error("Пустой редирект при загрузке APK (HTTP $code)")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    continue
                }
                if (code !in 200..299) {
                    c.disconnect()
                    error("Ошибка загрузки APK (HTTP $code)")
                }
                conn = c
                break
            }
            val activeConn = conn ?: error("Слишком много перенаправлений при загрузке APK")
            val total = activeConn.contentLengthLong
            var readTotal = 0L
            var lastEmitBytes = 0L
            activeConn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        output.write(buffer, 0, count)
                        readTotal += count
                        if (readTotal - lastEmitBytes >= 64 * 1024) {
                            lastEmitBytes = readTotal
                            emit(DownloadProgress(bytesRead = readTotal, totalBytes = total, file = null))
                        }
                    }
                }
            }
            activeConn.disconnect()
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            emit(DownloadProgress(bytesRead = readTotal, totalBytes = total.coerceAtLeast(readTotal), file = destFile))
        } catch (t: Throwable) {
            if (tmpFile.exists()) tmpFile.delete()
            throw t
        }
    }.flowOn(Dispatchers.IO)

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun selectReleaseApkAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        return apks.firstOrNull {
            !it.name.contains("-ci", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true)
        } ?: apks.firstOrNull()
    }

    fun verifyApkCompatible(context: Context, apkFile: File): String? {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            } ?: return "Не удалось прочитать APK-файл обновления."

            if (archiveInfo.packageName != context.packageName) {
                return "Несовпадение идентификатора пакета (${archiveInfo.packageName})."
            }

            val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, flags)
            }

            val archiveHashes = extractCertSha256(archiveInfo)
            val installedHashes = extractCertSha256(installedInfo)
            if (archiveHashes.isNotEmpty() && installedHashes.isNotEmpty() && archiveHashes.intersect(installedHashes).isEmpty()) {
                return "Подпись APK не совпадает с установленной версией (возможно, установлена тестовая debug-сборка). Удалите текущее приложение один раз и установите релиз заново."
            }
            null
        }.getOrNull()
    }

    private fun extractCertSha256(pkgInfo: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners ?: pkgInfo.signingInfo?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun installApkViaSession(context: Context, apkFile: File) {
        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setSize(apkFile.length())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = packageInstaller.createSession(params)
        packageInstaller.openSession(sessionId).use { session ->
            session.openWrite("knitapp_update.apk", 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }
            val intent = Intent(context, UpdateInstallReceiver::class.java)
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, intent, piFlags)
            session.commit(pendingIntent.intentSender)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
