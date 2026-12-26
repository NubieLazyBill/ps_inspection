package com.example.ps_inspection.data.repositories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.ps_inspection.data.models.Photo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class InspectionMediaManager(private val context: Context) {

    private val mediaRoot = File(context.filesDir, "inspection_media")

    /**
     * Имя папки не должно содержать разделитель пути. Иначе, например,
     * «Помещение п/этажа №1,2,3» превращалось во вложенные каталоги, а список
     * фото этого оборудования всегда был пуст.
     */
    private fun safeSegment(value: String): String {
        if (value.isNotEmpty() && value != "." && value != ".." &&
            value.none { it == '/' || it == '\\' || it == '\u0000' }
        ) return value
        return buildString {
            for (ch in value) {
                when (ch) {
                    '/' -> append("%2F")
                    '\\' -> append("%5C")
                    '\u0000' -> Unit
                    else -> append(ch)
                }
            }
        }.ifEmpty { "_" }
    }

    private fun migrateLegacyMediaDir(baseDir: File, equipment: String, targetDir: File) {
        if (safeSegment(equipment) == equipment) return
        val legacyDir = File(baseDir, equipment)
        if (!legacyDir.exists() || legacyDir.absolutePath == targetDir.absolutePath) return

        targetDir.mkdirs()
        legacyDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile) {
                val newFile = File(targetDir, oldFile.name)
                if (!newFile.exists()) {
                    if (!oldFile.renameTo(newFile)) {
                        oldFile.copyTo(newFile, overwrite = true)
                        oldFile.delete()
                    }
                } else if (oldFile.lastModified() > newFile.lastModified()) {
                    oldFile.copyTo(newFile, overwrite = true)
                    oldFile.delete()
                }
            }
        }

        // Удаляем опустевшие вложенные каталоги старого пути, не трогая baseDir.
        var dir: File? = legacyDir
        while (dir != null && dir.absolutePath != baseDir.absolutePath &&
            dir.absolutePath.startsWith(baseDir.absolutePath)
        ) {
            if (dir.isDirectory && dir.listFiles()?.isEmpty() == true) {
                val parent = dir.parentFile
                dir.delete()
                dir = parent
            } else {
                break
            }
        }
    }

    fun getMediaDir(inspectionId: String, equipment: String): File {
        val baseDir = File(mediaRoot, safeSegment(inspectionId))
        val dir = File(baseDir, safeSegment(equipment))
        if (!dir.exists()) {
            migrateLegacyMediaDir(baseDir, equipment, dir)
            if (!dir.exists()) dir.mkdirs()
        }
        return dir
    }

    private fun isPhotoFile(file: File): Boolean =
        file.isFile && file.extension.lowercase(Locale.getDefault()) in listOf("jpg", "jpeg", "png")

    private fun listPhotoFiles(dir: File): List<File> =
        dir.listFiles()?.filter(::isPhotoFile).orEmpty()

    fun getPhotos(inspectionId: String, equipment: String): List<Photo> {
        val dir = getMediaDir(inspectionId, equipment)
        return listPhotoFiles(dir)
            .mapNotNull { file ->
                // Пытаемся извлечь timestamp из имени файла или использовать дату файла
                val timestamp = extractTimestampFromFileName(file.name) ?: file.lastModified()
                Photo(fileName = file.name, timestamp = timestamp)
            }
            .sortedBy { it.timestamp }
    }

    fun getPhotoFiles(inspectionId: String, equipment: String): List<String> {
        return getPhotos(inspectionId, equipment).map { it.fileName }
    }

    private fun extractTimestampFromFileName(fileName: String): Long? {
        // Формат: IMG_20241225_143025.jpg или IMG_20241225_143025_123(_1).jpg
        val pattern = Regex("^IMG_(\\d{8})_(\\d{6})(?:_(\\d{3}))?(?:_\\d+)?\\.jpg$", RegexOption.IGNORE_CASE)
        val matchResult = pattern.find(fileName)
        return matchResult?.let {
            val dateStr = it.groupValues[1]
            val timeStr = it.groupValues[2]
            val millis = it.groupValues[3].toLongOrNull() ?: 0L
            try {
                val sdf = SimpleDateFormat("yyyyMMdd HHmmss", Locale.getDefault())
                sdf.parse("$dateStr $timeStr")?.time?.plus(millis)
            } catch (e: Exception) {
                null
            }
        }
    }

    fun addPhoto(inspectionId: String, equipment: String, fileName: String) {
        // Метод для совместимости, но лучше использовать savePhoto
    }

    fun savePhoto(inspectionId: String, equipment: String, sourceUri: android.net.Uri): Photo? {
        var target: File? = null
        return try {
            val inputStream = context.contentResolver.openInputStream(sourceUri) ?: return null
            val dir = getMediaDir(inspectionId, equipment)
            val timestamp = System.currentTimeMillis()
            val sdf = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.getDefault())
            val baseName = "IMG_${sdf.format(Date(timestamp))}"

            // Даже при совпадении миллисекунд (или часов) не перезаписываем другой снимок.
            var suffix = 0
            target = File(dir, "$baseName.jpg")
            while (target!!.exists()) {
                suffix++
                target = File(dir, "${baseName}_$suffix.jpg")
            }

            inputStream.use { input ->
                target!!.outputStream().use { output -> input.copyTo(output) }
            }
            Photo(fileName = target!!.name, timestamp = timestamp)
        } catch (e: Exception) {
            e.printStackTrace()
            target?.delete()
            null
        }
    }

    fun deletePhoto(inspectionId: String, equipment: String, fileName: String): Boolean {
        return try {
            File(getMediaDir(inspectionId, equipment), fileName).delete()
        } catch (e: Exception) { false }
    }

    fun deletePhotoByFileName(inspectionId: String, equipment: String, fileName: String): Boolean {
        return deletePhoto(inspectionId, equipment, fileName)
    }

    fun loadThumbnail(inspectionId: String, equipment: String, fileName: String): Bitmap? {
        val file = File(getMediaDir(inspectionId, equipment), fileName)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)?.let {
            Bitmap.createScaledBitmap(it, 200, 200, false)
        }
    }

    fun getFullPhotoPath(inspectionId: String, equipment: String, fileName: String): String {
        return File(getMediaDir(inspectionId, equipment), fileName).absolutePath
    }

    fun clearMediaForInspection(inspectionId: String) {
        val dir = File(mediaRoot, safeSegment(inspectionId))
        if (dir.exists()) dir.deleteRecursively()
    }

    fun hasPhotos(inspectionId: String, equipmentName: String): Boolean {
        return listPhotoFiles(getMediaDir(inspectionId, equipmentName)).isNotEmpty()
    }

    fun getPhotoCount(inspectionId: String, equipmentName: String): Int {
        return listPhotoFiles(getMediaDir(inspectionId, equipmentName)).size
    }
}
