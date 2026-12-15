package com.pdfcraft.editor

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.recyclerview.widget.RecyclerView
import com.pdfcraft.editor.databinding.ItemPdfFileBinding
import java.util.Date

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

        val dateStr = DateFormat.format("MM/dd/yyyy", Date(item.timestamp))
        val sizeStr = if (item.sizeBytes > 0L) {
            Formatter.formatShortFileSize(holder.itemView.context, item.sizeBytes)
        } else {
            "Document"
        }
        holder.binding.tvFileMeta.text = "$dateStr • $sizeStr"

        holder.binding.ivFileIcon.setImageResource(R.drawable.ic_pdf_vector_logo)
        loadFirstPageThumbnail(holder, item)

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

    private fun loadFirstPageThumbnail(holder: FileViewHolder, item: PdfFileItem) {
        if (!item.name.lowercase().endsWith(".pdf")) return
        try {
            val uri = Uri.parse(item.uriString)
            val pfd = holder.itemView.context.contentResolver.openFileDescriptor(uri, "r") ?: return
            pfd.use { fd ->
                val renderer = PdfRenderer(fd)
                renderer.use { r ->
                    if (r.pageCount > 0) {
                        val page = r.openPage(0)
                        page.use { p ->
                            val thumbW = (p.width * 0.5f).toInt().coerceAtLeast(80)
                            val thumbH = (p.height * 0.5f).toInt().coerceAtLeast(100)
                            val bitmap = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
                            p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            holder.binding.ivFileIcon.setImageBitmap(bitmap)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newItems: List<PdfFileItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
