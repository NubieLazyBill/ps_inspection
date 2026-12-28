package com.example.ps_inspection.ui.fragments.dialogs

//import android.R
import android.app.AlertDialog
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.DialogFragment
import com.example.ps_inspection.data.models.Photo
import com.example.ps_inspection.data.repositories.InspectionMediaManager
import com.example.ps_inspection.data.utils.EquipmentNames
import com.example.ps_inspection.ui.fragments.inspections.InspectionATG
import com.example.ps_inspection.ui.fragments.inspections.InspectionBuildings
import com.example.ps_inspection.ui.fragments.inspections.InspectionORU220
import com.example.ps_inspection.ui.fragments.inspections.InspectionORU35
import com.example.ps_inspection.ui.fragments.inspections.InspectionORU500
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.Intent
import android.util.Log
import com.example.ps_inspection.R


class MediaDialogFragment : DialogFragment() {
    private var inspectionId: String = ""
    private var equipmentName: String = ""
    private var readOnly: Boolean = false
    private lateinit var mediaManager: InspectionMediaManager
    private lateinit var gridLayout: GridLayout
    private var currentPhotos = listOf<Photo>()

    // 📸 Лаунчер для камеры
    private var currentPhotoUri: Uri? = null
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            currentPhotoUri?.let { uri ->
                savePhotoFromUri(uri)
            }
        }
        currentPhotoUri = null
    }

    // 🖼️ Лаунчер для галереи
    private val pickMedia = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { savePhotoFromUri(it) }
    }

    companion object {
        private const val KEY_CURRENT_PHOTO_URI = "KEY_CURRENT_PHOTO_URI"

        fun newInstance(
            inspectionId: String,
            equipment: String,
            readOnly: Boolean = false
        ) = MediaDialogFragment().apply {
            arguments = Bundle().apply {
                putString("INSPECTION_ID", inspectionId)
                putString("EQUIPMENT", equipment)
                putBoolean("READ_ONLY", readOnly)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inspectionId = arguments?.getString("INSPECTION_ID") ?: return
        equipmentName = arguments?.getString("EQUIPMENT") ?: return
        readOnly = arguments?.getBoolean("READ_ONLY", false) ?: false
        mediaManager = InspectionMediaManager(requireContext())
        currentPhotoUri = savedInstanceState?.getString(KEY_CURRENT_PHOTO_URI)?.let(Uri::parse)
        setStyle(STYLE_NORMAL, android.R.style.Theme_DeviceDefault_Light_Dialog)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        currentPhotoUri?.let { outState.putString(KEY_CURRENT_PHOTO_URI, it.toString()) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val root = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        // Заголовок
        root.addView(TextView(requireContext()).apply {
            text = "📷 ${EquipmentNames.canonical(equipmentName)}"
            textSize = 18f
            setPadding(0, 0, 0, 16)
            setTypeface(null, Typeface.BOLD)
        })

        // Сетка фото
        gridLayout = GridLayout(requireContext()).apply {
            columnCount = 3
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(gridLayout)

        // Кнопка добавления фото
        val btnAdd = Button(requireContext()).apply {
            text = "📸 Добавить фото"
        }
        root.addView(btnAdd, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        if (readOnly) {
            btnAdd.visibility = View.GONE
        }

        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        loadPhotosToGrid()
        if (!readOnly) {
            btnAdd.setOnClickListener { showAddPhotoOptions() }
        }

        return root
    }

    private fun showAddPhotoOptions() {
        val options = arrayOf("📸 Сделать фото", "🖼️ Выбрать из галереи")
        AlertDialog.Builder(requireContext())
            .setTitle("Добавить фото")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchCamera()
                    1 -> pickMedia.launch("image/*")
                }
            }.show()
    }

    private fun launchCamera() {
        try {
            val photoFile = createImageFile()
            currentPhotoUri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                photoFile
            )
            takePicture.launch(currentPhotoUri)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Ошибка камеры: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createImageFile(): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir = requireContext().getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)
        return File.createTempFile("IMG_${timeStamp}_", ".jpg", storageDir)
    }

    private fun savePhotoFromUri(uri: Uri) {
        try {
            val newPhoto = mediaManager.savePhoto(inspectionId, equipmentName, uri)

            if (newPhoto != null) {
                loadPhotosToGrid()

                // Обновляем состояние кнопок фото
                when (parentFragment) {
                    is InspectionATG -> (parentFragment as InspectionATG).refreshPhotoButtonsState()
                    is InspectionORU35 -> (parentFragment as InspectionORU35).refreshPhotoButtonsState()
                    is InspectionORU220 -> (parentFragment as InspectionORU220).refreshPhotoButtonsState()
                    is InspectionORU500 -> (parentFragment as InspectionORU500).refreshAllStates()
                    is InspectionBuildings -> (parentFragment as InspectionBuildings).refreshAllStates()
                }

                Toast.makeText(requireContext(), "Фото добавлено", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Ошибка сохранения фото", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadPhotosToGrid() {
        gridLayout.removeAllViews()
        currentPhotos = mediaManager.getPhotos(inspectionId, equipmentName)
            .sortedByDescending { it.timestamp }

        if (currentPhotos.isEmpty()) {
            val emptyText = TextView(requireContext()).apply {
                text = "📭 Нет фото"
                textSize = 14f
                gravity = android.view.Gravity.CENTER
                setPadding(0, 32, 0, 32)
            }
            gridLayout.addView(emptyText)
            return
        }

        currentPhotos.forEach { photo ->
            val container = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 200
                    height = 260
                    setMargins(8, 8, 8, 8)
                }
                isLongClickable = true
                isClickable = true
                // 🔧 Фон для визуальной обратной связи при нажатии
                setBackgroundColor(0x00000000)  // прозрачный, но кликабельный
            }

            val fullPath = mediaManager.getFullPhotoPath(inspectionId, equipmentName, photo.fileName)

            val imageView = ImageView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(200, 200)
                scaleType = ImageView.ScaleType.CENTER_CROP
                // 🔧 Отключаем кликабельность imageView, чтобы container мог перехватить long click
                isClickable = false
                isLongClickable = false
                isFocusable = false

                val bitmap = BitmapFactory.decodeFile(fullPath)
                if (bitmap != null) {
                    setImageBitmap(bitmap)
                }
            }
            container.addView(imageView)

            val dateLabel = TextView(requireContext()).apply {
                text = photo.getFormattedTimeShort()
                textSize = 10f
                gravity = android.view.Gravity.CENTER
                setPadding(0, 4, 0, 0)
                setTextColor(android.graphics.Color.GRAY)
                // 🔧 Отключаем кликабельность текста
                isClickable = false
                isLongClickable = false
                isFocusable = false
            }
            container.addView(dateLabel)

            // 🔧 Обычное нажатие → открыть фото
            container.setOnClickListener {
                val position = currentPhotos.indexOf(photo)
                showFullscreenPhoto(fullPath, position)
            }

            // Долгое нажатие (поделиться/удалить) доступно только в обычном осмотре.
            if (!readOnly) {
                container.setOnLongClickListener {
                    showPhotoActionDialog(photo) { action ->
                        when (action) {
                            "share" -> sharePhoto(fullPath)
                            "delete" -> deletePhoto(photo)
                        }
                    }
                    true
                }
            }

            gridLayout.addView(container)
        }
    }

    private fun showFullscreenPhoto(photoPath: String, position: Int = 0) {
        // Собираем пути всех фото
        val allPhotoPaths = currentPhotos.map {
            mediaManager.getFullPhotoPath(inspectionId, equipmentName, it.fileName)
        }
        val dialog = FullscreenPhotoDialog.newInstance(allPhotoPaths, position)
        dialog.show(childFragmentManager, "fullscreen_photo")
    }

    override fun onDestroyView() {
        super.onDestroyView()
    }

    private fun showPhotoActionDialog(photo: Photo, onAction: (String) -> Unit) {
        Log.d("MediaDialogFragment", "showPhotoActionDialog вызван! photo: ${photo.fileName}")

        // Временно убираем R.style.CustomDialogStyle
        androidx.appcompat.app.AlertDialog.Builder(requireActivity())
            .setTitle("📷 Действие с фото")
            .setMessage(photo.getFormattedTime())
            .setPositiveButton("📤 Отправить") { _, _ ->
                onAction("share")
            }
            .setNegativeButton("🗑️ Удалить") { _, _ ->
                showDeleteConfirmation(photo, onAction)
            }
            .setNeutralButton("❌ Отмена", null)
            .show()
    }

    private fun showDeleteConfirmation(photo: Photo, onAction: (String) -> Unit) {
        androidx.appcompat.app.AlertDialog.Builder(requireActivity())
            .setTitle("🗑️ Удалить фото?")
            .setMessage("Фото будет удалено безвозвратно. Продолжить?")
            .setPositiveButton("Да, удалить") { _, _ ->
                onAction("delete")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun sharePhoto(photoPath: String) {
        try {
            val photoFile = File(photoPath)
            if (!photoFile.exists()) {
                Toast.makeText(requireContext(), "Файл не найден", Toast.LENGTH_SHORT).show()
                return
            }

            val uri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                photoFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(Intent.createChooser(shareIntent, "Поделиться фото"))
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(requireContext(), "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deletePhoto(photo: Photo) {
        try {
            val success = mediaManager.deletePhoto(inspectionId, equipmentName, photo.fileName)
            if (success) {
                loadPhotosToGrid()

                // Обновляем состояние кнопок фото
                when (parentFragment) {
                    is InspectionATG -> (parentFragment as InspectionATG).refreshPhotoButtonsState()
                    is InspectionORU35 -> (parentFragment as InspectionORU35).refreshPhotoButtonsState()
                    is InspectionORU220 -> (parentFragment as InspectionORU220).refreshPhotoButtonsState()
                    is InspectionORU500 -> (parentFragment as InspectionORU500).refreshAllStates()
                    is InspectionBuildings -> (parentFragment as InspectionBuildings).refreshAllStates()
                }

                Toast.makeText(requireContext(), "Фото удалено", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Ошибка при удалении", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(requireContext(), "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
