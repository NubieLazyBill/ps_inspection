package com.example.ps_inspection.ui.fragments

import android.graphics.Color
import android.graphics.PorterDuff
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.ps_inspection.R
import com.example.ps_inspection.databinding.FragmentHomeScreenBinding
import com.example.ps_inspection.ui.ArchiveViewerActivity
import com.example.ps_inspection.data.utils.ProgressCalculator

/**
 * Меню архивного осмотра: выглядит как обычный выбор маршрутной карты,
 * но карточки открывают те же экраны осмотра в режиме только просмотра.
 */
class ArchiveHomeFragment : Fragment() {

    private var _binding: FragmentHomeScreenBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeScreenBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val archive = (requireActivity() as ArchiveViewerActivity).archive

        // Голубоватый фон и постоянный баннер в Activity помогают не спутать архив
        // с текущим осмотром.
        binding.ivBackground.setColorFilter(
            Color.argb(150, 21, 101, 192),
            PorterDuff.Mode.SRC_ATOP
        )
        binding.tvSubtitle.text = "📁 Архив · ${archive.displayDate} · только просмотр"
        binding.etOutdoorTemp.setText(archive.outdoorTemp)
        binding.etOutdoorTemp.isEnabled = false
        binding.btnRefreshWeather.visibility = View.GONE
        val inspector = listOf(archive.inspectorPosition, archive.inspectorName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "—" }
        binding.tvWeatherCondition.text = "Осмотр выполнил: $inspector"
        binding.bottomBar.visibility = View.GONE

        updateCardProgress(binding.tvProgressOru35, ProgressCalculator.calculateORU35(archive.oru35))
        updateCardProgress(binding.tvProgressOru220, ProgressCalculator.calculateORU220(archive.oru220))
        updateCardProgress(binding.tvProgressAtg, ProgressCalculator.calculateATG(archive.atg))
        updateCardProgress(binding.tvProgressOru500, ProgressCalculator.calculateORU500(archive.oru500))
        updateCardProgress(binding.tvProgressBuildings, ProgressCalculator.calculateBuildings(archive.buildings))
        updateCardProgress(binding.tvProgressPipelines, ProgressCalculator.calculatePipelines(archive.buildings))

        binding.cardOru35.setOnClickListener {
            findNavController().navigate(R.id.action_archiveHome_to_archiveORU35)
        }
        binding.cardOru220.setOnClickListener {
            findNavController().navigate(R.id.action_archiveHome_to_archiveORU220)
        }
        binding.cardOru500.setOnClickListener {
            findNavController().navigate(R.id.action_archiveHome_to_archiveORU500)
        }
        binding.cardAtg.setOnClickListener {
            findNavController().navigate(R.id.action_archiveHome_to_archiveATG)
        }
        binding.cardBuildings.setOnClickListener {
            findNavController().navigate(R.id.action_archiveHome_to_archiveBuildings)
        }
        binding.cardPipelines.setOnClickListener {
            findNavController().navigate(R.id.action_archiveHome_to_archivePipelines)
        }
    }

    private fun updateCardProgress(textView: TextView, progress: Int) {
        textView.text = "$progress%"
        when {
            progress == 0 -> {
                textView.setTextColor(0xFF9E9E9E.toInt())
                textView.setBackgroundResource(R.drawable.bg_progress_empty)
            }
            progress < 100 -> {
                textView.setTextColor(0xFFFF9800.toInt())
                textView.setBackgroundResource(R.drawable.bg_progress_partial)
            }
            else -> {
                textView.setTextColor(0xFF4CAF50.toInt())
                textView.setBackgroundResource(R.drawable.bg_progress_complete)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
