package com.example.ps_inspection.ui.fragments.dialogs

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.ps_inspection.R
import com.example.ps_inspection.data.utils.VoiceParsedResult

class VoiceConfirmDialog : DialogFragment() {

    private var results: List<VoiceParsedResult> = emptyList()
    private var adapter: VoiceConfirmAdapter? = null
    private var restoredSelection: BooleanArray? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        results = arguments?.getParcelableArrayList("results") ?: emptyList()
        restoredSelection = savedInstanceState?.getBooleanArray(KEY_SELECTION)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_voice_confirm, null)
        val recyclerView = view.findViewById<RecyclerView>(R.id.recyclerView)
        val btnConfirm = view.findViewById<TextView>(R.id.btnConfirm)
        val btnCancel = view.findViewById<TextView>(R.id.btnCancel)

        val adapter = VoiceConfirmAdapter(results, restoredSelection)
        this.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter

        btnConfirm.setOnClickListener {
            val selected = adapter.getSelectedItems()
            if (selected.isNotEmpty()) {
                // Результат через Fragment Result API переживает пересоздание
                // Activity/фрагмента, в отличие от лямбды в памяти.
                parentFragmentManager.setFragmentResult(
                    RESULT_KEY,
                    Bundle().apply {
                        putParcelableArrayList(KEY_SELECTED, ArrayList(selected))
                    }
                )
                dismiss()
            } else {
                Toast.makeText(context, "Выберите хотя бы одно значение", Toast.LENGTH_SHORT).show()
            }
        }

        btnCancel.setOnClickListener {
            dismiss()
        }

        return AlertDialog.Builder(requireContext())
            .setView(view)
            .setTitle("🎤 Подтвердите ввод")
            .create()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        adapter?.getSelectionState()?.let { outState.putBooleanArray(KEY_SELECTION, it) }
    }

    companion object {
        const val RESULT_KEY = "voice_confirm_result"
        const val KEY_SELECTED = "selected_voice_results"
        private const val KEY_SELECTION = "voice_selection_state"

        fun newInstance(results: List<VoiceParsedResult>): VoiceConfirmDialog {
            val fragment = VoiceConfirmDialog()
            val args = Bundle()
            args.putParcelableArrayList("results", ArrayList(results))
            fragment.arguments = args
            return fragment
        }
    }
}

class VoiceConfirmAdapter(private val items: List<VoiceParsedResult>) :
    RecyclerView.Adapter<VoiceConfirmAdapter.ViewHolder>() {

    private val selectedItems: BooleanArray

    constructor(items: List<VoiceParsedResult>, initialSelection: BooleanArray?) : this(items) {
        if (initialSelection != null && initialSelection.size == items.size) {
            initialSelection.copyInto(selectedItems)
        }
    }

    init {
        // По умолчанию всё выбрано.
        selectedItems = BooleanArray(items.size) { true }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_voice_confirm, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, selectedItems[position]) { isChecked ->
            selectedItems[position] = isChecked
        }
    }

    override fun getItemCount(): Int = items.size

    fun getSelectedItems(): List<VoiceParsedResult> {
        return items.filterIndexed { index, _ -> selectedItems[index] }
    }

    fun getSelectionState(): BooleanArray = selectedItems.copyOf()

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val checkBox: CheckBox = itemView.findViewById(R.id.checkBox)
        private val textField: TextView = itemView.findViewById(R.id.textField)

        fun bind(item: VoiceParsedResult, isChecked: Boolean, onCheckedChange: (Boolean) -> Unit) {
            val prettyName = formatFieldName(item.fieldName)
            textField.text = "$prettyName → ${item.value}"
            checkBox.isChecked = isChecked
            checkBox.setOnCheckedChangeListener { _, checked ->
                onCheckedChange(checked)
            }
        }

        private fun formatFieldName(fieldName: String): String {
            return when (fieldName) {
                "tsn2" -> "2ТСН"
                "tsn3" -> "3ТСН"
                "tsn4" -> "4ТСН"
                "tt352tsnA" -> "ТТ-35 2ТСН А"
                "tt352tsnB" -> "ТТ-35 2ТСН В"
                "tt352tsnC" -> "ТТ-35 2ТСН С"
                "tt353tsnA" -> "ТТ-35 3ТСН А"
                "tt353tsnB" -> "ТТ-35 3ТСН В"
                "tt353tsnC" -> "ТТ-35 3ТСН С"
                "v352tsnA" -> "В-35 2ТСН А"
                "v352tsnB" -> "В-35 2ТСН В"
                "v352tsnC" -> "В-35 2ТСН С"
                "v353tsnA" -> "В-35 3ТСН А"
                "v353tsnB" -> "В-35 3ТСН В"
                "v353tsnC" -> "В-35 3ТСН С"
                else -> fieldName
            }
        }
    }
}
