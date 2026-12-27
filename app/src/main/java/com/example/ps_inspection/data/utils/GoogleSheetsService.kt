package com.example.ps_inspection.data.services

import android.content.Context
import android.util.Log
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.sheets.v4.Sheets
import com.google.api.services.sheets.v4.model.*
import com.google.auth.http.HttpCredentialsAdapter
import com.google.auth.oauth2.GoogleCredentials
import com.example.ps_inspection.data.utils.CommentSheetCodec
import com.example.ps_inspection.data.utils.SheetComment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale


class GoogleSheetsService(private val context: Context) {

    companion object {
        private const val SPREADSHEET_ID = "1nLCzhELUrG2crhIzrBmCitXIGFJGf5Tl0PQuLNSy5cI"
        private const val SHEET_NAME = "Осмотры"
        private const val COMMENTS_SHEET_NAME = "Комментарии"  // 🔧 Новый лист
        private const val CREDENTIALS_FILE = "service_account.json"
        private const val CONNECT_TIMEOUT_MS = 30000
        private const val READ_TIMEOUT_MS = 30000
        private val EMPTY_HINT_VALUES = setOf("-", "○", "Выберите", "- - - -")
    }

    private fun getSheetsService(): Sheets {
        val credentials = GoogleCredentials.fromStream(
            context.assets.open(CREDENTIALS_FILE)
        ).createScoped(listOf("https://www.googleapis.com/auth/spreadsheets"))

        val httpTransport = GoogleNetHttpTransport.newTrustedTransport()
        val jsonFactory = GsonFactory.getDefaultInstance()

        val requestInitializer = HttpRequestInitializer { request ->
            val adapter = HttpCredentialsAdapter(credentials)
            adapter.initialize(request)
            request.connectTimeout = CONNECT_TIMEOUT_MS
            request.readTimeout = READ_TIMEOUT_MS
        }

        return Sheets.Builder(httpTransport, jsonFactory, requestInitializer)
            .setApplicationName("PS Inspection")
            .build()
    }

    // ========== ОСНОВНЫЕ ОСМОТРЫ ==========

    suspend fun uploadInspection(data: Map<String, String>): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val sheetsService = getSheetsService()
                val values = listOf(data.values.toList())
                val body = ValueRange().setValues(values)

                sheetsService.spreadsheets().values()
                    .append(SPREADSHEET_ID, "$SHEET_NAME!A:MP", body)
                    .setValueInputOption("RAW")
                    .execute()
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    suspend fun getAllInspections(): List<Map<String, String>>? {
        return withContext(Dispatchers.IO) {
            try {
                val sheetsService = getSheetsService()
                val result = sheetsService.spreadsheets().values()
                    .get(SPREADSHEET_ID, "$SHEET_NAME!A:MP")
                    .execute()

                val values = result.getValues() ?: return@withContext emptyList()
                if (values.isEmpty()) return@withContext emptyList()

                val headers = values[0].map { it.toString() }
                val data = values.drop(1).map { row ->
                    headers.mapIndexed { index, header ->
                        header to (row.getOrNull(index)?.toString() ?: "")
                    }.toMap()
                }
                data
            } catch (e: IOException) {
                Log.e("SHEETS_DEBUG", "Ошибка сети: ${e.message}", e)
                null
            } catch (e: Exception) {
                Log.e("SHEETS_DEBUG", "Ошибка загрузки", e)
                null
            }
        }
    }

    suspend fun deleteRow(rowIndex: Int): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val sheetsService = getSheetsService()
                val spreadsheet = sheetsService.spreadsheets().get(SPREADSHEET_ID).execute()
                val sheet = spreadsheet.sheets.firstOrNull { it.properties.title == SHEET_NAME }
                    ?: return@withContext false
                val sheetId = sheet.properties.sheetId

                val request = Request()
                    .setDeleteDimension(
                        DeleteDimensionRequest()
                            .setRange(
                                DimensionRange()
                                    .setSheetId(sheetId)
                                    .setDimension("ROWS")
                                    .setStartIndex(rowIndex)
                                    .setEndIndex(rowIndex + 1)
                            )
                    )

                val batchRequest = BatchUpdateSpreadsheetRequest()
                    .setRequests(listOf(request))

                sheetsService.spreadsheets().batchUpdate(SPREADSHEET_ID, batchRequest).execute()
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    // ========== КОММЕНТАРИИ (НОВЫЙ ЛИСТ) ==========

    /**
     * Отправляет комментарии на отдельный лист "Комментарии"
     */
    suspend fun uploadComments(commentsData: List<SheetComment>): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                Log.d("COMMENTS_DEBUG", "uploadComments: получено ${commentsData.size} записей")
                if (commentsData.isEmpty()) return@withContext true

                val sheetsService = getSheetsService()

                // Убеждаемся, что лист существует и имеет заголовки
                ensureCommentsSheetExists(sheetsService)

                // Пишем значения в явном порядке колонок, а не в порядке Map.values.
                val body = ValueRange().setValues(commentsData.map(CommentSheetCodec::toSheetRow))

                val response = sheetsService.spreadsheets().values()
                    .append(SPREADSHEET_ID, "$COMMENTS_SHEET_NAME!A:I", body)
                    .setValueInputOption("RAW")
                    .setInsertDataOption("INSERT_ROWS")
                    .execute()

                Log.d("COMMENTS_DEBUG", "Ответ от сервера: ${response.spreadsheetId}")
                Log.d("COMMENTS_DEBUG", "Отправлено ${commentsData.size} комментариев")
                true
            } catch (e: Exception) {
                Log.e("COMMENTS_DEBUG", "Ошибка отправки комментариев: ${e.message}", e)
                e.printStackTrace()
                false
            }
        }
    }

    /**
     * Загружает все комментарии с листа "Комментарии"
     */
    suspend fun getAllComments(): List<SheetComment>? {
        return withContext(Dispatchers.IO) {
            try {
                val sheetsService = getSheetsService()

                // Заодно переводит старый формат листа на актуальный (ID/UpdatedAt).
                ensureCommentsSheetExists(sheetsService)

                val result = sheetsService.spreadsheets().values()
                    .get(SPREADSHEET_ID, CommentSheetCodec.COMMENTS_RANGE)
                    .execute()

                val values = result.getValues()
                    ?.map { row -> row.map { cell -> cell?.toString() ?: "" } }
                    ?: return@withContext emptyList()
                if (values.size < 2) return@withContext emptyList()

                val data = CommentSheetCodec.parseSheetValues(values)
                Log.d("COMMENTS_DEBUG", "Загружено ${data.size} комментариев")
                data
            } catch (e: Exception) {
                Log.e("COMMENTS_DEBUG", "Ошибка загрузки комментариев", e)
                null
            }
        }
    }

    /**
     * Полностью приводит лист «Комментарии» к нужному состоянию.
     * Используется после сверки локальных и серверных комментариев: так одной
     * операцией применяются новые записи, правки и удаления, и на листе не
     * остаётся устаревших строк.
     */
    suspend fun replaceComments(commentsData: List<SheetComment>): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val sheetsService = getSheetsService()
                ensureCommentsSheetExists(sheetsService)

                val matrix = CommentSheetCodec.toSheetMatrix(commentsData)
                val lastRow = matrix.size
                val body = ValueRange().setValues(matrix)
                sheetsService.spreadsheets().values()
                    .update(SPREADSHEET_ID, "$COMMENTS_SHEET_NAME!A1:I$lastRow", body)
                    .setValueInputOption("RAW")
                    .execute()

                // Убираем строки, оставшиеся ниже нового списка (например, после удаления).
                sheetsService.spreadsheets().values()
                    .clear(
                        SPREADSHEET_ID,
                        "'$COMMENTS_SHEET_NAME'!A${lastRow + 1}:Z",
                        ClearValuesRequest()
                    )
                    .execute()

                Log.d("COMMENTS_DEBUG", "Лист комментариев синхронизирован: ${commentsData.size} строк")
                true
            } catch (e: Exception) {
                Log.e("COMMENTS_DEBUG", "Ошибка синхронизации листа комментариев", e)
                false
            }
        }
    }

    /**
     * Удаляет комментарии для конкретного осмотра (по дате и времени)
     */
    suspend fun deleteCommentsByDateTime(date: String, time: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val allComments = getAllComments() ?: return@withContext false

                // Находим индексы строк для удаления
                val indicesToDelete = mutableListOf<Int>()
                allComments.forEachIndexed { index, comment ->
                    if (comment.date == date && comment.time == time) {
                        indicesToDelete.add(index + 1) // +1 потому что первая строка - заголовки
                    }
                }

                if (indicesToDelete.isEmpty()) return@withContext false

                // Удаляем с конца, чтобы индексы не сбивались
                indicesToDelete.sortedDescending().forEach { rowIndex ->
                    deleteCommentRow(rowIndex)
                }

                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    /**
     * Удаляет строку из листа комментариев
     */
    private suspend fun deleteCommentRow(rowIndex: Int) {
        withContext(Dispatchers.IO) {
            try {
                val sheetsService = getSheetsService()
                val spreadsheet = sheetsService.spreadsheets().get(SPREADSHEET_ID).execute()
                val sheet = spreadsheet.sheets.firstOrNull {
                    it.properties.title == COMMENTS_SHEET_NAME
                } ?: return@withContext
                val sheetId = sheet.properties.sheetId

                val request = Request()
                    .setDeleteDimension(
                        DeleteDimensionRequest()
                            .setRange(
                                DimensionRange()
                                    .setSheetId(sheetId)
                                    .setDimension("ROWS")
                                    .setStartIndex(rowIndex)
                                    .setEndIndex(rowIndex + 1)
                            )
                    )

                val batchRequest = BatchUpdateSpreadsheetRequest()
                    .setRequests(listOf(request))

                sheetsService.spreadsheets().batchUpdate(SPREADSHEET_ID, batchRequest).execute()
            } catch (e: Exception) {
                Log.e("COMMENTS_DEBUG", "Ошибка удаления строки $rowIndex", e)
            }
        }
    }

    /**
     * Создаёт лист «Комментарии» или переводит старый лист
     * (с одной колонкой «Дата создания») на формат с отдельными «Дата» и «Время».
     */
    private suspend fun ensureCommentsSheetExists(sheetsService: Sheets) {
        try {
            val spreadsheet = sheetsService.spreadsheets().get(SPREADSHEET_ID).execute()
            val commentsSheet = spreadsheet.sheets.firstOrNull {
                it.properties.title == COMMENTS_SHEET_NAME
            }

            if (commentsSheet == null) {
                Log.d("COMMENTS_DEBUG", "Создаю лист Комментарии...")

                val addSheetRequest = Request()
                    .setAddSheet(
                        AddSheetRequest()
                            .setProperties(
                                SheetProperties()
                                    .setTitle(COMMENTS_SHEET_NAME)
                            )
                    )

                val batchRequest = BatchUpdateSpreadsheetRequest()
                    .setRequests(listOf(addSheetRequest))

                sheetsService.spreadsheets().batchUpdate(SPREADSHEET_ID, batchRequest).execute()

                // 🔧 Небольшая задержка чтобы лист точно создался
                kotlinx.coroutines.delay(500)

                val body = ValueRange().setValues(listOf(CommentSheetCodec.HEADERS))

                sheetsService.spreadsheets().values()
                    .update(SPREADSHEET_ID, "$COMMENTS_SHEET_NAME!A1:I1", body)
                    .setValueInputOption("RAW")
                    .execute()

                Log.d("COMMENTS_DEBUG", "Лист Комментарии создан с заголовками")
                return
            }

            val headerValues = sheetsService.spreadsheets().values()
                .get(SPREADSHEET_ID, CommentSheetCodec.HEADER_RANGE)
                .execute()
                .getValues()
                ?.firstOrNull()
                ?.map { cell -> cell?.toString() ?: "" }
                .orEmpty()
            val headerIsCurrent = headerValues.map {
                CommentSheetCodec.normalize(it).lowercase()
            } == CommentSheetCodec.HEADERS.map { it.lowercase() }
            if (headerIsCurrent) return

            val allValues = sheetsService.spreadsheets().values()
                .get(SPREADSHEET_ID, CommentSheetCodec.COMMENTS_RANGE)
                .execute()
                .getValues()
                .orEmpty()
                .map { row -> row.map { cell -> cell?.toString() ?: "" } }
            val records = CommentSheetCodec.parseSheetValues(allValues)

            if (records.isEmpty() && allValues.drop(1).any { row -> row.any { it.isNotBlank() } }) {
                // Не рискуем перезаписать неизвестный формат листа.
                Log.e("COMMENTS_DEBUG", "Неизвестный формат листа «Комментарии» — миграция отменена")
                return
            }

            Log.d("COMMENTS_DEBUG", "Перевожу лист «Комментарии» на формат Дата/Время (${records.size} строк)")
            val matrix = CommentSheetCodec.toSheetMatrix(records)
            sheetsService.spreadsheets().values()
                .clear(SPREADSHEET_ID, CommentSheetCodec.COMMENTS_RANGE, ClearValuesRequest())
                .execute()
            sheetsService.spreadsheets().values()
                .update(SPREADSHEET_ID, "$COMMENTS_SHEET_NAME!A1", ValueRange().setValues(matrix))
                .setValueInputOption("RAW")
                .execute()
            Log.d("COMMENTS_DEBUG", "Лист «Комментарии» переведён на новый формат")
        } catch (e: Exception) {
            Log.e("COMMENTS_DEBUG", "Ошибка создания листа комментариев", e)
            throw e
        }
    }

    /**
     * Удаляет все строки комментариев (оставляет только заголовки)
     */
    suspend fun clearAllComments(): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val allComments = getAllComments() ?: return@withContext false
                if (allComments.isEmpty()) return@withContext true

                // Удаляем все строки кроме заголовка (индексы 1..n)
                for (i in allComments.size downTo 1) {
                    deleteCommentRow(i)
                    kotlinx.coroutines.delay(100) // Небольшая задержка между запросами
                }
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    suspend fun getLastValuesForParameters(parameterKeys: List<String>): Map<String, String> {
        return withContext(Dispatchers.IO) {
            try {
                val allData = getAllInspections()
                if (allData.isNullOrEmpty()) return@withContext emptyMap()

                // Сравниваем настоящие даты, а не строки: иначе «31.12.2025»
                // считалось бы позже «01.01.2026». Для каждого показателя ищем
                // последнее непустое значение: в последнем осмотре поле могло
                // быть не заполнено, но подсказка всё равно должна работать.
                val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                    .apply { isLenient = false }
                data class DatedRow(val timestamp: Long, val index: Int, val row: Map<String, String>)
                val datedRows = allData.mapIndexedNotNull { index, row ->
                    val timestamp = try {
                        dateFormat.parse("${row["Дата"] ?: ""} ${row["Время"] ?: ""}")?.time
                    } catch (_: Exception) {
                        null
                    } ?: return@mapIndexedNotNull null
                    DatedRow(timestamp, index, row)
                }
                if (datedRows.isEmpty()) return@withContext emptyMap()
                val newestFirst = datedRows.sortedWith(
                    compareByDescending<DatedRow> { it.timestamp }.thenByDescending { it.index }
                )

                val result = mutableMapOf<String, String>()
                val remaining = parameterKeys.distinct().toMutableSet()
                for (dated in newestFirst) {
                    val iterator = remaining.iterator()
                    while (iterator.hasNext()) {
                        val key = iterator.next()
                        val value = dated.row[key]?.trim()
                        if (!value.isNullOrBlank() && value !in EMPTY_HINT_VALUES) {
                            result[key] = value
                            iterator.remove()
                        }
                    }
                    if (remaining.isEmpty()) break
                }
                result
            } catch (e: Exception) {
                e.printStackTrace()
                emptyMap()
            }
        }
    }
}
