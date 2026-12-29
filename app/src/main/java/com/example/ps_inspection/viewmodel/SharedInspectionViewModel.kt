package com.example.ps_inspection.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import com.example.ps_inspection.data.repositories.AutoSaveManager
import com.example.ps_inspection.data.repositories.CommentStorageManager
import com.example.ps_inspection.data.models.Comment
import com.example.ps_inspection.data.models.InspectionATGData
import com.example.ps_inspection.data.models.InspectionBuildingsData
import com.example.ps_inspection.data.models.InspectionORU220Data
import com.example.ps_inspection.data.models.InspectionORU35Data
import com.example.ps_inspection.data.models.InspectionORU500Data
import com.example.ps_inspection.data.repositories.InspectionArchiveData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.example.ps_inspection.data.services.WeatherService
import androidx.lifecycle.viewModelScope
import com.example.ps_inspection.data.services.WeatherData
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow
import com.example.ps_inspection.data.services.GoogleSheetsService
import java.util.UUID


class SharedInspectionViewModel : ViewModel() {

    /** true только в Activity просмотра архива: данные нельзя сохранять. */
    var isPreviewMode: Boolean = false
        private set

    /** Загружает архив в отдельный экземпляр ViewModel для read-only просмотра. */
    fun loadArchivePreview(archive: InspectionArchiveData) {
        isPreviewMode = true
        _oru35Data.value = archive.oru35
        _oru220Data.value = archive.oru220
        _atgData.value = archive.atg
        _oru500Data.value = archive.oru500
        _buildingsData.value = archive.buildings
        _outdoorTemp.value = archive.outdoorTemp
        markDataReady()
    }

    /** Становится true после завершения восстановления автосохранения в MainActivity. */
    var isDataReady: Boolean = false
        private set

    fun markDataReady() {
        isDataReady = true
    }

    // Позиция прокрутки каждого экрана осмотра. Живёт в Activity-scoped
    // ViewModel, поэтому переживает переход на другой экран и возврат.
    private val inspectionScrollPositions = mutableMapOf<String, Int>()

    fun rememberInspectionScroll(key: String, scrollY: Int) {
        inspectionScrollPositions[key] = scrollY.coerceAtLeast(0)
    }

    fun getInspectionScroll(key: String): Int = inspectionScrollPositions[key] ?: 0

    private val weatherService = WeatherService()
    private lateinit var sheetsService: GoogleSheetsService
    private lateinit var appContext: Context

    // Инициализация (вызвать из Activity)
    fun init(context: Context) {
        appContext = context.applicationContext
        sheetsService = GoogleSheetsService(appContext)
        Log.d("SharedViewModel", "GoogleSheetsService инициализирован")
    }

    // Переменная для хранения погоды
    private val _weatherData = MutableStateFlow<WeatherData?>(null)
    val weatherData: StateFlow<WeatherData?> = _weatherData

    // Функция получения погоды
    fun fetchWeather(latitude: Double, longitude: Double) {
        viewModelScope.launch {
            val weather = weatherService.getCurrentWeather(latitude, longitude)
            if (weather != null) {
                _weatherData.value = weather
            }
        }
    }

    // Данные для экрана ORU35
    private val _oru35Data = MutableStateFlow(InspectionORU35Data())
    val oru35Data: StateFlow<InspectionORU35Data> = _oru35Data

    // Данные для экрана ORU220
    private val _oru220Data = MutableStateFlow(InspectionORU220Data())
    val oru220Data: StateFlow<InspectionORU220Data> = _oru220Data

    // Данные для экрана АТГ
    private val _atgData = MutableStateFlow(InspectionATGData())
    val atgData: StateFlow<InspectionATGData> = _atgData

    // Данные для экрана Buildings
    private val _buildingsData = MutableStateFlow(InspectionBuildingsData())
    val buildingsData: StateFlow<InspectionBuildingsData> = _buildingsData

    // Данные для экрана ORU500
    private val _oru500Data = MutableStateFlow(InspectionORU500Data())
    val oru500Data: StateFlow<InspectionORU500Data> = _oru500Data

    // Хранилище комментариев
    private lateinit var commentStorage: CommentStorageManager

    // 🔒 Автосохранение
    private var autoSaveManager: AutoSaveManager? = null

    // ========== КОММЕНТАРИИ ДЛЯ АТГ ==========
    private val _atgComments = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    val atgComments: StateFlow<Map<String, List<Comment>>> = _atgComments

    // ========== КОММЕНТАРИИ ДЛЯ ОРУ-35 ==========
    private val _oru35Comments = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    val oru35Comments: StateFlow<Map<String, List<Comment>>> = _oru35Comments

    // ========== КОММЕНТАРИИ ДЛЯ ОРУ-220 ==========
    private val _oru220Comments = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    val oru220Comments: StateFlow<Map<String, List<Comment>>> = _oru220Comments

    // ========== КОММЕНТАРИИ ДЛЯ ОРУ-500 ==========
    private val _oru500Comments = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    val oru500Comments: StateFlow<Map<String, List<Comment>>> = _oru500Comments

    // ========== КОММЕНТАРИИ ДЛЯ BUILDINGS ==========
    private val _buildingsComments = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    val buildingsComments: StateFlow<Map<String, List<Comment>>> = _buildingsComments

    // 🔒 Приватный метод для автосохранения при КАЖДОМ изменении данных
    private fun autoSave() {
        if (isPreviewMode) return
        try {
            autoSaveManager?.saveAllData(
                _oru35Data.value,
                _oru220Data.value,
                _atgData.value,
                _oru500Data.value,
                _buildingsData.value,
                _outdoorTemp.value
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Функции обновления данных (теперь с автосохранением)
    fun updateORU35Data(update: InspectionORU35Data.() -> Unit) {
        val newData = _oru35Data.value.copy().apply(update)
        _oru35Data.value = newData
        autoSave()
    }

    fun updateORU220Data(update: InspectionORU220Data.() -> Unit) {
        val newData = _oru220Data.value.copy().apply(update)
        _oru220Data.value = newData
        autoSave()
    }

    fun updateATGData(update: InspectionATGData.() -> Unit) {
        val newData = _atgData.value.copy().apply(update)
        _atgData.value = newData
        autoSave()
    }

    fun updateBuildingsData(update: InspectionBuildingsData.() -> Unit) {
        val newData = _buildingsData.value.copy().apply(update)
        _buildingsData.value = newData
        autoSave()
    }

    fun updateORU500Data(update: InspectionORU500Data.() -> Unit) {
        val newData = _oru500Data.value.copy().apply(update)
        _oru500Data.value = newData
        autoSave()
    }

    // Инициализация
    fun initCommentStorage(context: Context) {
        commentStorage = CommentStorageManager(context)
        autoSaveManager = AutoSaveManager(context)
        loadAllComments()
    }

    private fun loadAllComments() {
        loadCommentsForPrefix("ATG")
        loadCommentsForPrefix("ORU35")
        loadCommentsForPrefix("ORU220")
        loadCommentsForPrefix("ORU500")
        loadCommentsForPrefix("BUILDINGS")
    }

    private fun commentsState(prefix: String): MutableStateFlow<Map<String, List<Comment>>> =
        when (prefix) {
            "ATG" -> _atgComments
            "ORU35" -> _oru35Comments
            "ORU220" -> _oru220Comments
            "ORU500" -> _oru500Comments
            "BUILDINGS" -> _buildingsComments
            else -> error("Неизвестный тип комментариев: $prefix")
        }

    private fun loadCommentsForPrefix(prefix: String) {
        val saved = commentStorage.loadAllComments()
        val active = saved.filterKeys { it.startsWith("${prefix}_") }
            .mapKeys { it.key.removePrefix("${prefix}_") }
            .mapValues { (_, comments) -> comments.sortedBy { it.timestamp } }
            .filterValues { it.isNotEmpty() }
        commentsState(prefix).value = active
    }

    /**
     * Timestamp остаётся временем создания. Для нового комментария берём время,
     * строго большее предыдущего, чтобы порядок был предсказуемым.
     * ID — случайный UUID: одинаковый текст двух разных комментариев не считается дублем.
     */
    private fun createCommentWithUniqueTimestamp(
        commentText: String,
        author: String,
        existing: List<Comment>
    ): Comment {
        val now = System.currentTimeMillis()
        val previousMax = existing.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE
        val uniqueTimestamp = if (now > previousMax) now else previousMax + 1
        return Comment(
            text = commentText,
            timestamp = uniqueTimestamp,
            author = author,
            id = UUID.randomUUID().toString(),
            updatedAt = uniqueTimestamp,
            syncedAt = null
        )
    }

    private fun addStoredComment(prefix: String, equipmentKey: String, commentText: String, author: String) {
        if (commentText.isBlank()) return
        val storageKey = "${prefix}_$equipmentKey"
        val allComments = commentStorage.loadAllComments().toMutableMap()
        val currentList = allComments[storageKey]?.toMutableList() ?: mutableListOf()
        currentList.add(createCommentWithUniqueTimestamp(commentText, author, currentList))
        allComments[storageKey] = currentList
        commentStorage.saveAllComments(allComments)
        loadCommentsForPrefix(prefix)
    }

    private fun removeStoredComment(prefix: String, equipmentKey: String, commentIndex: Int) {
        val storageKey = "${prefix}_$equipmentKey"
        val allComments = commentStorage.loadAllComments().toMutableMap()
        val currentList = allComments[storageKey]?.toMutableList() ?: return
        val target = currentList.sortedBy { it.timestamp }.getOrNull(commentIndex) ?: return
        val targetId = target.id ?: return

        currentList.removeAll { it.id == targetId }
        if (currentList.isEmpty()) allComments.remove(storageKey) else allComments[storageKey] = currentList

        // Удаление отправится на лист при следующем сохранении/синхронизации.
        // До этого pending-идентификатор не даст «Обновить с сервера» вернуть запись.
        commentStorage.addPendingDeleteId(targetId)
        commentStorage.saveAllComments(allComments)
        loadCommentsForPrefix(prefix)
    }

    private fun updateStoredComment(prefix: String, equipmentKey: String, commentIndex: Int, newText: String) {
        if (newText.isBlank()) return
        val storageKey = "${prefix}_$equipmentKey"
        val allComments = commentStorage.loadAllComments().toMutableMap()
        val currentList = allComments[storageKey]?.toMutableList() ?: return
        val target = currentList.sortedBy { it.timestamp }.getOrNull(commentIndex) ?: return
        val targetId = target.id ?: return
        if (target.text == newText) return

        val updatedAt = maxOf(System.currentTimeMillis(), target.effectiveUpdatedAt() + 1)
        val updated = target.copy(text = newText, updatedAt = updatedAt)
        val rawIndex = currentList.indexOfFirst { it.id == targetId }
        if (rawIndex < 0) return
        currentList[rawIndex] = updated
        allComments[storageKey] = currentList
        commentStorage.saveAllComments(allComments)
        loadCommentsForPrefix(prefix)
    }

    // Очистка (только когда пользователь ЯВНО хочет начать новый осмотр)
    fun clearAllData() {
        inspectionScrollPositions.clear()
        _oru35Data.value = InspectionORU35Data()
        _oru220Data.value = InspectionORU220Data()
        _atgData.value = InspectionATGData()
        _oru500Data.value = InspectionORU500Data()
        _buildingsData.value = InspectionBuildingsData()
        _outdoorTemp.value = ""
    }

    fun clearAllComments() {
        commentStorage.clearAllComments()
        loadAllComments()
    }

    // --- Фото АТГ ---
    fun addATGPhoto(fileName: String) {
        val currentList = _atgData.value.atgPhotoFiles.toMutableList()
        if (!currentList.contains(fileName)) {
            currentList.add(fileName)
            _atgData.value = _atgData.value.copy(atgPhotoFiles = currentList)
            autoSave()
        }
    }

    fun removeATGPhoto(fileName: String) {
        val currentList = _atgData.value.atgPhotoFiles.toMutableList()
        if (currentList.remove(fileName)) {
            _atgData.value = _atgData.value.copy(atgPhotoFiles = currentList)
            autoSave()
        }
    }

    // --- Фото ОРУ-35 ---
    fun addORU35Photo(fileName: String) {
        val currentList = _oru35Data.value.oru35PhotoFiles.toMutableList()
        if (!currentList.contains(fileName)) {
            currentList.add(fileName)
            _oru35Data.value = _oru35Data.value.copy(oru35PhotoFiles = currentList)
            autoSave()
        }
    }

    fun removeORU35Photo(fileName: String) {
        val currentList = _oru35Data.value.oru35PhotoFiles.toMutableList()
        if (currentList.remove(fileName)) {
            _oru35Data.value = _oru35Data.value.copy(oru35PhotoFiles = currentList)
            autoSave()
        }
    }

    // ========== КОММЕНТАРИИ (ОБЩИЕ ОПЕРАЦИИ ДЛЯ ВСЕХ РАЗДЕЛОВ) ==========
    fun addATGComment(equipmentKey: String, commentText: String, author: String = "") =
        addStoredComment("ATG", equipmentKey, commentText, author)

    fun removeATGComment(equipmentKey: String, commentIndex: Int) =
        removeStoredComment("ATG", equipmentKey, commentIndex)

    fun updateATGComment(equipmentKey: String, commentIndex: Int, newText: String) =
        updateStoredComment("ATG", equipmentKey, commentIndex, newText)

    fun addORU35Comment(equipmentKey: String, commentText: String, author: String = "") =
        addStoredComment("ORU35", equipmentKey, commentText, author)

    fun removeORU35Comment(equipmentKey: String, commentIndex: Int) =
        removeStoredComment("ORU35", equipmentKey, commentIndex)

    fun updateORU35Comment(equipmentKey: String, commentIndex: Int, newText: String) =
        updateStoredComment("ORU35", equipmentKey, commentIndex, newText)

    fun addORU220Comment(equipmentKey: String, commentText: String, author: String = "") =
        addStoredComment("ORU220", equipmentKey, commentText, author)

    fun removeORU220Comment(equipmentKey: String, commentIndex: Int) =
        removeStoredComment("ORU220", equipmentKey, commentIndex)

    fun updateORU220Comment(equipmentKey: String, commentIndex: Int, newText: String) =
        updateStoredComment("ORU220", equipmentKey, commentIndex, newText)

    fun addORU500Comment(equipmentKey: String, commentText: String, author: String = "") =
        addStoredComment("ORU500", equipmentKey, commentText, author)

    fun removeORU500Comment(equipmentKey: String, commentIndex: Int) =
        removeStoredComment("ORU500", equipmentKey, commentIndex)

    fun updateORU500Comment(equipmentKey: String, commentIndex: Int, newText: String) =
        updateStoredComment("ORU500", equipmentKey, commentIndex, newText)

    fun addBuildingsComment(equipmentKey: String, commentText: String, author: String = "") =
        addStoredComment("BUILDINGS", equipmentKey, commentText, author)

    fun removeBuildingsComment(equipmentKey: String, commentIndex: Int) =
        removeStoredComment("BUILDINGS", equipmentKey, commentIndex)

    fun updateBuildingsComment(equipmentKey: String, commentIndex: Int, newText: String) =
        updateStoredComment("BUILDINGS", equipmentKey, commentIndex, newText)

    private val _lastValues = MutableStateFlow<Map<String, String>>(emptyMap())
    val lastValues: StateFlow<Map<String, String>> = _lastValues.asStateFlow()

    fun loadLastValues(parameterKeys: List<String>) {
        viewModelScope.launch {
            val result = sheetsService.getLastValuesForParameters(parameterKeys)
            _lastValues.value = result
        }
    }

    private val _lastValuesFromSheets = MutableStateFlow<Map<String, String>>(emptyMap())
    val lastValuesFromSheets: StateFlow<Map<String, String>> = _lastValuesFromSheets.asStateFlow()

    fun loadLastValuesFromSheets(parameterKeys: List<String>) {
        viewModelScope.launch {
            // Не показываем подсказки от предыдущего открытого раздела, пока
            // не пришёл ответ для текущего набора параметров.
            _lastValuesFromSheets.value = emptyMap()
            val result = sheetsService.getLastValuesForParameters(parameterKeys)
            _lastValuesFromSheets.value = result
            Log.d("LastValues", "Загружено ${result.size} значений из Google Sheets")
        }
    }

    // Температура наружного воздуха
    private val _outdoorTemp = MutableStateFlow("")
    val outdoorTemp: StateFlow<String> = _outdoorTemp

    fun updateOutdoorTemp(temp: String) {
        _outdoorTemp.value = temp
        autoSave()
    }
}
