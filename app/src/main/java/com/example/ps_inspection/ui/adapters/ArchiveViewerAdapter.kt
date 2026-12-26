package com.example.ps_inspection.ui.adapters

import android.graphics.Color
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.ps_inspection.data.utils.ArchiveFieldSection
import com.example.ps_inspection.databinding.ItemArchiveFieldBinding
import com.example.ps_inspection.databinding.ItemArchiveSectionHeaderBinding

/**
 * Плоский список для экрана просмотра архива: заголовок раздела + строки
 * «показатель — значение». Никаких обработчиков изменения здесь нет.
 */
class ArchiveViewerAdapter(sections: List<ArchiveFieldSection>) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed interface Row {
        data class Section(val title: String, val filled: Int, val total: Int) : Row
        data class Field(val label: String, val value: String) : Row
    }

    private val rows: List<Row> = buildList {
        for (section in sections) {
            val filled = section.fields.count { it.value.isNotBlank() && it.value.trim() != "○" }
            add(Row.Section(section.title, filled, section.fields.size))
            section.fields.forEach { add(Row.Field(it.label, it.value)) }
        }
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Section -> VIEW_TYPE_SECTION
        is Row.Field -> VIEW_TYPE_FIELD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_SECTION) {
            SectionViewHolder(ItemArchiveSectionHeaderBinding.inflate(inflater, parent, false))
        } else {
            FieldViewHolder(ItemArchiveFieldBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Section -> (holder as SectionViewHolder).bind(row)
            is Row.Field -> (holder as FieldViewHolder).bind(row)
        }
    }

    private class SectionViewHolder(
        private val binding: ItemArchiveSectionHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: Row.Section) {
            binding.tvArchiveSectionTitle.text =
                "${row.title}  ·  заполнено ${row.filled} из ${row.total}"
        }
    }

    private class FieldViewHolder(
        private val binding: ItemArchiveFieldBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: Row.Field) {
            binding.tvArchiveFieldLabel.text = row.label
            val raw = row.value.trim()
            if (raw.isBlank() || raw == "○") {
                binding.tvArchiveFieldValue.text = "—"
                binding.tvArchiveFieldValue.setTextColor(Color.parseColor("#9E9E9E"))
                binding.tvArchiveFieldValue.setTypeface(null, Typeface.NORMAL)
            } else {
                binding.tvArchiveFieldValue.text = when (raw) {
                    "+" -> "Соответствует (+)"
                    "−" -> "Не соответствует (−)"
                    else -> raw
                }
                binding.tvArchiveFieldValue.setTextColor(Color.parseColor("#222222"))
                binding.tvArchiveFieldValue.setTypeface(null, Typeface.BOLD)
            }
        }
    }

    private companion object {
        const val VIEW_TYPE_SECTION = 0
        const val VIEW_TYPE_FIELD = 1
    }
}
