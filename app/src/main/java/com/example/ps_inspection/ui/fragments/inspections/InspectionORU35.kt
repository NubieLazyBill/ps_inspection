package com.example.ps_inspection.ui.fragments.inspections

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.example.ps_inspection.R
import com.example.ps_inspection.data.models.Comment
import com.example.ps_inspection.data.models.InspectionORU35Data
import com.example.ps_inspection.data.repositories.InspectionMediaManager
import com.example.ps_inspection.data.repositories.LastInspectionManager
import com.example.ps_inspection.data.repositories.SettingsManager
import com.example.ps_inspection.data.utils.InputValidator
import com.example.ps_inspection.data.utils.ORU35MassVoiceParser
import com.example.ps_inspection.data.utils.VoiceInputManager
import com.example.ps_inspection.data.utils.VoiceParsedResult
import com.example.ps_inspection.viewmodel.SharedInspectionViewModel
import com.example.ps_inspection.databinding.FragmentInspectionORU35Binding
import com.example.ps_inspection.ui.fragments.dialogs.CommentsDialogFragment
import com.example.ps_inspection.ui.fragments.dialogs.MediaDialogFragment
import com.example.ps_inspection.ui.fragments.dialogs.VoiceConfirmDialog
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class InspectionORU35 : Fragment() {

    private val voiceManager: VoiceInputManager by lazy { VoiceInputManager(this) }
    private lateinit var settingsManager: SettingsManager

    private var currentToast: Toast? = null
    private lateinit var layoutInflater: LayoutInflater

    private var _binding: FragmentInspectionORU35Binding? = null
    private val binding get() = _binding!!

    private val sharedViewModel: SharedInspectionViewModel by activityViewModels()

    private var isUpdatingUIFromViewModel = false
    private lateinit var mediaManager: InspectionMediaManager
    private val lastInspectionManager: LastInspectionManager by lazy {
        LastInspectionManager(requireContext())
    }

    private lateinit var hintMapping: Map<String, View>
    private lateinit var paramNames: Map<String, String>

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInspectionORU35Binding.inflate(inflater, container, false)
        mediaManager = InspectionMediaManager(requireContext())
        layoutInflater = inflater
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initMappings()

        // Инициализируем settingsManager
        settingsManager = SettingsManager(requireContext())

        // Activity Result API нужно регистрировать до STARTED; поэтому создаём
        // менеджер заранее, а не лениво при первом нажатии на микрофон.
        voiceManager

        viewLifecycleOwner.lifecycleScope.launch {
            sharedViewModel.oru35Data.collectLatest { data ->
                updateUIFromData(data)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            sharedViewModel.oru35Comments.collectLatest { comments ->
                updateCommentButtonsState(comments)
            }
        }

        if (!sharedViewModel.isPreviewMode) {
            viewLifecycleOwner.lifecycleScope.launch {
                sharedViewModel.lastValuesFromSheets.collect { lastValues ->
                    applyHintsFromSheets(lastValues)
                }
            }
        }

        // Включение меню в тулбаре
        if (!sharedViewModel.isPreviewMode) {
            requireActivity().addMenuProvider(object : androidx.core.view.MenuProvider {
                override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                    menuInflater.inflate(R.menu.menu_inspection_oru35, menu)
                }

                override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                    return when (menuItem.itemId) {
                        R.id.action_voice_input -> {
                            startMassVoiceInput()
                            true
                        }
                        else -> false
                    }
                }
            }, viewLifecycleOwner, Lifecycle.State.RESUMED)
        }

        setupInputListeners()
        setupMediaButtons()
        updatePhotoButtonsState()

        childFragmentManager.setFragmentResultListener(
            VoiceConfirmDialog.RESULT_KEY,
            viewLifecycleOwner
        ) { _, result ->
            val selected = result.getParcelableArrayList<VoiceParsedResult>(VoiceConfirmDialog.KEY_SELECTED)
                ?: return@setFragmentResultListener
            val validResults = selected.filter(::isValidVoiceResult)
            if (validResults.isEmpty()) {
                Toast.makeText(requireContext(), "Значения вне допустимых пределов — ничего не изменено", Toast.LENGTH_LONG).show()
                return@setFragmentResultListener
            }
            applyMassVoiceResults(validResults)
            val skipped = selected.size - validResults.size
            val message = if (skipped > 0) {
                "✅ ${validResults.size} показаний обновлено, пропущено некорректных: $skipped"
            } else {
                "✅ ${validResults.size} показаний обновлено"
            }
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }

        if (sharedViewModel.isPreviewMode) {
            applyArchiveReadOnlyMode(requireView(), "ОРУ-35")
        } else {
            loadHintsFromSheets()
        }

        binding.inspectionScroll.bindRememberedScroll(sharedViewModel, "oru35")
    }

    // ==================== ГОЛОСОВОЙ ВВОД ====================

    private fun startMassVoiceInput() {
        voiceManager.startVoiceRecognition(
            onResult = { candidates ->
                Log.d("VoiceInput", "Кандидаты распознавания: $candidates")
                val best = candidates
                    .map { transcript ->
                        transcript to ORU35MassVoiceParser.parse(transcript)
                            .filter(::isValidVoiceResult)
                    }
                    .maxByOrNull { it.second.size }

                val transcript = best?.first.orEmpty()
                val results = best?.second.orEmpty()
                if (results.isEmpty()) {
                    showVoiceNotRecognizedDialog(transcript, candidates)
                    return@startVoiceRecognition
                }
                VoiceConfirmDialog.newInstance(results, transcript)
                    .show(childFragmentManager, "voice_confirm")
            },
            onError = { message ->
                if (message.isNotBlank()) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun showVoiceNotRecognizedDialog(transcript: String, candidates: List<String>) {
        val alternatives = candidates
            .filter { it.isNotBlank() && it != transcript }
            .take(2)
            .joinToString("\n") { "• $it" }
        val message = buildString {
            append("Система расслышала:\n«${transcript.ifBlank { "—" }}»\n\n")
            if (alternatives.isNotBlank()) {
                append("Другие варианты распознавания:\n$alternatives\n\n")
            }
            append("Не удалось разобрать показания. Назовите оборудование и значения.")
            append("\nНапример: «ТТ-35 3ТСН 0,5 0,8 0,4» — фазы А, В, С по порядку.")
            append("\nМожно с фазами: «ТТ-35 2ТСН фаза А ноль пять, фаза В ноль шесть, фаза С ноль семь».")
            append("\nДля ТСН: «2 ТСН минус пятнадцать».")
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Не удалось распознать показания")
            .setMessage(message)
            .setPositiveButton("Повторить") { _, _ -> startMassVoiceInput() }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun isValidVoiceResult(result: VoiceParsedResult): Boolean {
        val value = result.value.replace(',', '.').trim()
        return when (result.fieldName) {
            "tsn2", "tsn3", "tsn4" -> InputValidator.isInRange(
                value,
                InputValidator.ORU35.OIL_LEVEL_MIN,
                InputValidator.ORU35.OIL_LEVEL_MAX
            )
            "tt352tsnA", "tt352tsnB", "tt352tsnC",
            "tt353tsnA", "tt353tsnB", "tt353tsnC",
            "v352tsnA", "v352tsnB", "v352tsnC",
            "v353tsnA", "v353tsnB", "v353tsnC" -> {
                val allowed = resources.getStringArray(R.array.purging_and_oil_readings)
                    .drop(1)
                    .toSet()
                value in allowed
            }
            else -> false
        }
    }

    private fun applyMassVoiceResults(results: List<VoiceParsedResult>) {
        for (result in results) {
            android.util.Log.d("VoiceInput", "Применяем: ${result.fieldName} = ${result.value}")
            when (result.fieldName) {
                "tsn2" -> sharedViewModel.updateORU35Data { tsn2 = result.value }
                "tsn3" -> sharedViewModel.updateORU35Data { tsn3 = result.value }
                "tsn4" -> sharedViewModel.updateORU35Data { tsn4 = result.value }
                "tt352tsnA" -> sharedViewModel.updateORU35Data { tt352tsnA = result.value }
                "tt352tsnB" -> sharedViewModel.updateORU35Data { tt352tsnB = result.value }
                "tt352tsnC" -> sharedViewModel.updateORU35Data { tt352tsnC = result.value }
                "tt353tsnA" -> sharedViewModel.updateORU35Data { tt353tsnA = result.value }
                "tt353tsnB" -> sharedViewModel.updateORU35Data { tt353tsnB = result.value }
                "tt353tsnC" -> sharedViewModel.updateORU35Data { tt353tsnC = result.value }
                "v352tsnA" -> sharedViewModel.updateORU35Data { v352tsnA = result.value }
                "v352tsnB" -> sharedViewModel.updateORU35Data { v352tsnB = result.value }
                "v352tsnC" -> sharedViewModel.updateORU35Data { v352tsnC = result.value }
                "v353tsnA" -> sharedViewModel.updateORU35Data { v353tsnA = result.value }
                "v353tsnB" -> sharedViewModel.updateORU35Data { v353tsnB = result.value }
                "v353tsnC" -> sharedViewModel.updateORU35Data { v353tsnC = result.value }
            }
        }
    }

    // ==================== ОСТАЛЬНОЙ КОД (без изменений) ====================

    private fun initMappings() {
        hintMapping = mapOf(
            "ОРУ-35 2ТСН" to binding.tsn2Input,
            "ОРУ-35 3ТСН" to binding.tsn3Input,
            "ОРУ-35 4ТСН" to binding.tsn4Input,
            "ОРУ-35 ТТ-35 2ТСН А" to binding.tt352TsnAInput,
            "ОРУ-35 ТТ-35 2ТСН В" to binding.tt352TsnBInput,
            "ОРУ-35 ТТ-35 2ТСН С" to binding.tt352TsnCInput,
            "ОРУ-35 ТТ-35 3ТСН А" to binding.tt353TsnAInput,
            "ОРУ-35 ТТ-35 3ТСН В" to binding.tt353TsnBInput,
            "ОРУ-35 ТТ-35 3ТСН С" to binding.tt353TsnCInput,
            "ОРУ-35 В-35 2ТСН А" to binding.v352TsnAInput,
            "ОРУ-35 В-35 2ТСН В" to binding.v352TsnBInput,
            "ОРУ-35 В-35 2ТСН С" to binding.v352TsnCInput,
            "ОРУ-35 В-35 3ТСН А" to binding.v353TsnAInput,
            "ОРУ-35 В-35 3ТСН В" to binding.v353TsnBInput,
            "ОРУ-35 В-35 3ТСН С" to binding.v353TsnCInput
        )

        paramNames = mapOf(
            "ОРУ-35 2ТСН" to "2ТСН уровень масла",
            "ОРУ-35 3ТСН" to "3ТСН уровень масла",
            "ОРУ-35 4ТСН" to "4ТСН уровень масла",
            "ОРУ-35 ТТ-35 2ТСН А" to "ТТ-35 2ТСН ф.А",
            "ОРУ-35 ТТ-35 2ТСН В" to "ТТ-35 2ТСН ф.В",
            "ОРУ-35 ТТ-35 2ТСН С" to "ТТ-35 2ТСН ф.С",
            "ОРУ-35 ТТ-35 3ТСН А" to "ТТ-35 3ТСН ф.А",
            "ОРУ-35 ТТ-35 3ТСН В" to "ТТ-35 3ТСН ф.В",
            "ОРУ-35 ТТ-35 3ТСН С" to "ТТ-35 3ТСН ф.С",
            "ОРУ-35 В-35 2ТСН А" to "В-35 2ТСН ф.А",
            "ОРУ-35 В-35 2ТСН В" to "В-35 2ТСН ф.В",
            "ОРУ-35 В-35 2ТСН С" to "В-35 2ТСН ф.С",
            "ОРУ-35 В-35 3ТСН А" to "В-35 3ТСН ф.А",
            "ОРУ-35 В-35 3ТСН В" to "В-35 3ТСН ф.В",
            "ОРУ-35 В-35 3ТСН С" to "В-35 3ТСН ф.С"
        )
    }

    private fun loadHintsFromSheets() {
        if (!::hintMapping.isInitialized) return
        val parameterKeys = hintMapping.keys.toList()
        sharedViewModel.loadLastValuesFromSheets(parameterKeys)
    }

    private fun applyHintsFromSheets(lastValues: Map<String, String>) {
        if (!settingsManager.areHintsEnabled()) return
        if (!::hintMapping.isInitialized || !::paramNames.isInitialized) return

        if (lastValues.isEmpty()) {
            loadLocalHints()
            return
        }

        for ((key, value) in lastValues) {
            val targetView = hintMapping[key]
            val paramName = paramNames[key] ?: key

            when (targetView) {
                is EditText -> {
                    setupEditTextHint(targetView, value, paramName)
                }
                is Spinner -> {
                    setupSpinnerHint(targetView, value, paramName)
                }
            }
        }
    }

    private fun loadLocalHints() {
        if (!settingsManager.areHintsEnabled()) return

        val lastData = lastInspectionManager.getLastOru35Data()
        if (lastData == null) return

        setupEditTextHint(binding.tsn2Input, lastData.tsn2, "2ТСН уровень масла")
        setupEditTextHint(binding.tsn3Input, lastData.tsn3, "3ТСН уровень масла")
        setupEditTextHint(binding.tsn4Input, lastData.tsn4, "4ТСН уровень масла")

        setupSpinnerHint(binding.tt352TsnAInput, lastData.tt352tsnA, "ТТ-35 2ТСН ф.А")
        setupSpinnerHint(binding.tt352TsnBInput, lastData.tt352tsnB, "ТТ-35 2ТСН ф.В")
        setupSpinnerHint(binding.tt352TsnCInput, lastData.tt352tsnC, "ТТ-35 2ТСН ф.С")
        setupSpinnerHint(binding.tt353TsnAInput, lastData.tt353tsnA, "ТТ-35 3ТСН ф.А")
        setupSpinnerHint(binding.tt353TsnBInput, lastData.tt353tsnB, "ТТ-35 3ТСН ф.В")
        setupSpinnerHint(binding.tt353TsnCInput, lastData.tt353tsnC, "ТТ-35 3ТСН ф.С")
        setupSpinnerHint(binding.v352TsnAInput, lastData.v352tsnA, "В-35 2ТСН ф.А")
        setupSpinnerHint(binding.v352TsnBInput, lastData.v352tsnB, "В-35 2ТСН ф.В")
        setupSpinnerHint(binding.v352TsnCInput, lastData.v352tsnC, "В-35 2ТСН ф.С")
        setupSpinnerHint(binding.v353TsnAInput, lastData.v353tsnA, "В-35 3ТСН ф.А")
        setupSpinnerHint(binding.v353TsnBInput, lastData.v353tsnB, "В-35 3ТСН ф.В")
        setupSpinnerHint(binding.v353TsnCInput, lastData.v353tsnC, "В-35 3ТСН ф.С")
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupEditTextHint(editText: EditText, lastValue: String, paramName: String) {
        if (!settingsManager.areHintsEnabled()) return

        if (lastValue.isNotBlank() && lastValue != "○" && lastValue != "-" && lastValue != "null") {
            editText.setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP) {
                    showLastValueHint(editText, lastValue, paramName)
                }
                false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSpinnerHint(spinner: Spinner, lastValue: String, paramName: String) {
        if (!settingsManager.areHintsEnabled()) return

        if (lastValue.isNotBlank() && lastValue != "○" && lastValue != "-" && lastValue != "null") {
            spinner.setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP) {
                    showSpinnerHint(paramName, lastValue)
                }
                false
            }
        }
    }

    private fun showLastValueHint(currentEditText: EditText, lastValue: String, paramName: String) {
        showCustomToast("Последнее показание: $lastValue")

        currentEditText.setBackgroundResource(R.drawable.edittext_border_hint)
        currentEditText.postDelayed({
            currentEditText.setBackgroundResource(R.drawable.edittext_border)
        }, 3000)
    }

    private fun showSpinnerHint(paramName: String, lastValue: String) {
        showCustomToast("Последнее показание: $lastValue")
    }

    fun updateCommentButtonsState(comments: Map<String, List<Comment>>) {
        val buttonKeys = mapOf(
            binding.btnCommentTsn to "ТСН",
            binding.btnCommentTt352 to "ТТ-35 2ТСН",
            binding.btnCommentTt353 to "ТТ-35 3ТСН",
            binding.btnCommentV352 to "В-35 2ТСН",
            binding.btnCommentV353 to "В-35 3ТСН"
        )

        buttonKeys.forEach { (button, key) ->
            val hasComment = comments[key].isNullOrEmpty().not()
            val color = if (hasComment) Color.parseColor("#4CAF50") else Color.parseColor("#9E9E9E")
            button.setColorFilter(color)
        }
    }

    private fun updatePhotoButtonsState() {
        val inspectionId = "current_inspection"
        val photoButtons = mapOf(
            binding.btnMediaTsn to "ТСН",
            binding.btnMediaTt352 to "ТТ-35 2ТСН",
            binding.btnMediaTt353 to "ТТ-35 3ТСН",
            binding.btnMediaV352 to "В-35 2ТСН",
            binding.btnMediaV353 to "В-35 3ТСН"
        )

        photoButtons.forEach { (button, name) ->
            val hasPhotos = mediaManager.hasPhotos(inspectionId, name)
            val color = if (hasPhotos) Color.parseColor("#4CAF50") else Color.parseColor("#9E9E9E")
            button.setColorFilter(color)
        }
    }

    fun refreshPhotoButtonsState() {
        updatePhotoButtonsState()
    }

    private fun setupMediaButtons() {
        val inspectionId = "current_inspection"

        binding.btnMediaTsn.setOnClickListener {
            MediaDialogFragment.newInstance(inspectionId, "ТСН", sharedViewModel.isPreviewMode).show(childFragmentManager, "media_tsn")
        }
        binding.btnMediaTt352.setOnClickListener {
            MediaDialogFragment.newInstance(inspectionId, "ТТ-35 2ТСН", sharedViewModel.isPreviewMode).show(childFragmentManager, "media_tt352")
        }
        binding.btnMediaTt353.setOnClickListener {
            MediaDialogFragment.newInstance(inspectionId, "ТТ-35 3ТСН", sharedViewModel.isPreviewMode).show(childFragmentManager, "media_tt353")
        }
        binding.btnMediaV352.setOnClickListener {
            MediaDialogFragment.newInstance(inspectionId, "В-35 2ТСН", sharedViewModel.isPreviewMode).show(childFragmentManager, "media_v352")
        }
        binding.btnMediaV353.setOnClickListener {
            MediaDialogFragment.newInstance(inspectionId, "В-35 3ТСН", sharedViewModel.isPreviewMode).show(childFragmentManager, "media_v353")
        }

        binding.btnCommentTsn.setOnClickListener {
            CommentsDialogFragment.newInstance("ТСН", "ORU35", sharedViewModel.isPreviewMode).show(childFragmentManager, "comment_tsn")
        }
        binding.btnCommentTt352.setOnClickListener {
            CommentsDialogFragment.newInstance("ТТ-35 2ТСН", "ORU35", sharedViewModel.isPreviewMode).show(childFragmentManager, "comment_tt352")
        }
        binding.btnCommentTt353.setOnClickListener {
            CommentsDialogFragment.newInstance("ТТ-35 3ТСН", "ORU35", sharedViewModel.isPreviewMode).show(childFragmentManager, "comment_tt353")
        }
        binding.btnCommentV352.setOnClickListener {
            CommentsDialogFragment.newInstance("В-35 2ТСН", "ORU35", sharedViewModel.isPreviewMode).show(childFragmentManager, "comment_v352")
        }
        binding.btnCommentV353.setOnClickListener {
            CommentsDialogFragment.newInstance("В-35 3ТСН", "ORU35", sharedViewModel.isPreviewMode).show(childFragmentManager, "comment_v353")
        }
    }

    private fun updateUIFromData(data: InspectionORU35Data) {
        isUpdatingUIFromViewModel = true

        updateEditTextIfNeeded(binding.tsn2Input, data.tsn2)
        updateEditTextIfNeeded(binding.tsn3Input, data.tsn3)
        updateEditTextIfNeeded(binding.tsn4Input, data.tsn4)

        setSpinnerSelection(binding.tt352TsnAInput, data.tt352tsnA)
        setSpinnerSelection(binding.tt352TsnBInput, data.tt352tsnB)
        setSpinnerSelection(binding.tt352TsnCInput, data.tt352tsnC)
        setSpinnerSelection(binding.tt353TsnAInput, data.tt353tsnA)
        setSpinnerSelection(binding.tt353TsnBInput, data.tt353tsnB)
        setSpinnerSelection(binding.tt353TsnCInput, data.tt353tsnC)
        setSpinnerSelection(binding.v352TsnAInput, data.v352tsnA)
        setSpinnerSelection(binding.v352TsnBInput, data.v352tsnB)
        setSpinnerSelection(binding.v352TsnCInput, data.v352tsnC)
        setSpinnerSelection(binding.v353TsnAInput, data.v353tsnA)
        setSpinnerSelection(binding.v353TsnBInput, data.v353tsnB)
        setSpinnerSelection(binding.v353TsnCInput, data.v353tsnC)

        isUpdatingUIFromViewModel = false
    }

    private fun updateEditTextIfNeeded(editText: EditText, newValue: String) {
        val currentText = editText.text.toString()
        if (currentText != newValue) {
            editText.setText(newValue)
            editText.setSelection(editText.text.length)
        }
    }

    private fun setSpinnerSelection(spinner: Spinner, value: String) {
        val adapter = spinner.adapter ?: return
        var targetPosition = 0 // первый пункт — пустой placeholder
        if (value.isNotBlank()) {
            for (i in 0 until adapter.count) {
                if (adapter.getItem(i).toString() == value) {
                    targetPosition = i
                    break
                }
            }
        }
        if (spinner.selectedItemPosition != targetPosition) {
            spinner.setSelection(targetPosition, false)
        }
    }

    // ==================== ВАЛИДАЦИЯ ====================

    private fun validateEditText(editText: EditText, paramName: String, min: Double, max: Double): Boolean {
        val value = editText.text.toString()
        if (value.isBlank()) return true

        val isInRange = InputValidator.isInRange(value, min, max)

        if (!isInRange) {
            editText.setBackgroundResource(R.drawable.edittext_border_error)
            showValidationError(InputValidator.getRangeMessage(paramName, min, max))
        } else {
            editText.setBackgroundResource(R.drawable.edittext_border)
        }

        return true
    }

    private fun showValidationError(message: String) {
        currentToast?.cancel()

        val layout = layoutInflater.inflate(R.layout.custom_toast, null)
        val text = layout.findViewById<TextView>(R.id.toast_text)
        text.text = message
        text.setTextColor(Color.parseColor("#FF4444"))

        val toast = Toast(requireContext())
        toast.duration = Toast.LENGTH_LONG
        toast.view = layout
        toast.setGravity(android.view.Gravity.TOP, 0, 100)
        toast.show()

        currentToast = toast
    }

    // ==================== НАСТРОЙКА СЛУШАТЕЛЕЙ ====================

    private fun setupInputListeners() {
        setupEditTextListenerWithValidation(binding.tsn2Input, "2ТСН",
            InputValidator.ORU35.OIL_LEVEL_MIN, InputValidator.ORU35.OIL_LEVEL_MAX) { text ->
            sharedViewModel.updateORU35Data { tsn2 = text }
        }
        setupEditTextListenerWithValidation(binding.tsn3Input, "3ТСН",
            InputValidator.ORU35.OIL_LEVEL_MIN, InputValidator.ORU35.OIL_LEVEL_MAX) { text ->
            sharedViewModel.updateORU35Data { tsn3 = text }
        }
        setupEditTextListenerWithValidation(binding.tsn4Input, "4ТСН",
            InputValidator.ORU35.OIL_LEVEL_MIN, InputValidator.ORU35.OIL_LEVEL_MAX) { text ->
            sharedViewModel.updateORU35Data { tsn4 = text }
        }

        setupSpinnerListener(binding.tt352TsnAInput) { sharedViewModel.updateORU35Data { tt352tsnA = it.toString() } }
        setupSpinnerListener(binding.tt352TsnBInput) { sharedViewModel.updateORU35Data { tt352tsnB = it.toString() } }
        setupSpinnerListener(binding.tt352TsnCInput) { sharedViewModel.updateORU35Data { tt352tsnC = it.toString() } }
        setupSpinnerListener(binding.tt353TsnAInput) { sharedViewModel.updateORU35Data { tt353tsnA = it.toString() } }
        setupSpinnerListener(binding.tt353TsnBInput) { sharedViewModel.updateORU35Data { tt353tsnB = it.toString() } }
        setupSpinnerListener(binding.tt353TsnCInput) { sharedViewModel.updateORU35Data { tt353tsnC = it.toString() } }
        setupSpinnerListener(binding.v352TsnAInput) { sharedViewModel.updateORU35Data { v352tsnA = it.toString() } }
        setupSpinnerListener(binding.v352TsnBInput) { sharedViewModel.updateORU35Data { v352tsnB = it.toString() } }
        setupSpinnerListener(binding.v352TsnCInput) { sharedViewModel.updateORU35Data { v352tsnC = it.toString() } }
        setupSpinnerListener(binding.v353TsnAInput) { sharedViewModel.updateORU35Data { v353tsnA = it.toString() } }
        setupSpinnerListener(binding.v353TsnBInput) { sharedViewModel.updateORU35Data { v353tsnB = it.toString() } }
        setupSpinnerListener(binding.v353TsnCInput) { sharedViewModel.updateORU35Data { v353tsnC = it.toString() } }
    }

    private fun setupEditTextListenerWithValidation(
        editText: EditText,
        paramName: String,
        min: Double,
        max: Double,
        onTextChanged: (String) -> Unit
    ) {
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isUpdatingUIFromViewModel) return
                val newText = s?.toString() ?: ""

                validateEditText(editText, paramName, min, max)
                onTextChanged(newText)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupSpinnerListener(spinner: Spinner, onItemSelected: (Any?) -> Unit) {
        // Первый callback Spinner приходит автоматически при привязке слушателя.
        // Запоминаем позицию, чтобы отличить его от выбора пользователем, в том
        // числе от возврата на первый пункт (очистку поля).
        var lastPosition: Int? = null
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isUpdatingUIFromViewModel) {
                    lastPosition = position
                    return
                }
                val previousPosition = lastPosition
                lastPosition = position
                if (previousPosition == null || previousPosition == position) return

                val value = if (position == 0) "" else parent?.getItemAtPosition(position)
                onItemSelected(value)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun showCustomToast(message: String) {
        currentToast?.cancel()

        val layout = layoutInflater.inflate(R.layout.custom_toast, null)
        val text = layout.findViewById<TextView>(R.id.toast_text)
        text.text = message

        val toast = Toast(requireContext())
        toast.duration = Toast.LENGTH_LONG
        toast.view = layout
        toast.setGravity(android.view.Gravity.TOP, 0, 100)
        toast.show()

        currentToast = toast
    }

    override fun onDestroyView() {
        super.onDestroyView()
        currentToast?.cancel()
        currentToast = null
        _binding = null
    }
}
