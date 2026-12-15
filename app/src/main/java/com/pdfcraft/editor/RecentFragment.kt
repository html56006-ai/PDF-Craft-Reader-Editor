package com.pdfcraft.editor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.pdfcraft.editor.databinding.FragmentRecentBinding

class RecentFragment : Fragment() {

    private var _binding: FragmentRecentBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PdfFileAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = PdfFileAdapter(
            items = mutableListOf(),
            removeLabel = "Delete from Recent",
            onItemClick = { item ->
                (activity as? MainActivity)?.openPdfViewer(Uri.parse(item.uriString), item.name)
            },
            onShareClick = { item ->
                sharePdf(Uri.parse(item.uriString))
            },
            onRemoveClick = { item, _ ->
                PdfStorageManager.removeRecent(requireContext(), item.uriString)
                refreshList()
            }
        )
        binding.rvRecentFiles.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRecentFiles.adapter = adapter
        refreshList()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun refreshList() {
        val recent = PdfStorageManager.getRecent(requireContext())
        adapter.updateList(recent)
        binding.tvRecentEmpty.visibility = if (recent.isEmpty()) View.VISIBLE else View.GONE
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
