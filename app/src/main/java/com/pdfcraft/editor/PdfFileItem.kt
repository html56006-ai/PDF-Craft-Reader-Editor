package com.pdfcraft.editor

data class PdfFileItem(
    val name: String,
    val uriString: String,
    val timestamp: Long = System.currentTimeMillis()
)
