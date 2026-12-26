package com.example.ps_inspection.data.repositories

import android.content.Context
import com.example.ps_inspection.data.models.Comment
import com.example.ps_inspection.data.utils.CommentSheetCodec
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class CommentStorageManager(context: Context) {

    private val appContext = context.applicationContext
    private val gson = Gson()
    private val commentsFile: File = File(appContext.filesDir, "comments_data.json")
    private val storagePrefs = appContext.getSharedPreferences("comments_storage_prefs", Context.MODE_PRIVATE)
    private val syncPrefs = appContext.getSharedPreferences("comments_sync_prefs", Context.MODE_PRIVATE)

    private val OLD_PREFS_NAME = "comments_prefs"
    private val OLD_KEY_COMMENTS = "equipment_comments"
    private val NEW_PREFS_NAME = "comments_prefs_v2"
    private val NEW_KEY_COMMENTS = "equipment_comments"
    private val KEY_MIGRATION_DONE = "legacy_migration_done"
    private val KEY_PENDING_DELETE_IDS = "pending_delete_ids"

    init {
        // Миграция старых комментариев из SharedPreferences выполняется один раз.
        // Без флага после «Сброса комментариев» удалённый файл создавался заново из
        // старых prefs, и комментарии «воскресали».
        if (!storagePrefs.getBoolean(KEY_MIGRATION_DONE, false)) {
            migrateFromPreferences(appContext)
            storagePrefs.edit().putBoolean(KEY_MIGRATION_DONE, true).apply()
        }
    }

    private fun migrateFromPreferences(context: Context) {
        // Если файл уже существует, миграция не нужна
        if (commentsFile.exists()) return

        var oldComments: Map<String, List<Comment>>? = null

        // Пробуем из новой версии SharedPreferences (v2)
        val newPrefs = context.getSharedPreferences(NEW_PREFS_NAME, Context.MODE_PRIVATE)
        val newJson = newPrefs.getString(NEW_KEY_COMMENTS, null)

        if (!newJson.isNullOrEmpty()) {
            try {
                val type = object : TypeToken<Map<String, List<Comment>>>() {}.type
                oldComments = gson.fromJson(newJson, type)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Если нет, пробуем из старой версии SharedPreferences
        if (oldComments == null || oldComments.isEmpty()) {
            val oldPrefs = context.getSharedPreferences(OLD_PREFS_NAME, Context.MODE_PRIVATE)
            val oldJson = oldPrefs.getString(OLD_KEY_COMMENTS, null)

            if (!oldJson.isNullOrEmpty()) {
                try {
                    val type = object : TypeToken<Map<String, List<String>>>() {}.type
                    val oldMap: Map<String, List<String>> = gson.fromJson(oldJson, type)
                    oldComments = oldMap.mapValues { (_, strings) ->
                        strings.map { Comment(text = it) }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        // Сохраняем в файл, если есть данные
        if (!oldComments.isNullOrEmpty()) {
            saveAllComments(oldComments)
        }
    }

    fun addComment(equipmentName: String, commentText: String, author: String = "") {
        val all = loadAllComments().toMutableMap()
        val current = all[equipmentName]?.toMutableList() ?: mutableListOf()
        current.add(Comment(text = commentText, author = author))
        all[equipmentName] = current
        saveAllComments(all)
    }

    fun saveAllComments(comments: Map<String, List<Comment>>) {
        try {
            // Перед записью гарантируем наличие стабильных ID/updatedAt.
            val normalized = CommentSheetCodec.normalizeLocalStorage(comments)
            val json = gson.toJson(normalized)
            val tmpFile = File(commentsFile.parentFile, "${commentsFile.name}.tmp")
            tmpFile.writeText(json)
            try {
                Files.move(
                    tmpFile.toPath(),
                    commentsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    commentsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadAllComments(): Map<String, List<Comment>> {
        return try {
            if (!commentsFile.exists()) return emptyMap()
            val json = commentsFile.readText()
            val type = object : TypeToken<Map<String, List<Comment>>>() {}.type
            val raw: Map<String, List<Comment>> = gson.fromJson(json, type) ?: emptyMap()
            val normalized = CommentSheetCodec.normalizeLocalStorage(raw)
            if (normalized != raw) {
                saveAllComments(normalized)
            }
            normalized
        } catch (e: Exception) {
            e.printStackTrace()
            emptyMap()
        }
    }

    fun getComments(equipmentName: String): List<Comment> {
        return loadAllComments()[equipmentName] ?: emptyList()
    }

    fun addComment(equipmentName: String, commentText: String) {
        val all = loadAllComments().toMutableMap()
        val current = all[equipmentName]?.toMutableList() ?: mutableListOf()
        current.add(Comment(text = commentText))
        all[equipmentName] = current
        saveAllComments(all)
    }

    fun removeComment(equipmentName: String, index: Int) {
        val all = loadAllComments().toMutableMap()
        val current = all[equipmentName]?.toMutableList() ?: return
        if (index in current.indices) {
            current.removeAt(index)
            if (current.isEmpty()) {
                all.remove(equipmentName)
            } else {
                all[equipmentName] = current
            }
            saveAllComments(all)
        }
    }

    fun updateComment(equipmentName: String, index: Int, newText: String) {
        val all = loadAllComments().toMutableMap()
        val current = all[equipmentName]?.toMutableList() ?: return
        if (index in current.indices) {
            val oldComment = current[index]
            current[index] = oldComment.copy(text = newText)
            all[equipmentName] = current
            saveAllComments(all)
        }
    }

    fun clearAllComments() {
        commentsFile.delete()
        File(commentsFile.parentFile, "${commentsFile.name}.tmp").delete()
        appContext.getSharedPreferences(OLD_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(OLD_KEY_COMMENTS).apply()
        appContext.getSharedPreferences(NEW_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(NEW_KEY_COMMENTS).apply()
        storagePrefs.edit().putBoolean(KEY_MIGRATION_DONE, true).apply()
        // Локальный сброс не должен превращаться в удаление серверных комментариев.
        syncPrefs.edit().remove(KEY_PENDING_DELETE_IDS).apply()
    }

    fun getPendingDeleteIds(): Set<String> =
        syncPrefs.getStringSet(KEY_PENDING_DELETE_IDS, emptySet())?.toSet() ?: emptySet()

    fun addPendingDeleteId(id: String) {
        val pending = getPendingDeleteIds().toMutableSet()
        if (pending.add(id)) {
            syncPrefs.edit().putStringSet(KEY_PENDING_DELETE_IDS, pending).apply()
        }
    }

    fun setPendingDeleteIds(ids: Set<String>) {
        if (ids.isEmpty()) {
            syncPrefs.edit().remove(KEY_PENDING_DELETE_IDS).apply()
        } else {
            syncPrefs.edit().putStringSet(KEY_PENDING_DELETE_IDS, ids.toSet()).apply()
        }
    }
}
