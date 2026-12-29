package com.example.ps_inspection.ui.fragments.inspections

import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.ps_inspection.R
import com.example.ps_inspection.data.models.Comment
import com.example.ps_inspection.data.models.InspectionBuildingsData
import com.example.ps_inspection.data.repositories.InspectionMediaManager
import com.example.ps_inspection.data.repositories.LastInspectionManager
import com.example.ps_inspection.viewmodel.SharedInspectionViewModel
import com.example.ps_inspection.ui.fragments.dialogs.CommentsDialogFragment
import com.example.ps_inspection.ui.fragments.dialogs.MediaDialogFragment
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class InspectionBuildings : Fragment() {

    private var _rootView: View? = null
    private val rootView get() = _rootView!!

    private val sharedViewModel: SharedInspectionViewModel by activityViewModels()
    private lateinit var mediaManager: InspectionMediaManager

    private val lastInspectionManager: LastInspectionManager by lazy {
        LastInspectionManager(requireContext())
    }

    private var isUpdatingUIFromViewModel = false

    private val commentButtons = mutableMapOf<ImageButton, String>()
    private val mediaButtons = mutableMapOf<ImageButton, String>()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _rootView = inflater.inflate(R.layout.fragment_inspection_buildings, container, false)
        mediaManager = InspectionMediaManager(requireContext())
        return rootView
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewLifecycleOwner.lifecycleScope.launch {
            sharedViewModel.buildingsData.collectLatest { data ->
                updateUIFromData(data)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            sharedViewModel.buildingsComments.collectLatest { comments ->
                updateCommentButtonsState(comments)
            }
        }

        setupInputListeners()
        setupMediaButtons()
        updatePhotoButtonsState()
        refreshAllStates()
        setupPreviousValueHints()

        view.findViewById<android.widget.ScrollView>(R.id.inspectionScroll)
            .bindRememberedScroll(sharedViewModel, "buildings")
    }

    private fun setupMediaButtons() {
        val inspectionId = "current_inspection"

        registerMediaButton(findImageButton(R.id.btnMediaCompressor1), "Компрессорная №1")
        registerMediaButton(findImageButton(R.id.btnMediaBallroom1), "Баллоная №1")
        registerMediaButton(findImageButton(R.id.btnMediaCompressor2), "Компрессорная №2")
        registerMediaButton(findImageButton(R.id.btnMediaBallroom2), "Баллоная №2")
        registerMediaButton(findImageButton(R.id.btnMediaKpzOpu), "КПЗ ОПУ")
        registerMediaButton(findImageButton(R.id.btnMediaKpz2), "КПЗ-2")
        registerMediaButton(findImageButton(R.id.btnMediaFirePump), "Насосная пожаротушения")
        registerMediaButton(findImageButton(R.id.btnMediaWorkshop), "Мастерская по ремонту ВВ")
        registerMediaButton(findImageButton(R.id.btnMediaArtWell), "Артскважина")
        registerMediaButton(findImageButton(R.id.btnMediaArtesianWell), "Здание артезианской скважины")
        registerMediaButton(findImageButton(R.id.btnMediaRoomAb), "Помещение 1 (2) АБ")
        registerMediaButton(findImageButton(R.id.btnMediaBasement), "Помещение п/этажа №1,2,3")
        registerMediaButton(findImageButton(R.id.btnMediaWaterTank), "Здание ёмкости запаса воды")
        registerMediaButton(findImageButton(R.id.btnMediaAsuContainer), "Контейнер АСУ ОТ")

        registerCommentButton(findImageButton(R.id.btnCommentCompressor1), "Компрессорная №1")
        registerCommentButton(findImageButton(R.id.btnCommentBallroom1), "Баллоная №1")
        registerCommentButton(findImageButton(R.id.btnCommentCompressor2), "Компрессорная №2")
        registerCommentButton(findImageButton(R.id.btnCommentBallroom2), "Баллоная №2")
        registerCommentButton(findImageButton(R.id.btnCommentKpzOpu), "КПЗ ОПУ")
        registerCommentButton(findImageButton(R.id.btnCommentKpz2), "КПЗ-2")
        registerCommentButton(findImageButton(R.id.btnCommentFirePump), "Насосная пожаротушения")
        registerCommentButton(findImageButton(R.id.btnCommentWorkshop), "Мастерская по ремонту ВВ")
        registerCommentButton(findImageButton(R.id.btnCommentArtWell), "Артскважина")
        registerCommentButton(findImageButton(R.id.btnCommentArtesianWell), "Здание артезианской скважины")
        registerCommentButton(findImageButton(R.id.btnCommentRoomAb), "Помещение 1 (2) АБ")
        registerCommentButton(findImageButton(R.id.btnCommentBasement), "Помещение п/этажа №1,2,3")
        registerCommentButton(findImageButton(R.id.btnCommentWaterTank), "Здание ёмкости запаса воды")
        registerCommentButton(findImageButton(R.id.btnCommentAsuContainer), "Контейнер АСУ ОТ")
    }

    private fun findImageButton(id: Int): ImageButton? {
        return try {
            rootView.findViewById<ImageButton>(id)
        } catch (e: Exception) {
            null
        }
    }

    private fun registerMediaButton(button: ImageButton?, equipmentKey: String) {
        button?.let {
            mediaButtons[it] = equipmentKey
            it.setOnClickListener {
                MediaDialogFragment.newInstance("current_inspection", equipmentKey, sharedViewModel.isPreviewMode)
                    .show(childFragmentManager, "media_${equipmentKey.replace(" ", "_")}")
            }
        }
    }

    private fun registerCommentButton(button: ImageButton?, equipmentKey: String) {
        button?.let {
            commentButtons[it] = equipmentKey
            it.setOnClickListener {
                CommentsDialogFragment.newInstance(equipmentKey, "BUILDINGS", sharedViewModel.isPreviewMode)
                    .show(parentFragmentManager, "comment_${equipmentKey.replace(" ", "_")}")
            }
        }
    }

    private fun updatePhotoButtonsState() {
        val inspectionId = "current_inspection"
        mediaButtons.forEach { (button, equipmentKey) ->
            val hasPhotos = mediaManager.hasPhotos(inspectionId, equipmentKey)
            button.setColorFilter(if (hasPhotos) {
                ContextCompat.getColor(requireContext(), R.color.green)
            } else {
                ContextCompat.getColor(requireContext(), R.color.gray)
            })
        }
    }

    // ИСПРАВЛЕНО: тип изменён с Map<String, List<String>> на Map<String, List<Comment>>
    fun updateCommentButtonsState(commentsMap: Map<String, List<Comment>>) {
        commentButtons.forEach { (button, key) ->
            val hasComments = commentsMap[key]?.isNotEmpty() == true
            button.setColorFilter(if (hasComments) {
                ContextCompat.getColor(requireContext(), R.color.green)
            } else {
                ContextCompat.getColor(requireContext(), R.color.gray)
            })
        }
    }

    fun refreshAllStates() {
        updatePhotoButtonsState()
        updateCommentButtonsState(sharedViewModel.buildingsComments.value)
    }

    private fun updateUIFromData(data: InspectionBuildingsData) {
        isUpdatingUIFromViewModel = true

        updateButtonState(findImageButton(R.id.btnCompressor1Valve), data.compressor1Valve)
        updateButtonState(findImageButton(R.id.btnCompressor1Heating), data.compressor1Heating)
        updateEditTextIfNeeded(findEditText(R.id.etCompressor1Temp), data.compressor1Temp)

        updateButtonState(findImageButton(R.id.btnBallroom1Valve), data.ballroom1Valve)
        updateButtonState(findImageButton(R.id.btnBallroom1Heating), data.ballroom1Heating)
        updateEditTextIfNeeded(findEditText(R.id.etBallroom1Temp), data.ballroom1Temp)

        updateButtonState(findImageButton(R.id.btnCompressor2Valve), data.compressor2Valve)
        updateButtonState(findImageButton(R.id.btnCompressor2Heating), data.compressor2Heating)
        updateEditTextIfNeeded(findEditText(R.id.etCompressor2Temp), data.compressor2Temp)

        updateButtonState(findImageButton(R.id.btnBallroom2Valve), data.ballroom2Valve)
        updateButtonState(findImageButton(R.id.btnBallroom2Heating), data.ballroom2Heating)
        updateEditTextIfNeeded(findEditText(R.id.etBallroom2Temp), data.ballroom2Temp)

        updateButtonState(findImageButton(R.id.btnKpzOpuValve), data.kpzOpuValve)
        updateButtonState(findImageButton(R.id.btnKpzOpuHeating), data.kpzOpuHeating)
        updateEditTextIfNeeded(findEditText(R.id.etKpzOpuTemp), data.kpzOpuTemp)

        updateButtonState(findImageButton(R.id.btnKpz2Valve), data.kpz2Valve)
        updateButtonState(findImageButton(R.id.btnKpz2Heating), data.kpz2Heating)
        updateEditTextIfNeeded(findEditText(R.id.etKpz2Temp), data.kpz2Temp)

        updateButtonState(findImageButton(R.id.btnFirePumpValve), data.firePumpValve)
        updateButtonState(findImageButton(R.id.btnFirePumpHeating), data.firePumpHeating)
        updateEditTextIfNeeded(findEditText(R.id.etFirePumpTemp), data.firePumpTemp)

        updateButtonState(findImageButton(R.id.btnWorkshopHeating), data.workshopHeating)
        updateEditTextIfNeeded(findEditText(R.id.etWorkshopTemp), data.workshopTemp)

        updateButtonState(findImageButton(R.id.btnArtWellHeating), data.artWellHeating)
        updateButtonState(findImageButton(R.id.btnArtesianWellHeating), data.artesianWellHeating)
        updateButtonState(findImageButton(R.id.btnRoomAbHeating), data.roomAbHeating)
        updateEditTextIfNeeded(findEditText(R.id.etRoomAbTemp), data.roomAbTemp)
        updateButtonState(findImageButton(R.id.btnBasementHeating), data.basementHeating)
        updateEditTextIfNeeded(findEditText(R.id.etBasementTemp), data.basementTemp)
        updateButtonState(findImageButton(R.id.btnWaterTankHeating), data.waterTankHeating)
        updateEditTextIfNeeded(findEditText(R.id.etWaterTankFillPercent), data.waterTankFillPercent)
        updateEditTextIfNeeded(findEditText(R.id.etAsuContainerTemp), data.asuContainerTemp)

        updateEditTextIfNeeded(findEditText(R.id.etFirePumpWaterLevel), data.firePumpWaterLevel)

        isUpdatingUIFromViewModel = false
    }

    private fun findEditText(id: Int): EditText = rootView.findViewById(id)

    private fun updateButtonState(button: ImageButton?, state: String) {
        button?.let {
            // Всегда обновляем состояние, не сравниваем с текущим
            it.tag = state
            setButtonIconForState(it, state)
        }
    }

    private fun setButtonIconForState(button: ImageButton, state: String) {
        when (state) {
            "+" -> {
                button.setImageResource(R.drawable.ic_state_ok)
                button.setColorFilter(null)
            }
            "−" -> {
                button.setImageResource(R.drawable.ic_state_error)
                button.setColorFilter(null)
            }
            else -> {
                button.setImageResource(R.drawable.ic_state_normal)
                button.setColorFilter(null)
            }
        }
    }

    private fun updateEditTextIfNeeded(editText: EditText, newValue: String) {
        val currentText = editText.text.toString()
        if (currentText != newValue) {
            editText.setText(newValue)
            editText.setSelection(editText.text.length)
        }
    }

    private fun setupInputListeners() {
        setupButtonListener(R.id.btnCompressor1Valve) { state ->
            sharedViewModel.updateBuildingsData { compressor1Valve = state }
        }
        setupButtonListener(R.id.btnCompressor1Heating) { state ->
            sharedViewModel.updateBuildingsData { compressor1Heating = state }
        }
        setupEditTextListener(R.id.etCompressor1Temp) { text ->
            sharedViewModel.updateBuildingsData { compressor1Temp = text }
        }

        setupButtonListener(R.id.btnBallroom1Valve) { state ->
            sharedViewModel.updateBuildingsData { ballroom1Valve = state }
        }
        setupButtonListener(R.id.btnBallroom1Heating) { state ->
            sharedViewModel.updateBuildingsData { ballroom1Heating = state }
        }
        setupEditTextListener(R.id.etBallroom1Temp) { text ->
            sharedViewModel.updateBuildingsData { ballroom1Temp = text }
        }

        setupButtonListener(R.id.btnCompressor2Valve) { state ->
            sharedViewModel.updateBuildingsData { compressor2Valve = state }
        }
        setupButtonListener(R.id.btnCompressor2Heating) { state ->
            sharedViewModel.updateBuildingsData { compressor2Heating = state }
        }
        setupEditTextListener(R.id.etCompressor2Temp) { text ->
            sharedViewModel.updateBuildingsData { compressor2Temp = text }
        }

        setupButtonListener(R.id.btnBallroom2Valve) { state ->
            sharedViewModel.updateBuildingsData { ballroom2Valve = state }
        }
        setupButtonListener(R.id.btnBallroom2Heating) { state ->
            sharedViewModel.updateBuildingsData { ballroom2Heating = state }
        }
        setupEditTextListener(R.id.etBallroom2Temp) { text ->
            sharedViewModel.updateBuildingsData { ballroom2Temp = text }
        }

        setupButtonListener(R.id.btnKpzOpuValve) { state ->
            sharedViewModel.updateBuildingsData { kpzOpuValve = state }
        }
        setupButtonListener(R.id.btnKpzOpuHeating) { state ->
            sharedViewModel.updateBuildingsData { kpzOpuHeating = state }
        }
        setupEditTextListener(R.id.etKpzOpuTemp) { text ->
            sharedViewModel.updateBuildingsData { kpzOpuTemp = text }
        }

        setupButtonListener(R.id.btnKpz2Valve) { state ->
            sharedViewModel.updateBuildingsData { kpz2Valve = state }
        }
        setupButtonListener(R.id.btnKpz2Heating) { state ->
            sharedViewModel.updateBuildingsData { kpz2Heating = state }
        }
        setupEditTextListener(R.id.etKpz2Temp) { text ->
            sharedViewModel.updateBuildingsData { kpz2Temp = text }
        }

        setupButtonListener(R.id.btnFirePumpValve) { state ->
            sharedViewModel.updateBuildingsData { firePumpValve = state }
        }
        setupButtonListener(R.id.btnFirePumpHeating) { state ->
            sharedViewModel.updateBuildingsData { firePumpHeating = state }
        }
        setupEditTextListener(R.id.etFirePumpTemp) { text ->
            sharedViewModel.updateBuildingsData { firePumpTemp = text }
        }

        setupButtonListener(R.id.btnWorkshopHeating) { state ->
            sharedViewModel.updateBuildingsData { workshopHeating = state }
        }
        setupEditTextListener(R.id.etWorkshopTemp) { text ->
            sharedViewModel.updateBuildingsData { workshopTemp = text }
        }

        setupButtonListener(R.id.btnArtWellHeating) { state ->
            sharedViewModel.updateBuildingsData { artWellHeating = state }
        }
        setupButtonListener(R.id.btnArtesianWellHeating) { state ->
            sharedViewModel.updateBuildingsData { artesianWellHeating = state }
        }
        setupButtonListener(R.id.btnRoomAbHeating) { state ->
            sharedViewModel.updateBuildingsData { roomAbHeating = state }
        }
        setupEditTextListener(R.id.etRoomAbTemp) { text ->
            sharedViewModel.updateBuildingsData { roomAbTemp = text }
        }
        setupButtonListener(R.id.btnBasementHeating) { state ->
            sharedViewModel.updateBuildingsData { basementHeating = state }
        }
        setupEditTextListener(R.id.etBasementTemp) { text ->
            sharedViewModel.updateBuildingsData { basementTemp = text }
        }
        setupEditTextListener(R.id.etFirePumpWaterLevel) { text ->
            sharedViewModel.updateBuildingsData { firePumpWaterLevel = text }
        }
        setupButtonListener(R.id.btnWaterTankHeating) { state ->
            sharedViewModel.updateBuildingsData { waterTankHeating = state }
        }
        setupEditTextListener(R.id.etWaterTankFillPercent) { text ->
            sharedViewModel.updateBuildingsData { waterTankFillPercent = text }
        }
        setupEditTextListener(R.id.etAsuContainerTemp) { text ->
            sharedViewModel.updateBuildingsData { asuContainerTemp = text }
        }
    }

    private fun setupButtonListener(buttonId: Int, onStateChanged: (String) -> Unit) {
        val button = rootView.findViewById<ImageButton>(buttonId)
        button.setOnClickListener {
            if (isUpdatingUIFromViewModel) return@setOnClickListener

            val currentState = button.tag as? String ?: "○"
            val newState = when (currentState) {
                "○" -> "+"
                "+" -> "−"
                "−" -> "○"
                else -> "○"
            }

            button.tag = newState
            setButtonIconForState(button, newState)
            onStateChanged(newState)
        }
        // Инициализация начального состояния
        if (button.tag == null) {
            button.tag = "○"
            button.setImageResource(R.drawable.ic_state_normal)
            button.setColorFilter(null)
        }
    }

    private fun setupEditTextListener(editTextId: Int, onTextChanged: (String) -> Unit) {
        val editText = rootView.findViewById<EditText>(editTextId)
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isUpdatingUIFromViewModel) return
                onTextChanged(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _rootView = null
    }

    companion object {
        @JvmStatic
        fun newInstance() = InspectionBuildings()
    }

    /** Подсказки: последние значения из Google Sheets, при недоступности — локальный прошлый осмотр. */
    private fun setupPreviousValueHints() {
        if (sharedViewModel.isPreviewMode) {
            applyArchiveReadOnlyMode(requireView(), "Здания и помещения")
            return
        }
        val previous = lastInspectionManager.getLastBuildingsData()
        val localValues: Map<String, String> = if (previous == null) emptyMap() else mapOf(
            "Компр1 арматура" to previous.compressor1Valve,
            "Компр1 обогрев" to previous.compressor1Heating,
            "Баллон1 арматура" to previous.ballroom1Valve,
            "Баллон1 обогрев" to previous.ballroom1Heating,
            "Компр2 арматура" to previous.compressor2Valve,
            "Компр2 обогрев" to previous.compressor2Heating,
            "Баллон2 арматура" to previous.ballroom2Valve,
            "Баллон2 обогрев" to previous.ballroom2Heating,
            "КПЗ ОПУ арматура" to previous.kpzOpuValve,
            "КПЗ ОПУ обогрев" to previous.kpzOpuHeating,
            "КПЗ-2 арматура" to previous.kpz2Valve,
            "КПЗ-2 обогрев" to previous.kpz2Heating,
            "НПТ арматура" to previous.firePumpValve,
            "НПТ обогрев" to previous.firePumpHeating,
            "Мастерская обогрев" to previous.workshopHeating,
            "Артскважина обогрев" to previous.artWellHeating,
            "Артез скважина обогрев" to previous.artesianWellHeating,
            "Помещ АБ обогрев" to previous.roomAbHeating,
            "Подвал обогрев" to previous.basementHeating,
            "Компр1 темп" to previous.compressor1Temp,
            "Баллон1 темп" to previous.ballroom1Temp,
            "Компр2 темп" to previous.compressor2Temp,
            "Баллон2 темп" to previous.ballroom2Temp,
            "КПЗ ОПУ темп" to previous.kpzOpuTemp,
            "КПЗ-2 темп" to previous.kpz2Temp,
            "НПТ темп" to previous.firePumpTemp,
            "Мастерская темп" to previous.workshopTemp,
            "Помещ АБ темп" to previous.roomAbTemp,
            "Подвал темп" to previous.basementTemp,
            "НПТ уровень воды" to previous.firePumpWaterLevel,
            "Ёмкость запаса воды обогрев" to previous.waterTankHeating,
            "Ёмкость запаса воды заполнение %" to previous.waterTankFillPercent,
            "Контейнер АСУ ОТ температура °C" to previous.asuContainerTemp
        )
        val hintViews: Map<String, View?> = mapOf(
            "Компр1 арматура" to findImageButton(R.id.btnCompressor1Valve),
            "Компр1 обогрев" to findImageButton(R.id.btnCompressor1Heating),
            "Баллон1 арматура" to findImageButton(R.id.btnBallroom1Valve),
            "Баллон1 обогрев" to findImageButton(R.id.btnBallroom1Heating),
            "Компр2 арматура" to findImageButton(R.id.btnCompressor2Valve),
            "Компр2 обогрев" to findImageButton(R.id.btnCompressor2Heating),
            "Баллон2 арматура" to findImageButton(R.id.btnBallroom2Valve),
            "Баллон2 обогрев" to findImageButton(R.id.btnBallroom2Heating),
            "КПЗ ОПУ арматура" to findImageButton(R.id.btnKpzOpuValve),
            "КПЗ ОПУ обогрев" to findImageButton(R.id.btnKpzOpuHeating),
            "КПЗ-2 арматура" to findImageButton(R.id.btnKpz2Valve),
            "КПЗ-2 обогрев" to findImageButton(R.id.btnKpz2Heating),
            "НПТ арматура" to findImageButton(R.id.btnFirePumpValve),
            "НПТ обогрев" to findImageButton(R.id.btnFirePumpHeating),
            "Мастерская обогрев" to findImageButton(R.id.btnWorkshopHeating),
            "Артскважина обогрев" to findImageButton(R.id.btnArtWellHeating),
            "Артез скважина обогрев" to findImageButton(R.id.btnArtesianWellHeating),
            "Помещ АБ обогрев" to findImageButton(R.id.btnRoomAbHeating),
            "Подвал обогрев" to findImageButton(R.id.btnBasementHeating),
            "Компр1 темп" to findEditText(R.id.etCompressor1Temp),
            "Баллон1 темп" to findEditText(R.id.etBallroom1Temp),
            "Компр2 темп" to findEditText(R.id.etCompressor2Temp),
            "Баллон2 темп" to findEditText(R.id.etBallroom2Temp),
            "КПЗ ОПУ темп" to findEditText(R.id.etKpzOpuTemp),
            "КПЗ-2 темп" to findEditText(R.id.etKpz2Temp),
            "НПТ темп" to findEditText(R.id.etFirePumpTemp),
            "Мастерская темп" to findEditText(R.id.etWorkshopTemp),
            "Помещ АБ темп" to findEditText(R.id.etRoomAbTemp),
            "Подвал темп" to findEditText(R.id.etBasementTemp),
            "НПТ уровень воды" to findEditText(R.id.etFirePumpWaterLevel),
            "Ёмкость запаса воды обогрев" to findImageButton(R.id.btnWaterTankHeating),
            "Ёмкость запаса воды заполнение %" to findEditText(R.id.etWaterTankFillPercent),
            "Контейнер АСУ ОТ температура °C" to findEditText(R.id.etAsuContainerTemp)
        )
        viewLifecycleOwner.lifecycleScope.launch {
            sharedViewModel.lastValuesFromSheets.collect { sheetValues ->
                InspectionHints.apply(
                    requireContext(),
                    hintViews.map { (label, view) ->
                        InspectionHintTarget(view, sheetValues[label] ?: localValues[label], label)
                    }
                )
            }
        }
        sharedViewModel.loadLastValuesFromSheets(hintViews.keys.toList())
    }
}
