package com.example.ps_inspection.data.utils

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

/**
 * Запуск системного распознавания речи для ОРУ-35.
 *
 * Раньше приложение не запрашивало RECORD_AUDIO и проверяло resolveActivity без
 * <queries> — на Android 11+ это могло выглядеть как «сервис не найден» либо
 * диктовка просто не запускалась. Теперь разрешение запрашивается по-настоящему,
 * а у распознавателя берётся несколько вариантов расшифровки: парсер выберет
 * тот, в котором удалось разобрать больше показаний.
 */
class VoiceInputManager(private val fragment: Fragment) {

    private var onResultCallback: ((List<String>) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

    private val permissionContract = fragment.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchRecognizer()
        } else {
            deliverError("Нужно разрешение на использование микрофона. Включите его в настройках приложения")
        }
    }

    private val voiceContract = fragment.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val candidates = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.filter { it.isNotBlank() }
                .orEmpty()
            if (candidates.isNotEmpty()) {
                deliverResult(candidates)
            } else {
                deliverError("Речь не распознана — попробуйте ещё раз")
            }
        } else {
            // Пользователь закрыл распознавание кнопкой «назад»/«отмена».
            clearCallbacks()
        }
    }

    fun startVoiceRecognition(
        onResult: (List<String>) -> Unit,
        onError: (String) -> Unit
    ) {
        val context = fragment.context
        if (context == null) {
            onError("Не удалось запустить голосовой ввод")
            return
        }
        onResultCallback = onResult
        onErrorCallback = onError

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            deliverError("На устройстве не найден сервис распознавания речи")
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionContract.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        launchRecognizer()
    }

    private fun launchRecognizer() {
        val context = fragment.context
        if (context == null) {
            deliverError("Не удалось запустить голосовой ввод")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "ОРУ-35: назовите оборудование, фазу и показание")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }
        try {
            voiceContract.launch(intent)
        } catch (e: ActivityNotFoundException) {
            deliverError("На устройстве не найден сервис распознавания речи")
        } catch (e: SecurityException) {
            deliverError("Нет разрешения на использование микрофона")
        }
    }

    private fun deliverResult(candidates: List<String>) {
        val callback = onResultCallback
        clearCallbacks()
        callback?.invoke(candidates)
    }

    private fun deliverError(message: String) {
        val callback = onErrorCallback
        clearCallbacks()
        callback?.invoke(message)
    }

    private fun clearCallbacks() {
        onResultCallback = null
        onErrorCallback = null
    }
}
