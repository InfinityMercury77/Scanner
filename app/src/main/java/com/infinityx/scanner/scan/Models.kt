package com.infinityx.scanner.scan

import java.io.File

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"), COLOR("Colorido"), BW("Preto e branco")
}

/** Uma página já recortada (arquivo base colorido) + ajustes não destrutivos. */
data class ScanPage(
    val id: String,
    val path: String,
    val filter: ScanFilter = ScanFilter.COLOR,
    val rotation: Int = 0
)

data class SavedPdf(val file: File, val name: String, val sizeBytes: Long, val modified: Long)
