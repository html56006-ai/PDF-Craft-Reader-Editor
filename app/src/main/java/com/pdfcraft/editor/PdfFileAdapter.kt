package com.pdfcraft.editor

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.recyclerview.widget.RecyclerView
import com.pdfcraft.editor.databinding.ItemPdfFileBinding
import java.util.Date
import java.util.concurrent.Executors

class PdfFileAdapter(
    private val items: MutableList<PdfFileItem>,
    private val removeLabel: String,
    private val onItemClick: (PdfFileItem) -> Unit,
    private val onShareClick: (PdfFileItem) -> Unit,
    private val onRemoveClick: (PdfFileItem, Int) -> Unit
) : RecyclerView.Adapter<PdfFileAdapter.FileViewHolder>() {

    private val thumbExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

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
        holder.binding.ivFileIcon.tag = item.uriString

        if (item.name.lowercase().endsWith(".pdf") && item.uriString.isNotBlank()) {
            val targetUri = item.uriString
            val appContext = holder.itemView.context.applicationContext
            thumbExecutor.execute {
                val bmp = renderThumbnailBitmap(appContext, targetUri)
                if (bmp != null) {
                    mainHandler.post {
                        if (holder.binding.ivFileIcon.tag == targetUri) {
                            holder.binding.ivFileIcon.setImageBitmap(bmp)
                        }
                    }
                }
            }
        }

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

    private fun renderThumbnailBitmap(context: android.content.Context, uriStr: String): Bitmap? {
        return try {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    if (renderer.pageCount > 0) {
                        renderer.openPage(0).use { page ->
                            val thumbW = (page.width * 0.35f).toInt().coerceIn(60, 180)
                            val thumbH = (page.height * 0.35f).toInt().coerceIn(80, 240)
                            val bitmap = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    } else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newItems: List<PdfFileItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
