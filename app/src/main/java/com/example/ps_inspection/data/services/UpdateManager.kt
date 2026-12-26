package com.example.ps_inspection.data.services

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.ps_inspection.BuildConfig
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long?,
    val sha256: String?,
    val releaseUrl: String
)

sealed interface UpdateCheckResult {
    data class Available(val update: UpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Проверка и загрузка обновлений из публичных GitHub Releases.
 * Установку выполняет штатный системный установщик Android.
 */
class UpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val userAgent = "PS-Inspection-Android/${BuildConfig.VERSION_NAME}"

    suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("User-Agent", userAgent)
                .header("Accept", "application/vnd.github+json")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) return@withContext UpdateCheckResult.UpToDate
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        "GitHub вернул ошибку ${response.code}"
                    )
                }

                val root = JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
                val tag = root.string("tag_name").trim()
                val version = tag.removePrefix("v").removePrefix("V")
                if (!isVersionNewer(version, BuildConfig.VERSION_NAME)) {
                    return@withContext UpdateCheckResult.UpToDate
                }

                val assets = root.getAsJsonArray("assets")
                val apkAsset = assets?.mapNotNull { element ->
                    element.takeIf { it.isJsonObject }?.asJsonObject
                }?.firstOrNull { asset ->
                    asset.string("name").endsWith(".apk", ignoreCase = true)
                } ?: return@withContext UpdateCheckResult.Error(
                    "В релизе $tag не найден APK-файл"
                )

                val apkUrl = apkAsset.string("browser_download_url")
                if (apkUrl.isBlank()) {
                    return@withContext UpdateCheckResult.Error("В релизе нет ссылки на APK")
                }
                val digest = apkAsset.string("digest")
                val sha256 = digest.removePrefix("sha256:")
                    .takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
                val size = apkAsset.get("size")?.takeIf { !it.isJsonNull }?.asLong

                UpdateCheckResult.Available(
                    UpdateInfo(
                        tagName = tag,
                        versionName = version,
                        notes = root.string("body").trim(),
                        apkUrl = apkUrl,
                        apkSize = size?.takeIf { it > 0 },
                        sha256 = sha256,
                        releaseUrl = root.string("html_url")
                    )
                )
            }
        } catch (e: IOException) {
            UpdateCheckResult.Error("Нет связи с GitHub: ${e.message ?: "проверьте интернет"}")
        } catch (e: Exception) {
            UpdateCheckResult.Error("Не удалось проверить обновление: ${e.message ?: "ошибка"}")
        }
    }

    suspend fun downloadUpdate(
        update: UpdateInfo,
        targetFile: File,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(update.apkUrl)
            .header("User-Agent", userAgent)
            .build()

        targetFile.parentFile?.mkdirs()
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        if (partFile.exists()) partFile.delete()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Пустой ответ сервера")
                val total = max(body.contentLength(), update.apkSize ?: 0L)
                body.byteStream().use { input ->
                    partFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            targetFile
        } catch (e: Exception) {
            partFile.delete()
            throw e
        }
    }

    /**
     * Проверяет, что скачанный файл:
     *  - не повреждён (SHA-256 из GitHub, если он опубликован);
     *  - имеет тот же package name;
     *  - подписан тем же сертификатом, что и установленное приложение;
     *  - имеет versionCode строго больше текущего.
     */
    fun verifyDownloadedApk(apkFile: File, update: UpdateInfo) {
        if (!update.sha256.isNullOrBlank()) {
            val actual = sha256Hex(apkFile.readBytes())
            if (!actual.equals(update.sha256, ignoreCase = true)) {
                apkFile.delete()
                throw IllegalStateException("Контрольная сумма APK не совпадает")
            }
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        @Suppress("DEPRECATION")
        val archiveInfo = packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: throw IllegalStateException("Не удалось прочитать скачанный APK")

        if (archiveInfo.packageName != appContext.packageName) {
            apkFile.delete()
            throw IllegalStateException("APK относится к другому приложению")
        }
        if (PackageInfoCompat.getLongVersionCode(archiveInfo) <= BuildConfig.VERSION_CODE) {
            apkFile.delete()
            throw IllegalStateException("В релизе версия не новее установленной")
        }

        @Suppress("DEPRECATION")
        val currentInfo = packageManager.getPackageInfo(appContext.packageName, flags)
        val archiveSigners = signerDigests(archiveInfo)
        val currentSigners = signerDigests(currentInfo)
        if (archiveSigners.isEmpty() || archiveSigners != currentSigners) {
            apkFile.delete()
            throw IllegalStateException("Подпись APK не совпадает с установленным приложением")
        }
    }

    private fun signerDigests(info: PackageInfo): Set<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            // apkContentsSigners — актуальные подписанты APK (в т.ч. один подписант).
            signingInfo.apkContentsSigners.orEmpty()
                .map { sha256Hex(it.toByteArray()) }
                .toSet()
        } else {
            @Suppress("DEPRECATION")
            info.signatures.orEmpty()
                .map { sha256Hex(it.toByteArray()) }
                .toSet()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun JsonObject.string(name: String): String {
        val value = get(name) ?: return ""
        return if (value.isJsonNull) "" else value.asString
    }

    companion object {
        private const val REPOSITORY = "NubieLazyBill/ps_inspection"
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/$REPOSITORY/releases/latest"

        /**
         * Сравнивает версии вида 2.6.7 и 2.6.8 по числовым компонентам.
         * Префикс v допускается.
         */
        fun isVersionNewer(remote: String, current: String): Boolean {
            val remoteParts = parseVersion(remote.split('-', '+').first())
            val currentParts = parseVersion(current.split('-', '+').first())
            if (remoteParts.isEmpty() || currentParts.isEmpty()) return false
            val size = max(remoteParts.size, currentParts.size)
            for (i in 0 until size) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseVersion(value: String): List<Int> =
            value.trim().removePrefix("v").removePrefix("V")
                .split('.')
                .mapNotNull { it.toIntOrNull() }
    }
}
