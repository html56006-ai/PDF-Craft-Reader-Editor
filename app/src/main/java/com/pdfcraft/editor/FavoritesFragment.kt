package com.pdfcraft.editor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.pdfcraft.editor.databinding.FragmentFavoritesBinding

class FavoritesFragment : Fragment() {

    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PdfFileAdapter
    private var selectedFilter = "All"
    private var sortConfig = SortLayoutConfig()

    private val pickMultipleOfficeFavoritesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            var addedCount = 0
            val ctx = requireContext()
            uris.forEach { uri ->
                try {
                    ctx.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                val meta = queryFileMeta(uri)
                PdfStorageManager.addFavorite(
                    ctx,
                    PdfFileItem(
                        name = meta.first,
                        uriString = uri.toString(),
                        mimeType = ctx.contentResolver.getType(uri) ?: "application/octet-stream",
                        sizeBytes = meta.second
                    )
                )
                addedCount++
            }
            refreshList()
            Toast.makeText(ctx, "$addedCount file(s) added to Favorites", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFavoritesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = PdfFileAdapter(
            items = mutableListOf(),
            removeLabel = "Remove from Favorites",
            onItemClick = { item ->
                val uri = Uri.parse(item.uriString)
                if (item.name.lowercase().endsWith(".pdf")) {
                    (activity as? MainActivity)?.openPdfViewer(uri, item.name)
                } else {
                    openExternalDocument(uri, item.mimeType)
                }
            },
            onShareClick = { item ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uriString))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, "Share File"))
            },
            onRemoveClick = { item, _ ->
                PdfStorageManager.removeFavorite(requireContext(), item.uriString)
                refreshList()
            }
        )

        binding.rvFavoriteFiles.adapter = adapter

        binding.btnFavFilterAll.setOnClickListener { anchor ->
            val popup = PopupMenu(requireContext(), anchor)
            popup.menu.add(0, 1, 0, "All")
            popup.menu.add(0, 2, 1, "PDF")
            popup.menu.add(0, 3, 2, "Word")
            popup.menu.add(0, 4, 3, "Excel")
            popup.setOnMenuItemClickListener { menuItem ->
                selectedFilter = menuItem.title.toString()
                binding.btnFavFilterAll.text = "$selectedFilter ▾"
                refreshList()
                true
            }
            popup.show()
        }

        binding.btnFavSortLayout.setOnClickListener {
            SortLayoutHelper.showDialog(requireContext(), sortConfig) { updated ->
                sortConfig = updated
                refreshList()
            }
        }

        binding.btnFavSelectMode.setOnClickListener {
            pickMultipleOfficeFavoritesLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
            )
        }

        binding.fabAddFavorite.setOnClickListener {
            pickMultipleOfficeFavoritesLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
            )
        }

        refreshList()
    }

    private fun openExternalDocument(uri: Uri, mimeType: String) {
        try {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(viewIntent, "Open File"))
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "No viewer app found for this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshList() {
        val allFavs = PdfStorageManager.getFavorites(requireContext())
        val filtered = when (selectedFilter) {
            "PDF" -> allFavs.filter { it.name.lowercase().endsWith(".pdf") }
            "Word" -> allFavs.filter {
                val n = it.name.lowercase()
                n.endsWith(".doc") || n.endsWith(".docx")
            }
            "Excel" -> allFavs.filter {
                val n = it.name.lowercase()
                n.endsWith(".xls") || n.endsWith(".xlsx")
            }
            else -> allFavs
        }
        SortLayoutHelper.applyToRecycler(
            requireContext(),
            binding.rvFavoriteFiles,
            filtered,
            adapter,
            sortConfig
        )
        binding.tvFavoritesEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = "Document"
        var size = 0L
        requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: "Document"
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
