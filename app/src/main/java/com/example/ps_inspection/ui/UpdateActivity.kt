package com.example.ps_inspection.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.ps_inspection.BuildConfig
import com.example.ps_inspection.R
import com.example.ps_inspection.data.services.UpdateCheckResult
import com.example.ps_inspection.data.services.UpdateInfo
import com.example.ps_inspection.data.services.UpdateManager
import com.example.ps_inspection.databinding.ActivityUpdateBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Экран проверки обновлений из GitHub Releases.
 * После проверки подписи передаёт APK системному установщику Android.
 */
class UpdateActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUpdateBinding
    private lateinit var updateManager: UpdateManager
    private var latestUpdate: UpdateInfo? = null
    private var downloadedFile: File? = null
    private var pendingInstallFile: File? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUpdateBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(findViewById<Toolbar>(R.id.toolbarUpdate))
        supportActionBar?.title = "Обновление приложения"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.tvUpdateCurrentVersion.text =
            "Установлена версия ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

        updateManager = UpdateManager(this)
        binding.btnUpdateRetry.setOnClickListener { checkForUpdates() }
        binding.btnUpdateAction.setOnClickListener { onActionClicked() }

        checkForUpdates()
    }

    override fun onResume() {
        super.onResume()
        val pending = pendingInstallFile
        if (pending != null && pending.exists() && canInstallPackages()) {
            pendingInstallFile = null
            startSystemInstaller(pending)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun checkForUpdates() {
        if (busy) return
        busy = true
        latestUpdate = null
        downloadedFile = null
        pendingInstallFile = null

        binding.tvUpdateStatus.text = "Проверяем обновления…"
        binding.tvUpdateVersion.visibility = View.GONE
        binding.tvUpdateNotes.visibility = View.GONE
        binding.tvUpdateError.visibility = View.GONE
        binding.progressUpdate.visibility = View.GONE
        binding.tvUpdateProgress.visibility = View.GONE
        binding.btnUpdateAction.visibility = View.GONE
        binding.btnUpdateRetry.isEnabled = false

        lifecycleScope.launch {
            when (val result = updateManager.checkLatestRelease()) {
                is UpdateCheckResult.Available -> {
                    busy = false
                    binding.btnUpdateRetry.isEnabled = true
                    showAvailable(result.update)
                }
                UpdateCheckResult.UpToDate -> {
                    busy = false
                    binding.btnUpdateRetry.isEnabled = true
                    binding.tvUpdateStatus.text = "У вас последняя версия"
                }
                is UpdateCheckResult.Error -> {
                    busy = false
                    binding.btnUpdateRetry.isEnabled = true
                    binding.tvUpdateStatus.text = "Не удалось проверить обновления"
                    binding.tvUpdateError.text = result.message
                    binding.tvUpdateError.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun showAvailable(update: UpdateInfo) {
        latestUpdate = update
        binding.tvUpdateStatus.text = "Доступно обновление"
        binding.tvUpdateVersion.text = "Версия ${update.versionName}"
        binding.tvUpdateVersion.visibility = View.VISIBLE
        binding.tvUpdateNotes.text = update.notes.ifBlank { "Описание изменений не указано." }
        binding.tvUpdateNotes.visibility = View.VISIBLE
        binding.tvUpdateError.visibility = View.GONE
        binding.btnUpdateAction.text = "Скачать и установить"
        binding.btnUpdateAction.isEnabled = true
        binding.btnUpdateAction.visibility = View.VISIBLE
    }

    private fun onActionClicked() {
        val readyFile = downloadedFile
        if (readyFile != null && readyFile.exists()) {
            launchInstaller(readyFile)
        } else {
            downloadUpdate()
        }
    }

    private fun downloadUpdate() {
        val update = latestUpdate ?: return
        if (busy) return
        busy = true
        downloadedFile = null
        pendingInstallFile = null

        binding.tvUpdateStatus.text = "Загрузка обновления…"
        binding.tvUpdateError.visibility = View.GONE
        binding.btnUpdateAction.isEnabled = false
        binding.btnUpdateRetry.isEnabled = false
        binding.progressUpdate.progress = 0
        binding.progressUpdate.visibility = View.VISIBLE
        binding.tvUpdateProgress.text = "0%"
        binding.tvUpdateProgress.visibility = View.VISIBLE

        val safeVersion = update.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val target = File(cacheDir, "updates/ps-inspection-$safeVersion.apk")

        lifecycleScope.launch {
            try {
                val file = updateManager.downloadUpdate(update, target) { downloaded, total ->
                    runOnUiThread {
                        if (total > 0) {
                            val percent = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                            binding.progressUpdate.progress = percent
                            binding.tvUpdateProgress.text =
                                "$percent%  ·  ${formatBytes(downloaded)} из ${formatBytes(total)}"
                        } else {
                            binding.tvUpdateProgress.text = formatBytes(downloaded)
                        }
                    }
                }

                binding.tvUpdateStatus.text = "Проверка подписи APK…"
                binding.tvUpdateProgress.text = "Проверяю контрольную сумму и сертификат…"
                withContext(Dispatchers.IO) {
                    updateManager.verifyDownloadedApk(file, update)
                }

                busy = false
                downloadedFile = file
                binding.progressUpdate.visibility = View.GONE
                binding.tvUpdateProgress.visibility = View.GONE
                binding.tvUpdateStatus.text = "Обновление готово к установке"
                binding.btnUpdateAction.text = "Установить"
                binding.btnUpdateAction.isEnabled = true
                binding.btnUpdateRetry.isEnabled = true
                launchInstaller(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                busy = false
                binding.btnUpdateAction.isEnabled = true
                binding.btnUpdateRetry.isEnabled = true
                binding.progressUpdate.visibility = View.GONE
                binding.tvUpdateProgress.visibility = View.GONE
                binding.tvUpdateStatus.text = "Не удалось загрузить обновление"
                binding.tvUpdateError.text = e.message ?: "Неизвестная ошибка"
                binding.tvUpdateError.visibility = View.VISIBLE
            }
        }
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            packageManager.canRequestPackageInstalls()

    private fun launchInstaller(apkFile: File) {
        if (!apkFile.exists()) {
            downloadedFile = null
            binding.btnUpdateAction.text = "Скачать и установить"
            binding.tvUpdateStatus.text = "Файл обновления не найден — скачайте заново"
            binding.btnUpdateAction.isEnabled = true
            return
        }
        if (!canInstallPackages()) {
            pendingInstallFile = apkFile
            Toast.makeText(
                this,
                "Разрешите установку из этого источника и вернитесь в приложение",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                Toast.makeText(this, "Не удалось открыть настройки: ${e.message}", Toast.LENGTH_LONG).show()
            }
            return
        }
        pendingInstallFile = null
        startSystemInstaller(apkFile)
    }

    private fun startSystemInstaller(apkFile: File) {
        try {
            val uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("APK", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // Явно выбираем системный установщик пакетов. Без этого Android
            // может показать общий выбор приложений (файловые менеджеры и т.п.).
            val installer = packageManager.queryIntentActivities(intent, 0)
                .firstOrNull { candidate ->
                    val info = candidate.activityInfo
                    info.packageName == "com.google.android.packageinstaller" ||
                        info.packageName == "com.android.packageinstaller" ||
                        info.name.contains("PackageInstaller", ignoreCase = true)
                }
            installer?.let { intent.setPackage(it.activityInfo.packageName) }
            startActivity(intent)
            binding.tvUpdateStatus.text = "Открыт системный установщик. Подтвердите обновление."
        } catch (e: Exception) {
            binding.tvUpdateStatus.text = "Не удалось открыть установщик"
            binding.tvUpdateError.text = e.message ?: "Ошибка"
            binding.tvUpdateError.visibility = View.VISIBLE
        }
    }

    private fun formatBytes(bytes: Long): String =
        String.format(Locale.getDefault(), "%.1f МБ", bytes / 1024.0 / 1024.0)
}
