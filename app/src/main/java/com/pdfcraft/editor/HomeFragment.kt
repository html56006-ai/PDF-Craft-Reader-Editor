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

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PdfFileAdapter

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
                val current = adapterItems().toMutableList()
                if (pos in current.indices) {
                    current.removeAt(pos)
                    adapter.updateList(current)
                }
            }
        )
        binding.rvAllDevicePdfs.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAllDevicePdfs.adapter = adapter
        loadAllDevicePdfs()
    }

    override fun onResume() {
        super.onResume()
        loadAllDevicePdfs()
    }

    private fun adapterItems(): List<PdfFileItem> {
        val list = mutableListOf<PdfFileItem>()
        for (i in 0 until adapter.itemCount) {
            list.add(PdfFileItem("PDF", ""))
        }
        return list
    }

    private fun loadAllDevicePdfs() {
        val found = mutableListOf<PdfFileItem>()
        val seenUris = mutableSetOf<String>()

        try {
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            val selection = "${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("application/pdf", "%.pdf")
            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

            requireContext().contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                args,
                sortOrder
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
                    val uri = Uri.withAppendedPath(MediaStore.Files.getContentUri("external"), id.toString())
                    val uriStr = uri.toString()
                    if (seenUris.add(uriStr)) {
                        found.add(
                            PdfFileItem(
                                name = name,
                                uriString = uriStr,
                                mimeType = "application/pdf",
                                sizeBytes = size,
                                timestamp = if (modSec > 0) modSec * 1000L else System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        val appDocs = requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: requireContext().filesDir
        appDocs.listFiles()?.filter { it.isFile && it.name.lowercase().endsWith(".pdf") }?.forEach { file ->
            val uriStr = Uri.fromFile(file).toString()
            if (seenUris.add(uriStr)) {
                found.add(
                    PdfFileItem(
                        name = file.name,
                        uriString = uriStr,
                        mimeType = "application/pdf",
                        sizeBytes = file.length(),
                        timestamp = file.lastModified()
                    )
                )
            }
        }

        adapter.updateList(found)
        binding.tvHomeEmpty.visibility = if (found.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
