package com.pdfcraft.editor

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.pdfcraft.editor.databinding.FragmentToolsBinding

class ToolsFragment : Fragment() {

    private var _binding: FragmentToolsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentToolsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = activity as? MainActivity
        binding.btnToolAddText.setOnClickListener { main?.launchPdfAction("Add Text") }
        binding.btnToolSign.setOnClickListener { main?.launchPdfAction("Sign PDF") }
        binding.btnToolInsertImage.setOnClickListener { main?.launchPdfAction("Insert Image") }
        binding.btnToolHighlight.setOnClickListener { main?.launchPdfAction("Highlight") }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
