package com.pdfcraft.editor

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pdfcraft.editor.databinding.ActivityPdfViewerBinding
import com.pdfcraft.editor.databinding.ItemPdfPageBinding
import java.io.File
import java.io.FileOutputStream

class PdfViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPdfViewerBinding
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private val pageBitmaps = mutableListOf<Bitmap>()

    private var isPointerEnabled = false
    private var areBarsHidden = false
    private var isAutoRotateEnabled = true
    private var currentRotation = 0f
    private var scaleFactor = 1.0f
    private var currentUri: Uri? = null
    private var currentFileName: String = "Document.pdf"

    private lateinit var scaleDetector: ScaleGestureDetector
    private lateinit var gestureDetector: GestureDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPdfViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentFileName = intent.getStringExtra("pdf_name") ?: "Document.pdf"
        val uriString = intent.getStringExtra("pdf_uri")
        currentUri = uriString?.let { Uri.parse(it) }

        binding.tvViewerFileName.text = currentFileName
        binding.btnBackViewer.setOnClickListener { finish() }

        setupTouchInteractions()
        setupRotationControls()
        setupBottomActions()

        if (currentUri != null) {
            loadPdfPages(currentUri!!)
        } else {
            Toast.makeText(this, "Invalid PDF file", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun setupTouchInteractions() {
        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(1.0f, 3.5f)
                applyZoomAndRotation()
                return true
            }
        })

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (!isPointerEnabled) {
                    toggleBarsAndStatusBar()
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                scaleFactor = if (scaleFactor > 1.1f) 1.0f else 2.0f
                applyZoomAndRotation()
                return true
            }
        })

        binding.rvPdfPages.addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (isPointerEnabled && e.pointerCount == 1) {
                    moveHandPointer(e.x, e.y)
                    return true
                }
                return false
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                if (isPointerEnabled && e.pointerCount == 1) {
                    moveHandPointer(e.x, e.y)
                }
            }

            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
        })

        binding.pdfCanvasContainer.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)

            if (event.pointerCount >= 2) {
                scaleDetector.onTouchEvent(event)
                return@setOnTouchListener true
            }

            if (isPointerEnabled && event.pointerCount == 1) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        moveHandPointer(event.x, event.y)
                        return@setOnTouchListener true
                    }
                }
            }

            if (scaleFactor > 1.02f) {
                scaleDetector.onTouchEvent(event)
            }
            false
        }
    }

    private fun toggleBarsAndStatusBar() {
        areBarsHidden = !areBarsHidden
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (areBarsHidden) {
            binding.viewerTopBar.visibility = View.GONE
            binding.viewerBottomBar.visibility = View.GONE
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            controller.show(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            binding.viewerTopBar.visibility = View.VISIBLE
            binding.viewerBottomBar.visibility = View.VISIBLE
        }
    }

    private fun applyZoomAndRotation() {
        binding.rvPdfPages.pivotX = binding.rvPdfPages.width / 2f
        binding.rvPdfPages.pivotY = binding.rvPdfPages.height / 2f
        binding.rvPdfPages.scaleX = scaleFactor
        binding.rvPdfPages.scaleY = scaleFactor
        binding.rvPdfPages.rotation = currentRotation
        binding.tvZoomBadge.text = "${(scaleFactor * 100).toInt()}%"
    }

    private fun moveHandPointer(x: Float, y: Float) {
        if (binding.ivVirtualPointer.visibility != View.VISIBLE) {
            binding.ivVirtualPointer.visibility = View.VISIBLE
        }
        val maxX = (binding.pdfCanvasContainer.width - binding.ivVirtualPointer.width).coerceAtLeast(0).toFloat()
        val maxY = (binding.pdfCanvasContainer.height - binding.ivVirtualPointer.height).coerceAtLeast(0).toFloat()
        binding.ivVirtualPointer.translationX = x.coerceIn(0f, maxX)
        binding.ivVirtualPointer.translationY = y.coerceIn(0f, maxY)
    }

    private fun setupRotationControls() {
        binding.btnRotatePage.setOnClickListener {
            currentRotation = (currentRotation + 90f) % 360f
            applyZoomAndRotation()
        }

        binding.btnAutoRotateToggle.setOnClickListener {
            isAutoRotateEnabled = !isAutoRotateEnabled
            if (isAutoRotateEnabled) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                binding.btnAutoRotateToggle.text = "Auto: ON"
                binding.btnAutoRotateToggle.setBackgroundColor(0xFF2E7D32.toInt())
            } else {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                currentRotation = 0f
                applyZoomAndRotation()
                binding.btnAutoRotateToggle.text = "Auto: OFF"
                binding.btnAutoRotateToggle.setBackgroundColor(0xFFC62828.toInt())
            }
        }
    }

    private fun setupBottomActions() {
        binding.actionViewMode.setOnClickListener {
            scaleFactor = 1.0f
            currentRotation = 0f
            applyZoomAndRotation()
            binding.rvPdfPages.layoutManager = LinearLayoutManager(this)
            Toast.makeText(this, "Continuous Scroll View", Toast.LENGTH_SHORT).show()
        }

        binding.actionEditMode.setOnClickListener {
            val options = arrayOf("Add Text to Page 1", "Highlight Page 1", "Add Signature to Page 1")
            AlertDialog.Builder(this)
                .setTitle("Edit PDF")
                .setItems(options) { _, which ->
                    val mode = when (which) {
                        0 -> "Add Text"
                        1 -> "Highlight"
                        else -> "Sign"
                    }
                    promptAndSaveEdit(mode)
                }
                .show()
        }

        binding.actionManageMode.setOnClickListener {
            val info = "File: $currentFileName\nTotal Pages: ${pageBitmaps.size}\nZoom: ${(scaleFactor * 100).toInt()}%"
            AlertDialog.Builder(this)
                .setTitle("Document Details")
                .setMessage(info)
                .setPositiveButton("Save Page 1 as PNG") { _, _ ->
                    saveFirstPageImage()
                }
                .setNegativeButton("Close", null)
                .show()
        }

        binding.actionShareMode.setOnClickListener {
            currentUri?.let { uri ->
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(share, "Share PDF"))
            }
        }

        binding.actionPointerToggle.setOnClickListener {
            isPointerEnabled = !isPointerEnabled
            if (isPointerEnabled) {
                binding.ivVirtualPointer.visibility = View.VISIBLE
                val centerX = (binding.pdfCanvasContainer.width / 2f) - (binding.ivVirtualPointer.width / 2f)
                val centerY = (binding.pdfCanvasContainer.height / 2f) - (binding.ivVirtualPointer.height / 2f)
                moveHandPointer(centerX.coerceAtLeast(0f), centerY.coerceAtLeast(0f))
                binding.tvPointerActionLabel.text = "Pointer ON"
                binding.tvPointerActionLabel.setTextColor(0xFF69F0AE.toInt())
                Toast.makeText(this, "Pointer ON — Touch screen to move hand", Toast.LENGTH_SHORT).show()
            } else {
                binding.ivVirtualPointer.visibility = View.GONE
                binding.tvPointerActionLabel.text = "Pointer OFF"
                binding.tvPointerActionLabel.setTextColor(0xFFFF8A80.toInt())
                Toast.makeText(this, "Pointer OFF", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun promptAndSaveEdit(mode: String) {
        val input = EditText(this)
        input.hint = if (mode == "Sign") "Enter signature" else "Enter text"
        AlertDialog.Builder(this)
            .setTitle(mode)
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty() && pageBitmaps.isNotEmpty()) {
                    try {
                        val doc = PdfDocument()
                        pageBitmaps.forEachIndexed { idx, srcBmp ->
                            val bmp = srcBmp.copy(Bitmap.Config.ARGB_8888, true)
                            if (idx == 0) {
                                val canvas = Canvas(bmp)
                                if (mode == "Highlight") {
                                    val hl = Paint().apply { color = Color.parseColor("#66FFEB3B") }
                                    canvas.drawRect(30f, 60f, (bmp.width - 30).toFloat(), 110f, hl)
                                }
                                val paint = Paint().apply {
                                    color = if (mode == "Sign") Color.parseColor("#1E88E5") else Color.parseColor("#E53935")
                                    textSize = 24f
                                    isFakeBoldText = true
                                }
                                canvas.drawText(text, 40f, 96f, paint)
                            }
                            val pInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, idx + 1).create()
                            val p = doc.startPage(pInfo)
                            p.canvas.drawBitmap(bmp, 0f, 0f, null)
                            doc.finishPage(p)
                        }
                        val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                        if (!outDir.exists()) outDir.mkdirs()
                        val outFile = File(outDir, "PDFCraft_Edited_${System.currentTimeMillis()}.pdf")
                        FileOutputStream(outFile).use { doc.writeTo(it) }
                        doc.close()
                        Toast.makeText(this, "Saved: ${outFile.name}", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveFirstPageImage() {
        if (pageBitmaps.isEmpty()) return
        try {
            val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
            if (!outDir.exists()) outDir.mkdirs()
            val file = File(outDir, "Page1_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                pageBitmaps[0].compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            Toast.makeText(this, "Saved ${file.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadPdfPages(uri: Uri) {
        try {
            fileDescriptor = contentResolver.openFileDescriptor(uri, "r")
            if (fileDescriptor != null) {
                pdfRenderer = PdfRenderer(fileDescriptor!!)
                val renderer = pdfRenderer!!
                for (i in 0 until renderer.pageCount) {
                    val page = renderer.openPage(i)
                    val bitmap = Bitmap.createBitmap(
                        page.width * 2,
                        page.height * 2,
                        Bitmap.Config.ARGB_8888
                    )
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageBitmaps.add(bitmap)
                    page.close()
                }

                binding.rvPdfPages.layoutManager = LinearLayoutManager(this)
                binding.rvPdfPages.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                        val b = ItemPdfPageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                        return object : RecyclerView.ViewHolder(b.root) {}
                    }

                    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                        val b = ItemPdfPageBinding.bind(holder.itemView)
                        b.ivSinglePage.setImageBitmap(pageBitmaps[position])
                        b.root.setOnClickListener {
                            if (!isPointerEnabled) {
                                toggleBarsAndStatusBar()
                            }
                        }
                    }

                    override fun getItemCount(): Int = pageBitmaps.size
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot open PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            pageBitmaps.forEach { it.recycle() }
            pageBitmaps.clear()
            pdfRenderer?.close()
            fileDescriptor?.close()
        } catch (_: Exception) {
        }
    }
}
