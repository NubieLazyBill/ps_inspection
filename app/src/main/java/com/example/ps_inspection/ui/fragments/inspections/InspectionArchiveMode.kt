package com.example.ps_inspection.ui.fragments.inspections

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner

import com.example.ps_inspection.ui.widgets.SelectionAwareSpinner

/**
 * Включает режим просмотра архивного осмотра на обычном экране осмотра:
 * все поля и кнопки действий отключаются, а фон становится светло-голубым,
 * чтобы экран архива визуально отличался от текущего осмотра.
 */
fun applyArchiveReadOnlyMode(root: View, screenTitle: String) {
    root.setBackgroundColor(Color.parseColor("#E8F2FC"))
    root.contentDescription = "Архив · $screenTitle · только просмотр"
    disableInteractiveViews(root)
}

private fun disableInteractiveViews(view: View) {
    if (view is SelectionAwareSpinner) {
        // Не выключаем Spinner совсем: в disabled-состоянии AppCompat обрезает
        // выбранное значение. Достаточно запретить открытие списка.
        view.isSelectionReadOnly = true
        view.isFocusable = false
        view.isClickable = false
        view.isLongClickable = false
    } else if (view is ImageButton && isMediaOrCommentButton(view)) {
        // Фото и комментарии в архиве можно смотреть: диалоги получают флаг
        // readOnly и не показывают кнопок добавления/редактирования/удаления.
        view.isEnabled = true
    } else if (view is EditText || view is Spinner || view is Button || view is ImageButton) {
        view.isEnabled = false
        view.isFocusable = false
        view.isClickable = false
        view.isLongClickable = false
    }
    if (view is ViewGroup) {
        for (index in 0 until view.childCount) {
            disableInteractiveViews(view.getChildAt(index))
        }
    }
}

private fun isMediaOrCommentButton(view: ImageButton): Boolean {
    if (view.id == View.NO_ID) return false
    return try {
        val name = view.resources.getResourceEntryName(view.id)
        name.startsWith("btnMedia") || name.startsWith("btnComment")
    } catch (_: Exception) {
        false
    }
}
