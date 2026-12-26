package com.example.ps_inspection.data.utils

import com.example.ps_inspection.data.models.Comment
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Одна строка листа «Комментарии».
 *
 * [id] — стабильный идентификатор комментария. Он не меняется при правке текста
 * и не зависит от позиции строки в таблице.
 * [updatedAt] — время последнего изменения (создание/правка). По нему при
 * синхронизации выбирается более свежая версия записи.
 */
data class SheetComment(
    val section: String,
    val equipment: String,
    val text: String,
    val date: String,
    val time: String,
    val author: String,
    val timestamp: Long,
    val id: String,
    val updatedAt: Long
) {
    fun identityKey(): String = id
}

/**
 * Единый формат листа «Комментарии» и операции его чтения/записи.
 *
 * Актуальный формат:
 * Секция | Оборудование | Комментарий | Дата | Время | Автор | Timestamp | ID | UpdatedAt.
 *
 * Старые форматы (с одной колонкой «Дата создания», без ID/UpdatedAt) читаются:
 * дата/время разделяются, а старым записям детерминированно выдаётся ID —
 * тот же самый, что и при нормализации локального хранилища.
 */
object CommentSheetCodec {

    const val COMMENTS_SHEET_NAME = "Комментарии"
    const val COMMENTS_RANGE = "'$COMMENTS_SHEET_NAME'!A:Z"
    const val HEADER_RANGE = "'$COMMENTS_SHEET_NAME'!A1:Z1"

    val HEADERS = listOf(
        "Секция",
        "Оборудование",
        "Комментарий",
        "Дата",
        "Время",
        "Автор",
        "Timestamp",
        "ID",
        "UpdatedAt"
    )

    val SECTION_TO_PREFIX: Map<String, String> = linkedMapOf(
        "ОРУ-35" to "ORU35",
        "ОРУ-220" to "ORU220",
        "ОРУ-500" to "ORU500",
        "АТГ" to "ATG",
        "Здания" to "BUILDINGS"
    )

    private val PREFIX_TO_SECTION: Map<String, String> =
        SECTION_TO_PREFIX.entries.associate { (section, prefix) -> prefix to section }

    /** Разделитель для составного ключа. В пользовательском тексте он не встречается. */
    private const val KEY_SEPARATOR = "\u001F"

    fun prefixForSection(section: String): String? =
        SECTION_TO_PREFIX[normalize(section)]

    fun sectionForPrefix(prefix: String): String? = PREFIX_TO_SECTION[prefix]

    /**
     * Ключ локального хранилища имеет вид ORU35_ТТ-35 2ТСН, ATG_2 АТГ ф.С и т.п.
     */
    fun sectionForStorageKey(storageKey: String): String? {
        val prefix = storageKey.substringBefore('_', missingDelimiterValue = "")
        return sectionForPrefix(prefix)
    }

    fun equipmentFromStorageKey(storageKey: String): String =
        storageKey.substringAfter('_', missingDelimiterValue = "")

    fun storageKey(section: String, equipment: String): String? {
        val prefix = prefixForSection(section) ?: return null
        return "${prefix}_$equipment"
    }

    fun normalize(value: String?): String =
        value.orEmpty().replace('\u00A0', ' ').replace("\r\n", "\n").trim()

    /**
     * Детерминированный ID для записей старого формата, в которых ID ещё не было.
     * Одинаково вычисляется для локальной копии и строки листа.
     */
    fun legacyCommentId(
        section: String,
        equipment: String,
        timestamp: Long,
        text: String,
        author: String?
    ): String {
        val payload = listOf(
            normalize(section),
            normalize(equipment),
            timestamp.toString(),
            normalize(text),
            normalize(author)
        ).joinToString(KEY_SEPARATOR)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "legacy-${hex.take(24)}"
    }

    fun resolveCommentId(section: String, equipment: String, comment: Comment): String {
        val existing = comment.id
        if (!existing.isNullOrBlank()) return existing
        return legacyCommentId(section, equipment, comment.timestamp, comment.text, comment.author)
    }

    fun formatDate(timestamp: Long): String =
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(timestamp))

    fun formatTime(timestamp: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

    fun toSheetRecord(
        section: String,
        equipment: String,
        comment: Comment,
        fallbackAuthor: String = ""
    ): SheetComment = SheetComment(
        section = normalize(section),
        equipment = normalize(equipment),
        text = normalize(comment.text),
        date = formatDate(comment.timestamp),
        time = formatTime(comment.timestamp),
        author = normalize(comment.author?.takeIf { it.isNotBlank() } ?: fallbackAuthor),
        timestamp = comment.timestamp,
        id = resolveCommentId(section, equipment, comment),
        updatedAt = comment.updatedAt ?: comment.timestamp
    )

    fun toSheetRow(record: SheetComment): List<String> = listOf(
        record.section,
        record.equipment,
        record.text,
        record.date,
        record.time,
        record.author,
        record.timestamp.toString(),
        record.id,
        record.updatedAt.toString()
    )

    fun toSheetMatrix(records: List<SheetComment>): List<List<String>> =
        listOf(HEADERS) + records.map(::toSheetRow)

    /**
     * Приводит локальное хранилище к актуальному виду: выдаёт ID старым записям,
     * заполняет updatedAt, убирает дубли по ID и нормализует текст/автора.
     */
    fun normalizeLocalStorage(
        allComments: Map<String, List<Comment>>
    ): Map<String, List<Comment>> {
        val buckets = linkedMapOf<String, LinkedHashMap<String, Comment>>()

        for ((storageKey, comments) in allComments) {
            val section = sectionForStorageKey(storageKey) ?: continue
            val equipment = equipmentFromStorageKey(storageKey)
            for (comment in comments) {
                if (comment.text.isBlank()) continue
                val id = resolveCommentId(section, equipment, comment)
                val normalized = comment.copy(
                    text = normalize(comment.text),
                    author = comment.author?.let(::normalize),
                    id = id,
                    updatedAt = comment.updatedAt ?: comment.timestamp
                )
                val current = buckets.getOrPut(storageKey) { linkedMapOf() }[id]
                if (shouldReplace(current, normalized)) {
                    buckets.getValue(storageKey)[id] = normalized
                }
            }
        }

        return buckets.mapValues { (_, byId) -> byId.values.sortedBy { it.timestamp } }
    }

    private fun shouldReplace(current: Comment?, candidate: Comment): Boolean {
        if (current == null) return true
        val currentUpdated = current.updatedAt ?: current.timestamp
        val candidateUpdated = candidate.updatedAt ?: candidate.timestamp
        if (candidateUpdated != currentUpdated) return candidateUpdated > currentUpdated
        // При равной версии уже синхронизированная запись предпочтительнее.
        return current.syncedAt == null && candidate.syncedAt != null
    }

    /**
     * Сохраняет все локальные комментарии в виде строк серверного формата.
     * Ключи с неизвестным префиксом пропускаются.
     */
    fun recordsFromLocalStorage(
        allComments: Map<String, List<Comment>>,
        fallbackAuthor: String = ""
    ): List<SheetComment> {
        val result = mutableListOf<SheetComment>()
        for ((storageKey, comments) in allComments) {
            val section = sectionForStorageKey(storageKey) ?: continue
            val equipment = equipmentFromStorageKey(storageKey)
            for (comment in comments) {
                if (comment.text.isBlank()) continue
                result += toSheetRecord(section, equipment, comment, fallbackAuthor)
            }
        }
        return result
    }

    /**
     * Сверяет локальные комментарии с серверными с учётом правок и удалений.
     *
     * Правила:
     *  - более свежая локальная правка (updatedAt больше серверного) побеждает;
     *  - локальные удаления ждут отправки в [pendingDeleteIds] и скрывают серверную строку;
     *  - если уже синхронизированная запись исчезла с сервера — она удалена на другом устройстве;
     *  - новая локальная запись (syncedAt == null), которой ещё нет на сервере, сохраняется.
     */
    fun reconcileLocalWithServer(
        local: Map<String, List<Comment>>,
        server: List<SheetComment>,
        pendingDeleteIds: Set<String> = emptySet()
    ): Map<String, List<Comment>> {
        val normalizedLocal = normalizeLocalStorage(local)

        val localById = mutableMapOf<String, Pair<String, Comment>>()
        for ((storageKey, comments) in normalizedLocal) {
            for (comment in comments) {
                val id = comment.id ?: continue
                localById[id] = storageKey to comment
            }
        }

        // На случай дублей ID на листе берём самую свежую версию.
        val serverById = linkedMapOf<String, SheetComment>()
        for (record in server) {
            val id = record.id.ifBlank {
                legacyCommentId(
                    record.section, record.equipment, record.timestamp, record.text, record.author
                )
            }
            val normalized = record.copy(id = id)
            val current = serverById[id]
            if (current == null || normalized.updatedAt >= current.updatedAt) {
                serverById[id] = normalized
            }
        }

        val result = linkedMapOf<String, MutableList<Comment>>()
        fun put(storageKey: String, comment: Comment) {
            result.getOrPut(storageKey) { mutableListOf() }.add(comment)
        }

        fun fromServer(record: SheetComment) = Comment(
            text = normalize(record.text),
            timestamp = record.timestamp,
            author = record.author.takeIf { it.isNotBlank() },
            id = record.id,
            updatedAt = record.updatedAt,
            syncedAt = record.updatedAt
        )

        for (record in serverById.values) {
            if (record.id in pendingDeleteIds) continue
            val localEntry = localById.remove(record.id)
            if (localEntry == null) {
                val storageKey = storageKey(record.section, record.equipment) ?: continue
                put(storageKey, fromServer(record))
                continue
            }

            val (storageKey, localComment) = localEntry
            val localUpdated = localComment.updatedAt ?: localComment.timestamp
            val hasUnsyncedEdit = localComment.syncedAt != localUpdated
            if (hasUnsyncedEdit && localUpdated > record.updatedAt) {
                put(storageKey, localComment)
            } else {
                put(storageKey, fromServer(record))
            }
        }

        for ((_, entry) in localById) {
            val (storageKey, localComment) = entry
            val id = localComment.id ?: continue
            if (id in pendingDeleteIds) continue
            // Запись уже когда-то была на сервере, а теперь исчезла — это удаление.
            if (localComment.syncedAt != null) continue
            // Новая локальная запись, ещё не отправленная на сервер.
            put(storageKey, localComment)
        }

        return result.mapValues { (_, comments) -> comments.sortedBy { it.timestamp } }
    }

    /**
     * Читает строки листа (включая строку заголовков). Поддерживает все прошлые
     * форматы: с одной колонкой «Дата создания» и без ID/UpdatedAt.
     * Некорректные/пустые строки пропускаются.
     */
    fun parseSheetValues(values: List<List<String>>): List<SheetComment> {
        if (values.isEmpty()) return emptyList()

        val headers = values.first().map { normalize(it).lowercase(Locale.ROOT) }
        fun headerIndex(vararg names: String): Int =
            headers.indexOfFirst { it in names }

        val sectionIdx = headerIndex("секция")
        val equipmentIdx = headerIndex("оборудование")
        val textIdx = headerIndex("комментарий")
        val dateIdx = headerIndex("дата", "дата создания")
        val timeIdx = headerIndex("время")
        val authorIdx = headerIndex("автор")
        val timestampIdx = headerIndex("timestamp")
        val idIdx = headerIndex("id")
        val updatedAtIdx = headerIndex("updatedat")

        // Без этих колонок это не лист комментариев — не пытаемся угадывать.
        if (sectionIdx < 0 || equipmentIdx < 0 || textIdx < 0) return emptyList()

        val result = mutableListOf<SheetComment>()
        for (row in values.drop(1)) {
            fun cell(index: Int): String =
                if (index in row.indices) normalize(row[index]) else ""

            val section = cell(sectionIdx)
            val equipment = cell(equipmentIdx)
            val text = cell(textIdx)
            if (section.isBlank() && equipment.isBlank() && text.isBlank()) continue
            if (section.isBlank() || equipment.isBlank() || text.isBlank()) continue
            if (prefixForSection(section) == null) continue

            var date = if (dateIdx >= 0) cell(dateIdx) else ""
            var time = if (timeIdx >= 0) cell(timeIdx) else ""
            if (time.isBlank() && date.indexOf(' ') > 0) {
                val parts = date.split(Regex("\\s+"), limit = 2)
                date = parts[0]
                time = parts.getOrElse(1) { "" }
            }

            val timestamp = if (timestampIdx >= 0) {
                cell(timestampIdx).toLongOrNull()
            } else null

            // Строку без времени создания нельзя надёжно дедуплицировать.
            // Лучше её пропустить, чем каждый раз назначать ей новое «сейчас».
            val resolvedTimestamp = timestamp ?: parseDateTimeToTimestamp(date, time) ?: continue

            if (date.isBlank() || time.isBlank()) {
                date = formatDate(resolvedTimestamp)
                time = formatTime(resolvedTimestamp)
            }

            val author = if (authorIdx >= 0) cell(authorIdx) else ""
            val id = (if (idIdx >= 0) cell(idIdx) else "").ifBlank {
                legacyCommentId(section, equipment, resolvedTimestamp, text, author)
            }
            val updatedAt = (if (updatedAtIdx >= 0) cell(updatedAtIdx).toLongOrNull() else null)
                ?: resolvedTimestamp

            result += SheetComment(
                section = section,
                equipment = equipment,
                text = text,
                date = date,
                time = time,
                author = author,
                timestamp = resolvedTimestamp,
                id = id,
                updatedAt = updatedAt
            )
        }
        return result
    }

    private fun parseDateTimeToTimestamp(date: String, time: String): Long? {
        if (date.isBlank()) return null
        val raw = if (time.isBlank()) date else "$date $time"
        val patterns = listOf("dd.MM.yyyy HH:mm:ss", "dd.MM.yyyy HH:mm", "dd.MM.yyyy")
        for (pattern in patterns) {
            try {
                val format = SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }
                val parsed = format.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // пробуем следующий формат
            }
        }
        return null
    }
}
