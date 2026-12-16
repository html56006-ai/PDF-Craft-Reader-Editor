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
import android.os.Handler
import android.os.Looper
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
import java.util.concurrent.Executors

class PdfViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPdfViewerBinding
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var totalPageCount = 0

    private val renderExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pageCache = mutableMapOf<Int, Bitmap>()

    private var isPointerEnabled = false
    private var isDraggingPointer = false
    private var pointerTouchOffsetX = 0f
    private var pointerTouchOffsetY = 0f
    private var pointerColorMode = 0 // 0 = Shiny Red, 1 = Dark Red, 2 = Pure White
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

        applyPointerColor()
        setupTouchInteractions()
        setupRotationControls()
        setupBottomActions()

        if (currentUri != null) {
            openPdfRendererAsync(currentUri!!)
        } else {
            Toast.makeText(this, "Invalid PDF file", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun applyPointerColor() {
        when (pointerColorMode) {
            0 -> {
                binding.ivVirtualPointer.setColorFilter(Color.parseColor("#FF1744"))
                binding.btnPointerColor.text = "Red"
            }
            1 -> {
                binding.ivVirtualPointer.setColorFilter(Color.parseColor("#7F0000"))
                binding.btnPointerColor.text = "Dark Red"
            }
            else -> {
                binding.ivVirtualPointer.setColorFilter(Color.parseColor("#FFFFFF"))
                binding.btnPointerColor.text = "White"
            }
        }
    }

    private fun setupTouchInteractions() {
        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(0.8f, 4.0f)
                applyZoomAndRotation()
                return true
            }
        })

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (!isDraggingPointer) {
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
                if (e.pointerCount >= 2) {
                    isDraggingPointer = false
                    scaleDetector.onTouchEvent(e)
                    return true
                }

                if (isPointerEnabled) {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            if (isTouchOnHandPointer(e.x, e.y)) {
                                isDraggingPointer = true
                                pointerTouchOffsetX = e.x - binding.ivVirtualPointer.translationX
                                pointerTouchOffsetY = e.y - binding.ivVirtualPointer.translationY
                                return true
                            }
                            isDraggingPointer = false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (isDraggingPointer) {
                                moveHandPointer(e.x - pointerTouchOffsetX, e.y - pointerTouchOffsetY)
                                return true
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (isDraggingPointer) {
                                isDraggingPointer = false
                                return true
                            }
                        }
                    }
                }

                gestureDetector.onTouchEvent(e)
                return false
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                if (e.pointerCount >= 2) {
                    scaleDetector.onTouchEvent(e)
                    return
                }
                if (isPointerEnabled && isDraggingPointer) {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_MOVE -> {
                            moveHandPointer(e.x - pointerTouchOffsetX, e.y - pointerTouchOffsetY)
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            isDraggingPointer = false
                        }
                    }
                }
            }

            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
        })

        binding.pdfCanvasContainer.setOnTouchListener { _, event ->
            if (event.pointerCount >= 2) {
                isDraggingPointer = false
                scaleDetector.onTouchEvent(event)
                return@setOnTouchListener true
            }
            if (isPointerEnabled) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (isTouchOnHandPointer(event.x, event.y)) {
                            isDraggingPointer = true
                            pointerTouchOffsetX = event.x - binding.ivVirtualPointer.translationX
                            pointerTouchOffsetY = event.y - binding.ivVirtualPointer.translationY
                            return@setOnTouchListener true
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (isDraggingPointer) {
                            moveHandPointer(event.x - pointerTouchOffsetX, event.y - pointerTouchOffsetY)
                            return@setOnTouchListener true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isDraggingPointer) {
                            isDraggingPointer = false
                            return@setOnTouchListener true
                        }
                    }
                }
            }
            gestureDetector.onTouchEvent(event)
            false
        }
    }

    private fun isTouchOnHandPointer(x: Float, y: Float): Boolean {
        if (binding.ivVirtualPointer.visibility != View.VISIBLE) return false
        val pad = 28f
        val left = binding.ivVirtualPointer.translationX - pad
        val top = binding.ivVirtualPointer.translationY - pad
        val right = binding.ivVirtualPointer.translationX + binding.ivVirtualPointer.width + pad
        val bottom = binding.ivVirtualPointer.translationY + binding.ivVirtualPointer.height + pad
        return x in left..right && y in top..bottom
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
        binding.btnPointerColor.setOnClickListener {
            pointerColorMode = (pointerColorMode + 1) % 3
            applyPointerColor()
        }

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
            val info = "File: $currentFileName\nTotal Pages: $totalPageCount\nZoom: ${(scaleFactor * 100).toInt()}%"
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
            isDraggingPointer = false
            if (isPointerEnabled) {
                binding.ivVirtualPointer.visibility = View.VISIBLE
                val centerX = (binding.pdfCanvasContainer.width / 2f) - (binding.ivVirtualPointer.width / 2f)
                val centerY = (binding.pdfCanvasContainer.height / 2f) - (binding.ivVirtualPointer.height / 2f)
                moveHandPointer(centerX.coerceAtLeast(0f), centerY.coerceAtLeast(0f))
                binding.tvPointerActionLabel.text = "Pointer ON"
                binding.tvPointerActionLabel.setTextColor(0xFF69F0AE.toInt())
                Toast.makeText(this, "Pointer ON — Drag hand to move, scroll freely elsewhere", Toast.LENGTH_SHORT).show()
            } else {
                binding.ivVirtualPointer.visibility = View.GONE
                binding.tvPointerActionLabel.text = "Pointer OFF"
                binding.tvPointerActionLabel.setTextColor(0xFFFF8A80.toInt())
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
                if (text.isNotEmpty() && totalPageCount > 0) {
                    renderExecutor.execute {
                        try {
                            val renderer = pdfRenderer ?: return@execute
                            val doc = PdfDocument()
                            for (idx in 0 until renderer.pageCount) {
                                val page = renderer.openPage(idx)
                                val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                page.close()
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
                                bmp.recycle()
                            }
                            val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                            if (!outDir.exists()) outDir.mkdirs()
                            val outFile = File(outDir, "PDFCraft_Edited_${System.currentTimeMillis()}.pdf")
                            FileOutputStream(outFile).use { doc.writeTo(it) }
                            doc.close()
                            mainHandler.post {
                                Toast.makeText(this, "Saved: ${outFile.name}", Toast.LENGTH_LONG).show()
                            }
                        } catch (e: Exception) {
                            mainHandler.post {
                                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveFirstPageImage() {
        renderExecutor.execute {
            try {
                val renderer = pdfRenderer ?: return@execute
                if (renderer.pageCount > 0) {
                    val page = renderer.openPage(0)
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                    if (!outDir.exists()) outDir.mkdirs()
                    val file = File(outDir, "Page1_${System.currentTimeMillis()}.png")
                    FileOutputStream(file).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                    }
                    bmp.recycle()
                    mainHandler.post {
                        Toast.makeText(this, "Saved ${file.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun openPdfRendererAsync(uri: Uri) {
        renderExecutor.execute {
            try {
                val pfd = contentResolver.openFileDescriptor(uri, "r")
                fileDescriptor = pfd
                if (pfd != null) {
                    val renderer = PdfRenderer(pfd)
                    pdfRenderer = renderer
                    totalPageCount = renderer.pageCount
                }
            } catch (e: Exception) {
                mainHandler.post {
                    Toast.makeText(this, "Cannot open PDF: ${e.message}", Toast.LENGTH_SHORT).show()
                    finish()
                }
                return@execute
            }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                binding.rvPdfPages.layoutManager = LinearLayoutManager(this)
                binding.rvPdfPages.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                        val b = ItemPdfPageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                        return object : RecyclerView.ViewHolder(b.root) {}
                    }

                    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                        val b = ItemPdfPageBinding.bind(holder.itemView)
                        b.ivSinglePage.setImageBitmap(null)
                        b.ivSinglePage.tag = position

                        val cached = pageCache[position]
                        if (cached != null && !cached.isRecycled) {
                            b.ivSinglePage.setImageBitmap(cached)
                        } else {
                            renderExecutor.execute {
                                val bmp = renderSinglePage(position)
                                if (bmp != null) {
                                    if (pageCache.size > 12) {
                                        val firstKey = pageCache.keys.firstOrNull()
                                        if (firstKey != null) {
                                            pageCache.remove(firstKey)?.recycle()
                                        }
                                    }
                                    pageCache[position] = bmp
                                    mainHandler.post {
                                        if (b.ivSinglePage.tag == position && !isFinishing && !isDestroyed) {
                                            b.ivSinglePage.setImageBitmap(bmp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    override fun getItemCount(): Int = totalPageCount
                }
            }
        }
    }

    private fun renderSinglePage(index: Int): Bitmap? {
        return try {
            val renderer = pdfRenderer ?: return null
            if (index !in 0 until renderer.pageCount) return null
            renderer.openPage(index).use { page ->
                val bmp = Bitmap.createBitmap(
                    (page.width * 1.5f).toInt().coerceAtLeast(100),
                    (page.height * 1.5f).toInt().coerceAtLeast(100),
                    Bitmap.Config.ARGB_8888
                )
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        renderExecutor.shutdownNow()
        try {
            pageCache.values.forEach { if (!it.isRecycled) it.recycle() }
            pageCache.clear()
            pdfRenderer?.close()
            fileDescriptor?.close()
        } catch (_: Exception) {
        }
    }
}
