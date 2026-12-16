package com.infinityx.scanner.pdf

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.infinityx.scanner.scan.PageRenderer
import com.infinityx.scanner.scan.SavedPdf
import com.infinityx.scanner.scan.ScanPage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JpegPage(val bytes: ByteArray, val width: Int, val height: Int)

/** Gerador de PDF próprio: cada página é um JPEG embutido (DCT), mantendo o arquivo leve. */
object PdfWriter {
    fun write(out: OutputStream, pages: List<JpegPage>) {
        var pos = 0L
        val n = pages.size
        val offsets = LongArray(3 + 3 * n)
        fun raw(b: ByteArray) { out.write(b); pos += b.size }
        fun txt(s: String) = raw(s.toByteArray(Charsets.ISO_8859_1))
        fun num(v: Double) = String.format(Locale.US, "%.2f", v)

        txt("%PDF-1.4\n")
        offsets[1] = pos
        txt("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        offsets[2] = pos
        val kids = pages.indices.joinToString(" ") { "${3 + 3 * it} 0 R" }
        txt("2 0 obj\n<< /Type /Pages /Kids [$kids] /Count $n >>\nendobj\n")

        pages.forEachIndexed { i, p ->
            val pageObj = 3 + 3 * i; val contentObj = pageObj + 1; val imgObj = pageObj + 2
            val pw = 595.28; val ph = pw * p.height / p.width
            offsets[pageObj] = pos
            txt("$pageObj 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${num(pw)} ${num(ph)}] " +
                "/Resources << /XObject << /Im0 $imgObj 0 R >> >> /Contents $contentObj 0 R >>\nendobj\n")
            val content = "q ${num(pw)} 0 0 ${num(ph)} 0 0 cm /Im0 Do Q"
            offsets[contentObj] = pos
            txt("$contentObj 0 obj\n<< /Length ${content.length} >>\nstream\n$content\nendstream\nendobj\n")
            offsets[imgObj] = pos
            txt("$imgObj 0 obj\n<< /Type /XObject /Subtype /Image /Width ${p.width} /Height ${p.height} " +
                "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.bytes.size} >>\nstream\n")
            raw(p.bytes)
            txt("\nendstream\nendobj\n")
        }
        val xref = pos
        txt("xref\n0 ${offsets.size}\n0000000000 65535 f \n")
        for (i in 1 until offsets.size) txt(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        txt("trailer\n<< /Size ${offsets.size} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.flush()
    }
}

class ExportResult(val file: File, val publicSaved: Boolean)

object PdfExporter {
    private fun dir(ctx: Context) = File(ctx.filesDir, "pdfs").apply { mkdirs() }

    fun list(ctx: Context): List<SavedPdf> =
        dir(ctx).listFiles { f -> f.extension.equals("pdf", true) }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { SavedPdf(it, it.nameWithoutExtension, it.length(), it.lastModified()) }

    fun export(ctx: Context, pages: List<ScanPage>, rawName: String): ExportResult {
        val jpegs = pages.map { page ->
            val bmp = PageRenderer.render(page, 2200)
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, bos)
            JpegPage(bos.toByteArray(), bmp.width, bmp.height).also { bmp.recycle() }
        }
        val base = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Scan" }
        var file = File(dir(ctx), "$base.pdf")
        if (file.exists()) file = File(dir(ctx), "${base}_${SimpleDateFormat("HHmmss", Locale.US).format(Date())}.pdf")
        file.outputStream().buffered().use { PdfWriter.write(it, jpegs) }
        return ExportResult(file, saveToDownloads(ctx, file))
    }

    private fun saveToDownloads(ctx: Context, file: File): Boolean = try {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/InfinityX")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri == null) false else {
                ctx.contentResolver.openOutputStream(uri)?.use { file.inputStream().copyTo(it) }
                true
            }
        } else {
            val d = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "InfinityX")
            d.mkdirs()
            file.copyTo(File(d, file.name), overwrite = true)
            true
        }
    } catch (t: Throwable) { false }
}
