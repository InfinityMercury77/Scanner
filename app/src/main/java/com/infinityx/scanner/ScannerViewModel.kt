package com.infinityx.scanner

import android.app.Application
import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.infinityx.scanner.pdf.PdfExporter
import com.infinityx.scanner.scan.SavedPdf
import com.infinityx.scanner.scan.ScanFilter
import com.infinityx.scanner.scan.ScanPage
import com.infinityx.scanner.scan.ScanPipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.UUID

enum class Screen { HOME, CAMERA, PAGES, EDITOR }

class ScannerViewModel(app: Application) : AndroidViewModel(app) {
    val screen = MutableStateFlow(Screen.CAMERA) // a câmera abre pronta
    val pages = MutableStateFlow<List<ScanPage>>(emptyList())
    val library = MutableStateFlow<List<SavedPdf>>(emptyList())
    val busy = MutableStateFlow<String?>(null)
    val editingId = MutableStateFlow<String?>(null)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private val ctx get() = getApplication<Application>()
    private val pagesDir get() = File(ctx.filesDir, "pages").apply { mkdirs() }

    fun go(s: Screen) { screen.value = s }

    fun back() {
        screen.value = when (screen.value) {
            Screen.CAMERA -> if (pages.value.isNotEmpty()) Screen.PAGES else Screen.CAMERA
            Screen.EDITOR -> Screen.PAGES
            else -> Screen.CAMERA
        }
    }

    fun onCapture(file: File, fallback: List<PointF>?) {
        viewModelScope.launch {
            busy.value = "Processando documento…"
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = ScanPipeline.processCapture(file, fallback)
                    val out = File(pagesDir, "${UUID.randomUUID()}.jpg")
                    FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    bmp.recycle()
                    out
                }
            }
            file.delete()
            result.onSuccess { out -> pages.update { it + ScanPage(out.nameWithoutExtension, out.absolutePath) } }
                .onFailure { messages.tryEmit("Falha ao processar a imagem: ${it.message}") }
            busy.value = null
        }
    }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            val tmp = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File.createTempFile("imp_", ".jpg", ctx.cacheDir)
                    ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
                    f
                }.getOrNull()
            }
            if (tmp == null) messages.tryEmit("Não foi possível abrir a imagem") else onCapture(tmp, null)
        }
    }

    fun edit(id: String) { editingId.value = id; screen.value = Screen.EDITOR }

    private fun change(id: String, f: (ScanPage) -> ScanPage) =
        pages.update { l -> l.map { if (it.id == id) f(it) else it } }

    fun setFilter(id: String, filter: ScanFilter) = change(id) { it.copy(filter = filter) }
    fun rotate(id: String, deg: Int) = change(id) { it.copy(rotation = (it.rotation + deg + 360) % 360) }
    fun setFilterAll(filter: ScanFilter) = pages.update { l -> l.map { it.copy(filter = filter) } }

    fun move(id: String, delta: Int) = pages.update { l ->
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in l.indices) l else l.toMutableList().also { Collections.swap(it, i, j) }
    }

    fun deletePage(id: String) {
        pages.value.find { it.id == id }?.let { File(it.path).delete() }
        pages.update { l -> l.filter { it.id != id } }
        if (pages.value.isEmpty()) screen.value = Screen.CAMERA
    }

    fun discardAll() {
        pages.value.forEach { File(it.path).delete() }
        pages.value = emptyList()
        screen.value = Screen.CAMERA
    }

    fun export(name: String) {
        viewModelScope.launch {
            busy.value = "Gerando PDF…"
            val r = withContext(Dispatchers.IO) { runCatching { PdfExporter.export(ctx, pages.value, name) } }
            r.onSuccess { res ->
                pages.value.forEach { File(it.path).delete() }
                pages.value = emptyList()
                refreshLibrary()
                screen.value = Screen.HOME
                messages.tryEmit(if (res.publicSaved) "PDF salvo em Downloads/InfinityX" else "PDF salvo no app")
            }.onFailure { messages.tryEmit("Erro ao gerar PDF: ${it.message}") }
            busy.value = null
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch { library.value = withContext(Dispatchers.IO) { PdfExporter.list(ctx) } }
    }

    fun deletePdf(p: SavedPdf) {
        viewModelScope.launch { withContext(Dispatchers.IO) { p.file.delete() }; refreshLibrary() }
    }
}
