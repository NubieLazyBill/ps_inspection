package com.example.ps_inspection.ui.widgets

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatSpinner

/**
 * Spinner, который открывает список выбора сразу на текущем показании.
 * Штатный выпадающий список на длинных массивах (0.0…1.0) часто открывается
 * сверху, и выбранное значение приходится искать прокруткой.
 */
class SelectionAwareSpinner @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.spinnerStyle
) : AppCompatSpinner(context, attrs, defStyleAttr) {

    /** В архивном просмотре spinner остаётся enabled (чтобы не обрезать текст), но не открывает выбор. */
    var isSelectionReadOnly: Boolean = false

    override fun performClick(): Boolean {
        if (!isEnabled || isSelectionReadOnly) return false
        val spinnerAdapter = adapter ?: return super.performClick()
        val count = spinnerAdapter.count
        if (count == 0) return false

        val items = Array(count) { index ->
            spinnerAdapter.getItem(index)?.toString().orEmpty()
        }
        val current = selectedItemPosition.coerceIn(0, count - 1)

        val dialog = AlertDialog.Builder(context)
            .setSingleChoiceItems(items, current) { dialog, which ->
                setSelection(which)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            val list = dialog.listView ?: return@setOnShowListener
            val showCurrent = {
                if (current in 0 until list.count) {
                    list.setSelectionFromTop(current, 0)
                }
            }
            showCurrent()
            list.post(showCurrent)
        }
        dialog.show()
        return true
    }
}
