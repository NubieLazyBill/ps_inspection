package com.example.ps_inspection.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ps_inspection.R
import com.example.ps_inspection.data.repositories.InspectionArchiveManager
import com.example.ps_inspection.data.utils.InspectionFieldCatalog
import com.example.ps_inspection.data.utils.ProgressCalculator
import com.example.ps_inspection.databinding.ActivityArchiveViewerBinding
import com.example.ps_inspection.ui.adapters.ArchiveViewerAdapter

/**
 * Полноэкранный просмотр сохранённого осмотра. Экран только читает JSON из
 * архива и ничего не записывает в текущий осмотр, SharedPreferences или архив.
 */
class ArchiveViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityArchiveViewerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val toolbar = findViewById<Toolbar>(R.id.toolbarArchiveViewer)
        setSupportActionBar(toolbar)
        supportActionBar?.title = "Просмотр осмотра"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val fileName = intent.getStringExtra(EXTRA_FILE_NAME)
        val archive = fileName?.let { InspectionArchiveManager(this).loadFromArchive(it) }
        if (archive == null) {
            Toast.makeText(this, "Не удалось открыть архивный осмотр", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val inspector = listOf(archive.inspectorPosition, archive.inspectorName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "—" }
        val temperature = archive.outdoorTemp.ifBlank { "—" }
        binding.tvArchiveMeta.text = buildString {
            append("Дата осмотра: ${archive.displayDate}\n")
            append("Осмотр выполнил: $inspector\n")
            append("t наружного воздуха: $temperature °C")
        }

        binding.tvArchiveProgress.text = listOf(
            "ОРУ-35 ${ProgressCalculator.calculateORU35(archive.oru35)}%",
            "ОРУ-220 ${ProgressCalculator.calculateORU220(archive.oru220)}%",
            "ОРУ-500 ${ProgressCalculator.calculateORU500(archive.oru500)}%",
            "АТГ ${ProgressCalculator.calculateATG(archive.atg)}%",
            "Здания ${ProgressCalculator.calculateBuildings(archive.buildings)}%"
        ).joinToString("  ·  ")

        binding.recyclerArchiveFields.layoutManager = LinearLayoutManager(this)
        binding.recyclerArchiveFields.adapter =
            ArchiveViewerAdapter(InspectionFieldCatalog.sections(archive))
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        const val EXTRA_FILE_NAME = "archive_file_name"
    }
}
