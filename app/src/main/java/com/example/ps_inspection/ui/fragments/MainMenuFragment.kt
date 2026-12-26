package com.example.ps_inspection.ui.fragments

import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.ps_inspection.R
import com.example.ps_inspection.databinding.FragmentMainMenuBinding
import com.example.ps_inspection.data.repositories.AutoSaveManager
import com.example.ps_inspection.data.repositories.LastInspectionManager
import com.example.ps_inspection.data.repositories.UserManager
import android.content.DialogInterface
import android.view.Menu
import android.view.MenuInflater
import android.widget.Button
import androidx.lifecycle.ViewModelProvider
import com.example.ps_inspection.viewmodel.SharedInspectionViewModel
import android.widget.PopupMenu
import androidx.appcompat.widget.Toolbar
import android.view.MenuItem
import com.example.ps_inspection.data.repositories.SettingsManager
import com.example.ps_inspection.data.services.UpdateCheckResult
import com.example.ps_inspection.data.services.UpdateManager
import com.example.ps_inspection.ui.UpdateActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


class MainMenuFragment : Fragment() {
    private var _binding: FragmentMainMenuBinding? = null
    private val binding get() = _binding!!

    private lateinit var userManager: UserManager
    private lateinit var autoSaveManager: AutoSaveManager
    private lateinit var lastInspectionManager: LastInspectionManager
    private lateinit var sharedViewModel: SharedInspectionViewModel

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMainMenuBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        userManager = UserManager(requireContext())
        userManager.addNewUsersIfNeeded()  // ← ДОБАВИТЬ ЭТУ СТРОКУ
        autoSaveManager = AutoSaveManager(requireContext())
        lastInspectionManager = LastInspectionManager(requireContext())
        sharedViewModel = ViewModelProvider(requireActivity())[SharedInspectionViewModel::class.java]

        updateUserDisplay()

        // ✅ ИСПРАВЛЕНО: проверяем, есть ли выбранный пользователь
        if (!userManager.hasSelectedUser()) {
            showUserSelectionWithPasswordDialog(isFirstLaunch = true)
        }
        if (userManager.hasSelectedUser()) {
            checkUpdatesSilently()
        }

        binding.cardUserSelect.setOnClickListener {
            showUserSelectionWithPasswordDialog(isFirstLaunch = false)
        }

        // КНОПКА "ПРОДОЛЖИТЬ ОСМОТР"
        binding.cardStartInspection.setOnClickListener {
            findNavController().navigate(R.id.action_mainMenu_to_homeScreen)
        }

        // НОВАЯ КНОПКА "НОВЫЙ ОСМОТР"
        binding.cardNewInspection.setOnClickListener {
            showNewInspectionConfirmDialog()
        }

        binding.cardArchive.setOnClickListener {
            findNavController().navigate(R.id.action_mainMenu_to_archiveFragment)
        }

        binding.cardGraphs.setOnClickListener {
            findNavController().navigate(R.id.action_mainMenu_to_graphsFragment)
        }
    }

    private fun showUserSelectionWithPasswordDialog(isFirstLaunch: Boolean = false) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_user_selection_with_password, null)
        val spinnerUser = dialogView.findViewById<Spinner>(R.id.spinnerUser)
        val etPassword = dialogView.findViewById<EditText>(R.id.etPassword)
        val tvError = dialogView.findViewById<TextView>(R.id.tvError)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btnConfirm)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)

        val users = userManager.getUsers()
        val userNames = users.map { "${it.name} (${it.position})" }.toTypedArray()
        var selectedUser = users.first()

        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, userNames)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerUser.adapter = adapter

        spinnerUser.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedUser = users[position]
                tvError.visibility = View.GONE
                etPassword.text?.clear()
                // Свои люди: подсказка с паролем выбрана осознанно.
                etPassword.hint = "Пароль (например: ${selectedUser.getPassword()})"
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Устанавливаем подсказку для первого пользователя
        etPassword.hint = "Пароль (например: ${users.first().getPassword()})"

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setCancelable(!isFirstLaunch)
            .create()

        // Обработчики кнопок ДО показа диалога
        btnConfirm.setOnClickListener {
            val rawPassword = etPassword.text.toString()
            // Очищаем от пробелов, переносов строк и других скрытых символов
            val password = rawPassword
                .trim()
                .replace("\n", "")
                .replace("\r", "")
                .replace("\t", "")

            if (password.isEmpty()) {
                tvError.text = "Введите пароль"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            if (userManager.checkPassword(selectedUser, password)) {
                userManager.saveCurrentUser(selectedUser)
                updateUserDisplay()
                dialog.dismiss()
                if (isFirstLaunch) {
                    Toast.makeText(requireContext(), "Добро пожаловать, ${selectedUser.name}!", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(requireContext(), "Выбран: ${selectedUser.name}", Toast.LENGTH_SHORT).show()
                }
            } else {
                tvError.text = "Неверный пароль! Попробуйте снова."
                tvError.visibility = View.VISIBLE
                etPassword.text?.clear()
            }
        }

        btnCancel.setOnClickListener {
            if (!isFirstLaunch) {
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showNewInspectionConfirmDialog() {
        val hasAutoSave = autoSaveManager.hasAutoSave()
        val hasLastInspection = lastInspectionManager.hasSavedInspection()

        val message = if (hasAutoSave) {
            "⚠️ ВНИМАНИЕ!\n\nОбнаружены несохранённые данные текущего осмотра.\n\nПри начале нового осмотра все несохранённые данные будут УТЕРЯНЫ безвозвратно!\n\nВы уверены, что хотите начать новый осмотр?"
        } else {
            "⚠️ Вы уверены, что хотите начать новый осмотр?\n\nТекущие данные будут сброшены."
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("🔄 Новый осмотр")
            .setMessage(message)
            .setPositiveButton("✅ Да, начать новый") { _, _ ->
                autoSaveManager.clearAutoSave()
                lastInspectionManager.clearLastInspection()
                sharedViewModel.clearAllData()
                sharedViewModel.initCommentStorage(requireContext())

                Toast.makeText(requireContext(), "Начат новый осмотр", Toast.LENGTH_SHORT).show()
                findNavController().navigate(R.id.action_mainMenu_to_homeScreen)
            }
            .setNegativeButton("❌ Отмена", null)
            .create()

        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(requireContext().getColor(R.color.teal_700))
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(requireContext().getColor(R.color.gray_600))
    }

    private fun showAboutDialog() {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_about, null)
        val tvVersion = dialogView.findViewById<TextView>(R.id.tvVersion)

        // Получаем версию через PackageManager
        val versionName = try {
            context?.packageManager?.getPackageInfo(context?.packageName ?: "", 0)?.versionName ?: "2.5.4"
        } catch (e: Exception) {
            "2.5.4"
        }

        tvVersion.text = "Версия $versionName"

        val dialog = AlertDialog.Builder(requireContext(), R.style.TransparentDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        dialog.show()

        val btnClose = dialogView.findViewById<Button>(R.id.btnClose)
        btnClose?.setOnClickListener {
            dialog.dismiss()
        }
    }

    private fun updateUserDisplay() {
        val user = userManager.getCurrentUser()
        val initials = user.name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
        binding.tvUserInitials.text = initials
        binding.tvUserName.text = user.name.split(" ").first()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true) // Включаем меню во фрагменте
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.main_menu_options, menu)
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.menu_settings -> {
                showSettingsDialog()  // ← ВЫЗЫВАЕМ ДИАЛОГ НАСТРОЕК
                true
            }
            R.id.menu_check_updates -> {
                startActivity(Intent(requireContext(), UpdateActivity::class.java))
                true
            }
            R.id.menu_about -> {
                showAboutDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /**
     * Автопроверка обновлений не чаще раза в сутки. Если доступен новый релиз,
     * предлагаем открыть экран обновления; «Позже» больше не беспокоит для этого тега.
     */
    private fun checkUpdatesSilently() {
        val prefs = requireContext().getSharedPreferences("app_update_prefs", Context.MODE_PRIVATE)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        if (prefs.getString("last_auto_check_date", null) == today) return
        prefs.edit().putString("last_auto_check_date", today).apply()

        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = UpdateManager(requireContext()).checkLatestRelease()) {
                is UpdateCheckResult.Available -> {
                    if (!isAdded || _binding == null) return@launch
                    if (prefs.getString("last_prompted_tag", null) == result.update.tagName) return@launch
                    prefs.edit().putString("last_prompted_tag", result.update.tagName).apply()
                    var message = result.update.notes.ifBlank { "Доступна новая версия приложения." }
                    if (message.length > 1200) message = message.take(1200) + "…"
                    AlertDialog.Builder(requireContext())
                        .setTitle("Доступно обновление ${result.update.versionName}")
                        .setMessage(message)
                        .setPositiveButton("Обновить") { _, _ ->
                            startActivity(Intent(requireContext(), UpdateActivity::class.java))
                        }
                        .setNegativeButton("Позже", null)
                        .show()
                }
                UpdateCheckResult.UpToDate -> Unit
                is UpdateCheckResult.Error -> Unit
            }
        }
    }

    private fun showSettingsDialog() {
        val settingsManager = SettingsManager(requireContext())
        val isEnabled = settingsManager.areHintsEnabled()

        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_settings, null)
        val switchHints = dialogView.findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.switchHints)

        switchHints.isChecked = isEnabled

        AlertDialog.Builder(requireContext())
            .setTitle("⚙️ Настройки")
            .setView(dialogView)
            .setPositiveButton("Сохранить") { _, _ ->
                settingsManager.setHintsEnabled(switchHints.isChecked)
                Toast.makeText(requireContext(),
                    if (switchHints.isChecked) "Включено" else "Отключено",
                    Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
