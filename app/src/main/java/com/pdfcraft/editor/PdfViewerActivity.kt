package com.pdfcraft.editor

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pdfcraft.editor.databinding.ActivityPdfViewerBinding

class PdfViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPdfViewerBinding
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var currentPage: PdfRenderer.Page? = null
    private var pageIndex = 0
    private var isPointerEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPdfViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val fileName = intent.getStringExtra("pdf_name") ?: "Document.pdf"
        val uriString = intent.getStringExtra("pdf_uri")

        binding.tvViewerFileName.text = fileName
        binding.btnBackViewer.setOnClickListener { finish() }

        setupPointerMode()
        setupPageButtons()

        if (uriString != null) {
            openRenderer(Uri.parse(uriString))
        } else {
            Toast.makeText(this, "Invalid PDF file", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun setupPointerMode() {
        binding.btnTogglePointer.setOnClickListener {
            isPointerEnabled = !isPointerEnabled
            if (isPointerEnabled) {
                binding.btnTogglePointer.text = "Pointer: ON"
                binding.ivVirtualPointer.visibility = View.VISIBLE
                binding.lineHighlightGuide.visibility = View.VISIBLE
                Toast.makeText(this, "Touch or slide on page to move pointer", Toast.LENGTH_SHORT).show()
            } else {
                binding.btnTogglePointer.text = "Pointer: OFF"
                binding.ivVirtualPointer.visibility = View.GONE
                binding.lineHighlightGuide.visibility = View.GONE
            }
        }

        binding.pdfCanvasContainer.setOnTouchListener { _, event ->
            if (!isPointerEnabled) {
                return@setOnTouchListener false
            }
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    movePointerTo(event.x, event.y)
                    true
                }
                else -> true
            }
        }
    }

    private fun movePointerTo(x: Float, y: Float) {
        val maxX = (binding.pdfCanvasContainer.width - binding.ivVirtualPointer.width).coerceAtLeast(0).toFloat()
        val maxY = (binding.pdfCanvasContainer.height - binding.ivVirtualPointer.height).coerceAtLeast(0).toFloat()

        val clampedX = x.coerceIn(0f, maxX)
        val clampedY = y.coerceIn(0f, maxY)

        binding.ivVirtualPointer.translationX = clampedX
        binding.ivVirtualPointer.translationY = clampedY

        val guideY = y.coerceIn(0f, binding.pdfCanvasContainer.height.toFloat())
        binding.lineHighlightGuide.translationY = guideY
    }

    private fun setupPageButtons() {
        binding.btnPrevPage.setOnClickListener {
            if (pageIndex > 0) {
                renderPage(pageIndex - 1)
            }
        }
        binding.btnNextPage.setOnClickListener {
            val count = pdfRenderer?.pageCount ?: 0
            if (pageIndex + 1 < count) {
                renderPage(pageIndex + 1)
            }
        }
    }

    private fun openRenderer(uri: Uri) {
        try {
            fileDescriptor = contentResolver.openFileDescriptor(uri, "r")
            if (fileDescriptor != null) {
                pdfRenderer = PdfRenderer(fileDescriptor!!)
                renderPage(0)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot open PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun renderPage(index: Int) {
        val renderer = pdfRenderer ?: return
        if (index < 0 || index >= renderer.pageCount) return

        currentPage?.close()
        pageIndex = index
        val page = renderer.openPage(index)
        currentPage = page

        val bitmap = Bitmap.createBitmap(
            page.width * 2,
            page.height * 2,
            Bitmap.Config.ARGB_8888
        )
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        binding.ivPdfPage.setImageBitmap(bitmap)

        binding.tvPageCounter.text = "Page ${index + 1} / ${renderer.pageCount}"
        binding.btnPrevPage.isEnabled = index > 0
        binding.btnNextPage.isEnabled = index + 1 < renderer.pageCount
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            currentPage?.close()
            pdfRenderer?.close()
            fileDescriptor?.close()
        } catch (_: Exception) {
        }
    }
}
