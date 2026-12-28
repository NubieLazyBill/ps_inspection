package com.example.ps_inspection.ui.widgets

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.widget.AppCompatSpinner
import androidx.appcompat.widget.ListPopupWindow

import com.example.ps_inspection.R

/**
 * Spinner с компактным выпадающим списком, привязанным к самой строке ввода.
 * Показывает весь список (0.0…1.0) без радиокнопок; текущее значение подсвечено.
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
        // Показываем весь список, а не 5–6 строк. Если на экране не хватит
        // места снизу, центрируем список относительно строки ввода: иначе на
        // телефонах с другим масштабом экрана последние пункты обрезаются.
        val rowHeight = dp(40)
        // У всплывающего окна стандартный вертикальный padding (8dp сверху и
        // снизу) — добавляем его к запрошенной высоте, иначе последняя строка
        // обрезается.
        val totalHeight = count * rowHeight + dp(16)
        val screenHeight = resources.displayMetrics.heightPixels
        val location = IntArray(2)
        getLocationOnScreen(location)
        val top = (location[1] + height / 2 - totalHeight / 2)
            .coerceIn(0, (screenHeight - totalHeight - dp(8)).coerceAtLeast(0))
        popup.height = totalHeight
        popup.verticalOffset = top - (location[1] + height)
        popup.setAdapter(
            SpinnerPopupAdapter(context, items, current)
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
            // Если список всё же выше экрана, текущее значение будет видно.
            val scrollToCurrent = { list.setSelection(current) }
            scrollToCurrent()
            list.post(scrollToCurrent)
        }
        return true
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private class SpinnerPopupAdapter(
        context: Context,
        items: Array<String>,
        private val current: Int
    ) : ArrayAdapter<String>(context, R.layout.item_spinner_dropdown, items) {

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = super.getView(position, convertView, parent) as TextView
            view.setTextColor(if (position == current) 0xFF3F2C9A.toInt() else 0xFF1F2937.toInt())
            view.setTypeface(null, if (position == current) Typeface.BOLD else Typeface.NORMAL)
            view.setBackgroundColor(if (position == current) 0xFFEEE9FB.toInt() else Color.TRANSPARENT)
            return view
        }
    }
}
