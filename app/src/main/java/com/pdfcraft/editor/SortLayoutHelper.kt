package com.pdfcraft.editor

import android.content.Context
import android.view.LayoutInflater
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.pdfcraft.editor.databinding.DialogSortLayoutBinding

data class SortLayoutConfig(
    var isGrid: Boolean = false,
    var sortBy: String = "NAME", // MODIFIED, NAME, SIZE
    var ascending: Boolean = true
)

object SortLayoutHelper {

    fun showDialog(
        context: Context,
        current: SortLayoutConfig,
        onApply: (SortLayoutConfig) -> Unit
    ) {
        val dialog = BottomSheetDialog(context)
        val binding = DialogSortLayoutBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)

        var tempGrid = current.isGrid
        var tempSortBy = current.sortBy
        var tempAsc = current.ascending

        fun refreshVisuals() {
            if (tempGrid) {
                binding.btnLayoutGrid.setBackgroundColor(0xFFE8F0FE.toInt())
                binding.btnLayoutGrid.setTextColor(0xFF1A73E8.toInt())
                binding.btnLayoutList.setBackgroundColor(0xFFF3F4F6.toInt())
                binding.btnLayoutList.setTextColor(0xFF111827.toInt())
            } else {
                binding.btnLayoutList.setBackgroundColor(0xFFE8F0FE.toInt())
                binding.btnLayoutList.setTextColor(0xFF1A73E8.toInt())
                binding.btnLayoutGrid.setBackgroundColor(0xFFF3F4F6.toInt())
                binding.btnLayoutGrid.setTextColor(0xFF111827.toInt())
            }

            setOptionState(binding.optSortModified, "Last modified", tempSortBy == "MODIFIED")
            setOptionState(binding.optSortName, "Name", tempSortBy == "NAME")
            setOptionState(binding.optSortSize, "File Size", tempSortBy == "SIZE")

            setOptionState(binding.optOrderAsc, "A-Z", tempAsc)
            setOptionState(binding.optOrderDesc, "Z-A", !tempAsc)
        }

        binding.btnLayoutGrid.setOnClickListener {
            tempGrid = true
            refreshVisuals()
        }
        binding.btnLayoutList.setOnClickListener {
            tempGrid = false
            refreshVisuals()
        }
        binding.optSortModified.setOnClickListener {
            tempSortBy = "MODIFIED"
            refreshVisuals()
        }
        binding.optSortName.setOnClickListener {
            tempSortBy = "NAME"
            refreshVisuals()
        }
        binding.optSortSize.setOnClickListener {
            tempSortBy = "SIZE"
            refreshVisuals()
        }
        binding.optOrderAsc.setOnClickListener {
            tempAsc = true
            refreshVisuals()
        }
        binding.optOrderDesc.setOnClickListener {
            tempAsc = false
            refreshVisuals()
        }

        binding.btnSortCancel.setOnClickListener { dialog.dismiss() }
        binding.btnSortOk.setOnClickListener {
            onApply(SortLayoutConfig(tempGrid, tempSortBy, tempAsc))
            dialog.dismiss()
        }

        refreshVisuals()
        dialog.show()
    }

    private fun setOptionState(view: TextView, label: String, selected: Boolean) {
        if (selected) {
            view.text = "$label   ✓"
            view.setTextColor(0xFF1A73E8.toInt())
        } else {
            view.text = label
            view.setTextColor(0xFF111827.toInt())
        }
    }

    fun applyToRecycler(
        context: Context,
        recyclerView: RecyclerView,
        rawList: List<PdfFileItem>,
        adapter: PdfFileAdapter,
        config: SortLayoutConfig
    ) {
        recyclerView.layoutManager = if (config.isGrid) {
            GridLayoutManager(context, 2)
        } else {
            LinearLayoutManager(context)
        }

        val sorted = when (config.sortBy) {
            "MODIFIED" -> if (config.ascending) rawList.sortedBy { it.timestamp } else rawList.sortedByDescending { it.timestamp }
            "SIZE" -> if (config.ascending) rawList.sortedBy { it.sizeBytes } else rawList.sortedByDescending { it.sizeBytes }
            else -> if (config.ascending) rawList.sortedBy { it.name.lowercase() } else rawList.sortedByDescending { it.name.lowercase() }
        }
        adapter.updateList(sorted)
    }
}
