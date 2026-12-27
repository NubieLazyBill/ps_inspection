package com.example.ps_inspection.ui.widgets

import android.content.Context
import android.util.AttributeSet
import android.widget.ArrayAdapter
import android.widget.ListView
import androidx.appcompat.widget.AppCompatSpinner
import androidx.appcompat.widget.ListPopupWindow
import kotlin.math.min

/**
 * Spinner с компактным выпадающим списком, привязанным к самой строке ввода.
 * Список открывается сразу на текущем показании: штатный dropdown на длинных
 * массивах (0.0…1.0) часто показывает верх списка, и выбранное значение
 * приходится искать прокруткой.
 */
class SelectionAwareSpinner @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.spinnerStyle
) : AppCompatSpinner(context, attrs, defStyleAttr) {

    /** В архивном просмотре spinner остаётся enabled (чтобы не обрезать текст), но не открывает выбор. */
    var isSelectionReadOnly: Boolean = false

    private var activePopup: ListPopupWindow? = null

    override fun performClick(): Boolean {
        if (!isEnabled || isSelectionReadOnly) return false
        val spinnerAdapter = adapter ?: return super.performClick()
        val count = spinnerAdapter.count
        if (count == 0) return false

        val items = Array(count) { index ->
            spinnerAdapter.getItem(index)?.toString().orEmpty()
        }
        val current = selectedItemPosition.coerceIn(0, count - 1)

        activePopup?.dismiss()
        val popup = ListPopupWindow(context)
        activePopup = popup
        popup.anchorView = this
        popup.isModal = true
        popup.width = width.coerceAtLeast(dp(130))
        // Компактный список (~5–6 строк), а не почти во весь экран.
        val rowHeight = height.takeIf { it > 0 } ?: dp(48)
        popup.height = min(rowHeight * count, dp(300))
        popup.setAdapter(
            ArrayAdapter(
                context,
                android.R.layout.simple_list_item_single_choice,
                items
            )
        )
        popup.setOnItemClickListener { _, _, position, _ ->
            setSelection(position)
            popup.dismiss()
        }
        popup.setOnDismissListener {
            if (activePopup === popup) activePopup = null
        }
        popup.show()

        // ListPopupWindow после show() иногда оставляет список наверху даже при
        // setSelection(). Явно ставим выбранную строку первой видимой.
        popup.listView?.let { list ->
            list.choiceMode = ListView.CHOICE_MODE_SINGLE
            list.setItemChecked(current, true)
            val scrollToCurrent = {
                if (current in 0 until list.count) {
                    list.setSelectionFromTop(current, 0)
                }
            }
            scrollToCurrent()
            list.post(scrollToCurrent)
        }
        return true
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
