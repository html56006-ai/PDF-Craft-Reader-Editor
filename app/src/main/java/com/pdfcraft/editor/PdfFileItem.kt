package com.pdfcraft.editor

data class PdfFileItem(
    val name: String,
    val uriString: String,
    val mimeType: String = "application/pdf",
    val sizeBytes: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)
