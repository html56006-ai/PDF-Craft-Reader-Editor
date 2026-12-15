package com.pdfcraft.editor

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import com.pdfcraft.editor.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val pickImportPdfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            takePersistablePermission(uri)
            val name = queryFileName(uri)
            openPdfViewer(uri, name)
        }
    }

    private val pickPrintPdfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            printPdfUri(uri, queryFileName(uri))
        }
    }

    private val pickImagesLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            createPdfFromImages(uris)
        }
    }

    private val pickMergePdfsLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.size >= 2) {
            mergePdfFiles(uris)
        } else if (uris.isNotEmpty()) {
            Toast.makeText(this, "Select at least 2 PDF files to merge", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTopAndDrawer()
        setupBottomNavigation()

        if (savedInstanceState == null) {
            loadFragment(HomeFragment())
        }
    }

    private fun setupTopAndDrawer() {
        binding.btnDrawerToggle.setOnClickListener {
            binding.drawerLayout.openDrawer(Gravity.START)
        }

        binding.navigationView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.drawer_import_files -> {
                    importPdfFile()
                }
                R.id.drawer_dark_mode -> {
                    binding.switchDarkMode.isChecked = !binding.switchDarkMode.isChecked
                }
                R.id.drawer_keep_screen_on -> {
                    binding.switchKeepScreenOn.isChecked = !binding.switchKeepScreenOn.isChecked
                }
            }
            binding.drawerLayout.closeDrawer(Gravity.START)
            true
        }

        val prefs = getSharedPreferences("pdf_craft_prefs", Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean("dark_mode", false)
        val keepScreen = prefs.getBoolean("keep_screen_on", false)

        binding.switchDarkMode.isChecked = isDark
        binding.switchKeepScreenOn.isChecked = keepScreen
        applyKeepScreenOn(keepScreen)

        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("dark_mode", isChecked).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        binding.switchKeepScreenOn.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("keep_screen_on", isChecked).apply()
            applyKeepScreenOn(isChecked)
        }
    }

    private fun applyKeepScreenOn(enable: Boolean) {
        if (enable) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    loadFragment(HomeFragment())
                    true
                }
                R.id.nav_recent -> {
                    loadFragment(RecentFragment())
                    true
                }
                R.id.nav_favorites -> {
                    loadFragment(FavoritesFragment())
                    true
                }
                R.id.nav_tools -> {
                    loadFragment(ToolsFragment())
                    true
                }
                else -> false
            }
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    fun importPdfFile() {
        pickImportPdfLauncher.launch(arrayOf("application/pdf"))
    }

    fun pickPdfToPrint() {
        pickPrintPdfLauncher.launch(arrayOf("application/pdf"))
    }

    fun pickImagesToPdf() {
        pickImagesLauncher.launch("image/*")
    }

    fun pickMultiplePdfsToMerge() {
        pickMergePdfsLauncher.launch(arrayOf("application/pdf"))
    }

    fun showCreateFolderDialog() {
        val input = EditText(this)
        input.hint = "Folder Name (e.g. Study Notes)"
        AlertDialog.Builder(this)
            .setTitle("Create a Folder")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val folderName = input.text.toString().trim()
                if (folderName.isNotEmpty()) {
                    val baseDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                    val folder = File(baseDir, folderName)
                    if (!folder.exists()) folder.mkdirs()
                    Toast.makeText(this, "Folder created: $folderName", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun showRecycleBinInfo() {
        Toast.makeText(this, "Recycle Bin is ready", Toast.LENGTH_SHORT).show()
    }

    fun showTextToPdfDialog() {
        val input = EditText(this)
        input.hint = "Enter text to convert to PDF..."
        input.minLines = 4
        AlertDialog.Builder(this)
            .setTitle("Text to PDF")
            .setView(input)
            .setPositiveButton("Create PDF") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) {
                    createPdfFromText(text)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun createPdfFromText(text: String) {
        try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val paint = android.graphics.Paint().apply {
                textSize = 14f
                color = android.graphics.Color.BLACK
            }
            var y = 50f
            for (line in text.split("\n")) {
                page.canvas.drawText(line, 40f, y, paint)
                y += 24f
            }
            doc.finishPage(page)

            val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
            val outFile = File(outDir, "PDFCraft_Text_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(this, "Saved PDF: ${outFile.name}", Toast.LENGTH_LONG).show()
            openPdfViewer(Uri.fromFile(outFile), outFile.name)
        } catch (e: Exception) {
            Toast.makeText(this, "Error creating PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createPdfFromImages(uris: List<Uri>) {
        try {
            val doc = PdfDocument()
            uris.forEachIndexed { index, uri ->
                contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) {
                        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, index + 1).create()
                        val page = doc.startPage(pageInfo)
                        val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, 515, 720, true)
                        page.canvas.drawBitmap(scaled, 40f, 60f, null)
                        doc.finishPage(page)
                    }
                }
            }
            val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
            val outFile = File(outDir, "PDFCraft_Images_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(this, "Created PDF: ${outFile.name}", Toast.LENGTH_LONG).show()
            openPdfViewer(Uri.fromFile(outFile), outFile.name)
        } catch (e: Exception) {
            Toast.makeText(this, "Image to PDF error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mergePdfFiles(uris: List<Uri>) {
        try {
            val doc = PdfDocument()
            var pageNumber = 1
            for (uri in uris) {
                contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    val renderer = android.graphics.pdf.PdfRenderer(pfd)
                    for (i in 0 until renderer.pageCount) {
                        val srcPage = renderer.openPage(i)
                        val bitmap = android.graphics.Bitmap.createBitmap(
                            srcPage.width,
                            srcPage.height,
                            android.graphics.Bitmap.Config.ARGB_8888
                        )
                        srcPage.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, pageNumber++).create()
                        val outPage = doc.startPage(pageInfo)
                        outPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                        doc.finishPage(outPage)
                        srcPage.close()
                    }
                    renderer.close()
                }
            }
            val outDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
            val outFile = File(outDir, "PDFCraft_Merged_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            Toast.makeText(this, "Merged PDF saved: ${outFile.name}", Toast.LENGTH_LONG).show()
            openPdfViewer(Uri.fromFile(outFile), outFile.name)
        } catch (e: Exception) {
            Toast.makeText(this, "Merge error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun printPdfUri(uri: Uri, fileName: String) {
        try {
            val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
            val adapter = object : android.print.PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: android.os.CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    callback?.onLayoutFinished(
                        android.print.PrintDocumentInfo.Builder(fileName)
                            .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .build(),
                        true
                    )
                }

                override fun onWrite(
                    pages: Array<out android.print.PageRange>?,
                    destination: android.os.ParcelFileDescriptor?,
                    cancellationSignal: android.os.CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    try {
                        contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(destination?.fileDescriptor).use { output ->
                                input.copyTo(output)
                            }
                        }
                        callback?.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.message)
                    }
                }
            }
            printManager.print(fileName, adapter, null)
        } catch (e: Exception) {
            Toast.makeText(this, "Print unavailable: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchPdfAction(actionName: String) {
        Toast.makeText(this, "$actionName selected", Toast.LENGTH_SHORT).show()
    }

    fun openPdfViewer(uri: Uri, fileName: String) {
        PdfStorageManager.addRecent(this, PdfFileItem(name = fileName, uriString = uri.toString()))
        val intent = Intent(this, PdfViewerActivity::class.java).apply {
            putExtra("pdf_uri", uri.toString())
            putExtra("pdf_name", fileName)
        }
        startActivity(intent)
    }

    private fun takePersistablePermission(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
    }

    private fun queryFileName(uri: Uri): String {
        var name = "Document.pdf"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx)
            }
        }
        return name
    }
}
