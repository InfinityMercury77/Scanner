package com.infinityx.scanner.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

private fun uriFor(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)

fun sharePdf(ctx: Context, file: File) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uriFor(ctx, file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Compartilhar PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun openPdf(ctx: Context, file: File) {
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uriFor(ctx, file), "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try { ctx.startActivity(view) } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Nenhum leitor de PDF instalado", Toast.LENGTH_SHORT).show()
    }
}
