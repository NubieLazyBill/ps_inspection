package com.example.ps_inspection.ui.fragments.inspections

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.example.ps_inspection.R
import com.example.ps_inspection.data.repositories.SettingsManager

/**
 * Одно поле осмотра, для которого нужно показать значение из предыдущего осмотра.
 */
data class InspectionHintTarget(
    val view: View?,
    val previousValue: String?,
    val label: String
)

/**
 * Подсказки «как на ОРУ-35»: при фокусе на пустом EditText, открытии Spinner
 * или нажатии на ещё не заполненную кнопку-переключатель показывается Toast
 * со значением из прошлого осмотра.
 */
object InspectionHints {

    fun apply(context: Context, targets: List<InspectionHintTarget>) {
        if (!SettingsManager(context).areHintsEnabled()) return

        for (target in targets) {
            val view = target.view ?: continue
            val rawValue = target.previousValue?.trim().orEmpty()
            if (!hasUsefulValue(rawValue)) continue
            val messageValue = if (view is ImageButton) formatButtonState(rawValue) else rawValue

            when (view) {
                is EditText -> view.setOnFocusChangeListener { _, hasFocus ->
                    if (hasFocus && view.text.toString().isEmpty()) {
                        show(context, "📌 ${target.label}: последнее $messageValue")
                    }
                }

                is Spinner -> attachTouchHint(view) {
                    if (view.selectedItemPosition == 0) {
                        show(context, "📌 ${target.label}: последнее '$messageValue'")
                    }
                }

                is ImageButton -> attachTouchHint(view) {
                    if ((view.tag as? String ?: "○") == "○") {
                        show(context, "📌 ${target.label}: последнее $messageValue")
                    }
                }
            }
        }
    }

    private fun hasUsefulValue(value: String): Boolean =
        value.isNotBlank() && value != "○" && value != "-" && value != "null" &&
            value != "Выберите" && value != "- - - -"

    private fun formatButtonState(value: String): String = when (value) {
        "+" -> "соответствует (+)"
        "−" -> "не соответствует (−)"
        else -> value
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouchHint(view: View, onTouchUp: () -> Unit) {
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) onTouchUp()
            false
        }
    }

    private fun show(context: Context, message: String) {
        val layout = LayoutInflater.from(context).inflate(R.layout.custom_toast, null)
        layout.findViewById<TextView>(R.id.toast_text).text = message
        val toast = Toast(context)
        toast.duration = Toast.LENGTH_LONG
        toast.view = layout
        toast.setGravity(Gravity.TOP, 0, 100)
        toast.show()
    }
}
