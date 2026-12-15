package com.pdfcraft.editor

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pdfcraft.editor.databinding.ActivityPdfViewerBinding
import com.pdfcraft.editor.databinding.ItemPdfPageBinding

class PdfViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPdfViewerBinding
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private val pageBitmaps = mutableListOf<Bitmap>()

    private var isPointerEnabled = false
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

        setupGesturesAndTouch()
        setupRotationControls()
        setupBottomActions()

        if (currentUri != null) {
            loadPdfPages(currentUri!!)
        } else {
            Toast.makeText(this, "Invalid PDF file", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun setupGesturesAndTouch() {
        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(1.0f, 3.5f)
                applyZoomAndRotation()
                return true
            }
        })

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                scaleFactor = if (scaleFactor > 1.1f) 1.0f else 2.0f
                applyZoomAndRotation()
                return true
            }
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

    private fun applyZoomAndRotation() {
        binding.rvPdfPages.pivotX = binding.rvPdfPages.width / 2f
        binding.rvPdfPages.pivotY = binding.rvPdfPages.height / 2f
        binding.rvPdfPages.scaleX = scaleFactor
        binding.rvPdfPages.scaleY = scaleFactor
        binding.rvPdfPages.rotation = currentRotation
        binding.tvZoomBadge.text = "${(scaleFactor * 100).toInt()}%"
    }

    private fun moveHandPointer(x: Float, y: Float) {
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
            Toast.makeText(this, "Reset to Fit View", Toast.LENGTH_SHORT).show()
        }

        binding.actionEditMode.setOnClickListener {
            Toast.makeText(this, "Use Edit tools from Home", Toast.LENGTH_SHORT).show()
        }

        binding.actionManageMode.setOnClickListener {
            Toast.makeText(this, "Pages: ${pageBitmaps.size}", Toast.LENGTH_SHORT).show()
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
                binding.tvPointerActionLabel.text = "Pointer ON"
                binding.tvPointerActionLabel.setTextColor(0xFF69F0AE.toInt())
                Toast.makeText(this, "Hand Pointer ON — Touch to point", Toast.LENGTH_SHORT).show()
            } else {
                binding.ivVirtualPointer.visibility = View.GONE
                binding.tvPointerActionLabel.text = "Pointer OFF"
                binding.tvPointerActionLabel.setTextColor(0xFFFF8A80.toInt())
            }
        }

        binding.actionToolsMode.setOnClickListener {
            finish()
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
