package com.example.ps_inspection.ui.fragments.inspections

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.ps_inspection.R
import com.example.ps_inspection.data.models.Comment
import com.example.ps_inspection.data.models.InspectionBuildingsData
import com.example.ps_inspection.data.repositories.InspectionMediaManager
import com.example.ps_inspection.data.repositories.LastInspectionManager
import com.example.ps_inspection.databinding.FragmentInspectionPipelinesBinding
import com.example.ps_inspection.ui.fragments.dialogs.CommentsDialogFragment
import com.example.ps_inspection.ui.fragments.dialogs.MediaDialogFragment
import com.example.ps_inspection.viewmodel.SharedInspectionViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Отдельный пункт карты осмотров «Трубопроводы и пломбы».
 * Данные хранятся в InspectionBuildingsData, чтобы не ломать старые архивы
 * и единый формат сохранения.
 */
class InspectionPipelines : Fragment() {

    private var _binding: FragmentInspectionPipelinesBinding? = null
    private val binding get() = _binding!!

    private val sharedViewModel: SharedInspectionViewModel by activityViewModels()
    private lateinit var mediaManager: InspectionMediaManager
    private val lastInspectionManager: LastInspectionManager by lazy {
        LastInspectionManager(requireContext())
    }

    private var isUpdatingUIFromViewModel = false
    private val commentButtons = mutableMapOf<ImageButton, String>()
    private val mediaButtons = mutableMapOf<ImageButton, String>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInspectionPipelinesBinding.inflate(inflater, container, false)
        mediaManager = InspectionMediaManager(requireContext())
        return binding.root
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
        updateCommentButtonsState(sharedViewModel.buildingsComments.value)
        setupPreviousValueHints()

        binding.inspectionScroll.bindRememberedScroll(sharedViewModel, "pipelines")
    }

    private fun updateUIFromData(data: InspectionBuildingsData) {
        isUpdatingUIFromViewModel = true
        updateButtonState(binding.btnPipelineOru500, data.pipelineOru500)
        updateButtonState(binding.btnPipelineOru220, data.pipelineOru220)
        updateButtonState(binding.btnPipelineOru35, data.pipelineOru35)
        updateButtonState(binding.btnReserveAtgSealDrain, data.reserveAtgSealDrain)
        updateButtonState(binding.btnReserveAtgSealOpen, data.reserveAtgSealOpen)
        updateButtonState(binding.btnReserveR500SealDrain, data.reserveR500SealDrain)
        updateButtonState(binding.btnReserveR500SealOpen, data.reserveR500SealOpen)
        isUpdatingUIFromViewModel = false
    }

    private fun setupInputListeners() {
        setupButtonListener(binding.btnPipelineOru500) { state ->
            sharedViewModel.updateBuildingsData { pipelineOru500 = state }
        }
        setupButtonListener(binding.btnPipelineOru220) { state ->
            sharedViewModel.updateBuildingsData { pipelineOru220 = state }
        }
        setupButtonListener(binding.btnPipelineOru35) { state ->
            sharedViewModel.updateBuildingsData { pipelineOru35 = state }
        }
        setupButtonListener(binding.btnReserveAtgSealDrain) { state ->
            sharedViewModel.updateBuildingsData { reserveAtgSealDrain = state }
        }
        setupButtonListener(binding.btnReserveAtgSealOpen) { state ->
            sharedViewModel.updateBuildingsData { reserveAtgSealOpen = state }
        }
        setupButtonListener(binding.btnReserveR500SealDrain) { state ->
            sharedViewModel.updateBuildingsData { reserveR500SealDrain = state }
        }
        setupButtonListener(binding.btnReserveR500SealOpen) { state ->
            sharedViewModel.updateBuildingsData { reserveR500SealOpen = state }
        }
    }

    private fun setupButtonListener(button: ImageButton, onStateChanged: (String) -> Unit) {
        button.setOnClickListener {
            if (isUpdatingUIFromViewModel) return@setOnClickListener
            val newState = when (button.tag as? String ?: "○") {
                "○" -> "+"
                "+" -> "−"
                "−" -> "○"
                else -> "○"
            }
            button.tag = newState
            setButtonIconForState(button, newState)
            onStateChanged(newState)
        }
        if (button.tag == null) {
            button.tag = "○"
            button.setImageResource(R.drawable.ic_state_normal)
        }
    }

    private fun updateButtonState(button: ImageButton, state: String) {
        button.tag = state
        setButtonIconForState(button, state)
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

    private fun setupMediaButtons() {
        addMediaButton(binding.btnMediaPipelineOru500, "Трубопроводы ОРУ-500")
        addMediaButton(binding.btnMediaPipelineOru220, "Трубопроводы ОРУ-220")
        addMediaButton(binding.btnMediaPipelineOru35, "Трубопроводы ОРУ-35")
        addMediaButton(binding.btnMediaReserveAtg, "Резервная фаза АТГ")
        addMediaButton(binding.btnMediaReserveR500, "Резервная фаза Р-500")

        addCommentButton(binding.btnCommentPipelineOru500, "Трубопроводы ОРУ-500")
        addCommentButton(binding.btnCommentPipelineOru220, "Трубопроводы ОРУ-220")
        addCommentButton(binding.btnCommentPipelineOru35, "Трубопроводы ОРУ-35")
        addCommentButton(binding.btnCommentReserveAtg, "Резервная фаза АТГ")
        addCommentButton(binding.btnCommentReserveR500, "Резервная фаза Р-500")
    }

    private fun addMediaButton(button: ImageButton, equipmentKey: String) {
        mediaButtons[button] = equipmentKey
        button.setOnClickListener {
            MediaDialogFragment.newInstance("current_inspection", equipmentKey, sharedViewModel.isPreviewMode)
                .show(childFragmentManager, "media_${equipmentKey.replace(" ", "_")}")
        }
    }

    private fun addCommentButton(button: ImageButton, equipmentKey: String) {
        commentButtons[button] = equipmentKey
        button.setOnClickListener {
            CommentsDialogFragment.newInstance(equipmentKey, "BUILDINGS", sharedViewModel.isPreviewMode)
                .show(parentFragmentManager, "comment_${equipmentKey.replace(" ", "_")}")
        }
    }

    private fun updatePhotoButtonsState() {
        mediaButtons.forEach { (button, equipmentKey) ->
            val hasPhotos = mediaManager.hasPhotos("current_inspection", equipmentKey)
            button.setColorFilter(
                ContextCompat.getColor(
                    requireContext(),
                    if (hasPhotos) R.color.green else R.color.gray
                )
            )
        }
    }

    private fun updateCommentButtonsState(commentsMap: Map<String, List<Comment>>) {
        commentButtons.forEach { (button, key) ->
            val hasComments = commentsMap[key]?.isNotEmpty() == true
            button.setColorFilter(
                ContextCompat.getColor(
                    requireContext(),
                    if (hasComments) R.color.green else R.color.gray
                )
            )
        }
    }

    private fun setupPreviousValueHints() {
        if (sharedViewModel.isPreviewMode) {
            applyArchiveReadOnlyMode(requireView(), "Трубопроводы и пломбы")
            return
        }

        val previous = lastInspectionManager.getLastBuildingsData()
        val localValues: Map<String, String> = if (previous == null) emptyMap() else mapOf(
            "Трубопроводы ОРУ-500" to previous.pipelineOru500,
            "Трубопроводы ОРУ-220" to previous.pipelineOru220,
            "Трубопроводы ОРУ-35" to previous.pipelineOru35,
            "Резервная фаза АТГ пломбы слив" to previous.reserveAtgSealDrain,
            "Резервная фаза АТГ пломбы открыто" to previous.reserveAtgSealOpen,
            "Резервная фаза Р-500 пломбы слив" to previous.reserveR500SealDrain,
            "Резервная фаза Р-500 пломбы открыто" to previous.reserveR500SealOpen
        )
        val hintViews: Map<String, View> = mapOf(
            "Трубопроводы ОРУ-500" to binding.btnPipelineOru500,
            "Трубопроводы ОРУ-220" to binding.btnPipelineOru220,
            "Трубопроводы ОРУ-35" to binding.btnPipelineOru35,
            "Резервная фаза АТГ пломбы слив" to binding.btnReserveAtgSealDrain,
            "Резервная фаза АТГ пломбы открыто" to binding.btnReserveAtgSealOpen,
            "Резервная фаза Р-500 пломбы слив" to binding.btnReserveR500SealDrain,
            "Резервная фаза Р-500 пломбы открыто" to binding.btnReserveR500SealOpen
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
