package com.pdfcraft.editor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.pdfcraft.editor.databinding.FragmentFavoritesBinding

class FavoritesFragment : Fragment() {

    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PdfFileAdapter

    private val pickFavoriteLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                requireContext().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val fileName = queryFileName(uri)
            PdfStorageManager.addFavorite(
                requireContext(),
                PdfFileItem(name = fileName, uriString = uri.toString())
            )
            refreshList()
            Toast.makeText(requireContext(), "Added to Favorites", Toast.LENGTH_SHORT).show()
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
                (activity as? MainActivity)?.openPdfViewer(Uri.parse(item.uriString), item.name)
            },
            onShareClick = { item ->
                sharePdf(Uri.parse(item.uriString))
            },
            onRemoveClick = { item, _ ->
                PdfStorageManager.removeFavorite(requireContext(), item.uriString)
                refreshList()
            }
        )
        binding.rvFavoriteFiles.layoutManager = LinearLayoutManager(requireContext())
        binding.rvFavoriteFiles.adapter = adapter

        binding.fabAddFavorite.setOnClickListener {
            pickFavoriteLauncher.launch(arrayOf("application/pdf"))
        }

        refreshList()
    }

    private fun refreshList() {
        val favorites = PdfStorageManager.getFavorites(requireContext())
        adapter.updateList(favorites)
        binding.tvFavoritesEmpty.visibility = if (favorites.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun queryFileName(uri: Uri): String {
        var name = "Favorite_Document.pdf"
        val cursor = requireContext().contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = it.getString(idx)
            }
        }
        return name
    }

    private fun sharePdf(uri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share PDF"))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
