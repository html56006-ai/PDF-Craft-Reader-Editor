package com.pdfcraft.editor

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.recyclerview.widget.RecyclerView
import com.pdfcraft.editor.databinding.ItemPdfFileBinding

class PdfFileAdapter(
    private val items: MutableList<PdfFileItem>,
    private val removeLabel: String,
    private val onItemClick: (PdfFileItem) -> Unit,
    private val onShareClick: (PdfFileItem) -> Unit,
    private val onRemoveClick: (PdfFileItem, Int) -> Unit
) : RecyclerView.Adapter<PdfFileAdapter.FileViewHolder>() {

    inner class FileViewHolder(val binding: ItemPdfFileBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FileViewHolder {
        val binding = ItemPdfFileBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return FileViewHolder(binding)
    }

    override fun onBindViewHolder(holder: FileViewHolder, position: Int) {
        val item = items[position]
        holder.binding.tvFileName.text = item.name
        holder.binding.tvFileMeta.text = "PDF Document"

        holder.binding.root.setOnClickListener {
            onItemClick(item)
        }

        holder.binding.btnMoreOptions.setOnClickListener { view ->
            val popup = PopupMenu(view.context, view)
            popup.menu.add(0, 1, 0, "Share")
            popup.menu.add(0, 2, 1, removeLabel)

            popup.setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    1 -> {
                        onShareClick(item)
                        true
                    }
                    2 -> {
                        val currentPos = holder.bindingAdapterPosition
                        if (currentPos != RecyclerView.NO_POSITION) {
                            onRemoveClick(item, currentPos)
                        }
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newItems: List<PdfFileItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
