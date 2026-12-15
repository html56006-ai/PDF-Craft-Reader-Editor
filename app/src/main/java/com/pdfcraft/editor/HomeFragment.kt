package com.pdfcraft.editor

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.pdfcraft.editor.databinding.FragmentHomeBinding

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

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
        val main = activity as? MainActivity ?: return

        // Edit Section
        binding.btnAddText.setOnClickListener { main.launchPdfAction("Add Text") }
        binding.btnEditText.setOnClickListener { main.launchPdfAction("Edit Text") }
        binding.btnSignPdf.setOnClickListener { main.launchPdfAction("Sign PDF") }
        binding.btnInsertImage.setOnClickListener { main.launchPdfAction("Insert Image") }
        binding.btnHighlight.setOnClickListener { main.launchPdfAction("Highlight") }

        // Manage Section
        binding.btnImportFilesHome.setOnClickListener { main.importPdfFile() }
        binding.btnCreateFolder.setOnClickListener { main.showCreateFolderDialog() }
        binding.btnRecycleBin.setOnClickListener { main.showRecycleBinInfo() }
        binding.btnPrintPdf.setOnClickListener { main.pickPdfToPrint() }

        // Convert Section
        binding.btnImageToPdf.setOnClickListener { main.pickImagesToPdf() }
        binding.btnScanToPdf.setOnClickListener { main.launchPdfAction("Scan to PDF") }
        binding.btnWordToPdf.setOnClickListener { main.launchPdfAction("Word to PDF") }
        binding.btnPdfToWord.setOnClickListener { main.launchPdfAction("PDF to Word") }
        binding.btnTextToPdf.setOnClickListener { main.showTextToPdfDialog() }
        binding.btnPdfToImage.setOnClickListener { main.launchPdfAction("PDF to Image") }
        binding.btnPdfToLongImage.setOnClickListener { main.launchPdfAction("PDF to Long Image") }

        // Others Section
        binding.btnMergePdf.setOnClickListener { main.pickMultiplePdfsToMerge() }
        binding.btnSplitPdf.setOnClickListener { main.launchPdfAction("Split PDF") }
        binding.btnManagePages.setOnClickListener { main.launchPdfAction("Manage Pages") }
        binding.btnCompressPdf.setOnClickListener { main.launchPdfAction("Compress PDF") }
        binding.btnLockPdf.setOnClickListener { main.launchPdfAction("Lock PDF") }
        binding.btnUnlockPdf.setOnClickListener { main.launchPdfAction("Unlock PDF") }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
