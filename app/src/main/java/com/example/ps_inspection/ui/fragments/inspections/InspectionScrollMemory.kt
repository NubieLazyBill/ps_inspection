package com.example.ps_inspection.ui.fragments.inspections

import android.widget.ScrollView
import com.example.ps_inspection.viewmodel.SharedInspectionViewModel

/**
 * Запоминает позицию прокрутки экрана осмотра.
 *
 * При переходе назад фрагмент уничтожается, а при повторном входе создаётся
 * заново и ScrollView начинает с нуля. Позиция хранится в Activity-scoped
 * SharedInspectionViewModel, поэтому возврат на экран происходит на ту же ячейку.
 */
fun ScrollView.bindRememberedScroll(viewModel: SharedInspectionViewModel, key: String) {
    val savedY = viewModel.getInspectionScroll(key)
    if (savedY > 0) {
        post { scrollTo(0, savedY) }
    }
    setOnScrollChangeListener { _, _, scrollY, _, _ ->
        viewModel.rememberInspectionScroll(key, scrollY)
    }
}
