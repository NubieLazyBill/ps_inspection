package com.example.ps_inspection.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupActionBarWithNavController
import com.example.ps_inspection.R
import com.example.ps_inspection.data.repositories.InspectionArchiveData
import com.example.ps_inspection.data.repositories.InspectionArchiveManager
import com.example.ps_inspection.databinding.ActivityArchiveViewerBinding
import com.example.ps_inspection.viewmodel.SharedInspectionViewModel

/**
 * Просмотр архивного осмотра в тех же экранах, что и обычный осмотр,
 * но в режиме только чтения. Данные загружаются в отдельный экземпляр
 * SharedInspectionViewModel этой Activity и никогда не автосохраняются.
 */
class ArchiveViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityArchiveViewerBinding
    lateinit var archive: InspectionArchiveData
        private set
    private val viewModel: SharedInspectionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val fileName = intent.getStringExtra(EXTRA_FILE_NAME)
        val loaded = fileName?.let { InspectionArchiveManager(this).loadFromArchive(it) }
        if (loaded == null) {
            Toast.makeText(this, "Не удалось открыть архивный осмотр", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        archive = loaded
        viewModel.loadArchivePreview(loaded)
        // Комментарии в архиве тоже доступны для просмотра. ViewModel находится
        // в isPreviewMode, поэтому изменения из диалогов заблокированы, а
        // автосохранение не сработает.
        viewModel.initCommentStorage(this)

        binding = ActivityArchiveViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbarArchiveViewer)

        val navHost = supportFragmentManager.findFragmentById(R.id.navHostArchive) as NavHostFragment
        setupActionBarWithNavController(navHost.navController)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    override fun onSupportNavigateUp(): Boolean {
        val navHost = supportFragmentManager.findFragmentById(R.id.navHostArchive) as? NavHostFragment
        if (navHost?.navController?.navigateUp() == true) return true
        finish()
        return true
    }

    companion object {
        const val EXTRA_FILE_NAME = "archive_file_name"
    }
}
