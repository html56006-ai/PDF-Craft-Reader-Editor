package com.pdfcraft.editor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.pdfcraft.editor.databinding.FragmentHomeBinding
import java.io.File
import java.util.concurrent.Executors

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PdfFileAdapter
    private val currentList = mutableListOf<PdfFileItem>()
    private val scanExecutor = Executors.newSingleThreadExecutor()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = PdfFileAdapter(
            items = mutableListOf(),
            removeLabel = "Remove from list",
            onItemClick = { item ->
                (activity as? MainActivity)?.openPdfViewer(Uri.parse(item.uriString), item.name)
            },
            onShareClick = { item ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uriString))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, "Share PDF"))
            },
            onRemoveClick = { _, pos ->
                if (pos in currentList.indices) {
                    currentList.removeAt(pos)
                    adapter.updateList(currentList)
                }
            }
        )
        binding.rvAllDevicePdfs.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAllDevicePdfs.setHasFixedSize(true)
        binding.rvAllDevicePdfs.adapter = adapter
        loadAllDevicePdfsAsync()
    }

    private fun loadAllDevicePdfsAsync() {
        val ctx = requireContext().applicationContext
        scanExecutor.execute {
            val found = mutableListOf<PdfFileItem>()
            val seenKeys = mutableSetOf<String>()

            fun addUnique(name: String, uri: Uri, size: Long, timeMs: Long) {
                val key = "${name.lowercase()}_$size"
                if (seenKeys.add(key)) {
                    found.add(
                        PdfFileItem(
                            name = name,
                            uriString = uri.toString(),
                            mimeType = "application/pdf",
                            sizeBytes = size,
                            timestamp = if (timeMs > 0L) timeMs else System.currentTimeMillis()
                        )
                    )
                }
            }

            try {
                val projection = arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.DATE_MODIFIED
                )
                val selection = "${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
                val args = arrayOf("application/pdf", "%.pdf")

                ctx.contentResolver.query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    selection,
                    args,
                    "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                    val dateCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)

                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else -1L
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "Book.pdf" else "Book.pdf"
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val modSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                        if (id > 0L) {
                            val contentUri = Uri.withAppendedPath(MediaStore.Files.getContentUri("external"), id.toString())
                            addUnique(name, contentUri, size, modSec * 1000L)
                        }
                    }
                }
            } catch (_: Exception) {
            }

            val quickDirs = listOfNotNull(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
                ctx.filesDir
            )

            for (dir in quickDirs) {
                try {
                    if (!dir.exists() || !dir.isDirectory) continue
                    dir.listFiles()?.filter { it.isFile && it.name.lowercase().endsWith(".pdf") }?.forEach { file ->
                        addUnique(file.name, Uri.fromFile(file), file.length(), file.lastModified())
                    }
                } catch (_: Exception) {
                }
            }

            activity?.runOnUiThread {
                if (_binding != null) {
                    currentList.clear()
                    currentList.addAll(found)
                    adapter.updateList(currentList)
                    binding.tvHomeEmpty.visibility = if (currentList.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        scanExecutor.shutdown()
    }
}
