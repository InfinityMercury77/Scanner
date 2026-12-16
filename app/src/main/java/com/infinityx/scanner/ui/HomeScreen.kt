package com.infinityx.scanner.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.infinityx.scanner.R
import com.infinityx.scanner.scan.SavedPdf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtSize(b: Long) = if (b < 1024 * 1024) "${b / 1024} KB" else String.format(Locale.US, "%.1f MB", b / 1048576.0)

@Composable
fun HomeScreen(
    library: List<SavedPdf>, pendingPages: Int,
    onScan: () -> Unit, onResume: () -> Unit,
    onOpen: (SavedPdf) -> Unit, onShare: (SavedPdf) -> Unit, onDelete: (SavedPdf) -> Unit
) {
    var toDelete by remember { mutableStateOf<SavedPdf?>(null) }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("pt", "BR")) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1D1033), IX.Bg), endY = 1100f))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo_ix), null, Modifier.size(44.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("InfinityX", style = MaterialTheme.typography.headlineMedium, color = IX.TextHigh)
                    Text("Scanner", color = IX.Lilac, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (pendingPages > 0) {
                Row(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(IX.SurfaceHigh).clickable(onClick = onResume).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DocumentScanner, null, tint = IX.Purple)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Continuar digitalização", color = IX.TextHigh, style = MaterialTheme.typography.titleMedium)
                        Text("$pendingPages página(s) aguardando", color = IX.TextLow, style = MaterialTheme.typography.bodyMedium)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = IX.TextLow)
                }
                Spacer(Modifier.height(12.dp))
            }
            if (library.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(40.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(painterResource(R.drawable.logo_ix), null, Modifier.size(110.dp))
                    Spacer(Modifier.height(20.dp))
                    Text("Nenhum PDF ainda", style = MaterialTheme.typography.titleMedium, color = IX.TextHigh)
                    Spacer(Modifier.height(6.dp))
                    Text("Fotografe um documento e ele vira PDF automaticamente.", color = IX.TextLow, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("MEUS DOCUMENTOS", color = IX.TextLow, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 6.dp)) }
                    items(library, key = { it.file.absolutePath }) { pdf ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(IX.Surface)
                                .clickable { onOpen(pdf) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2B1B47)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.PictureAsPdf, null, tint = IX.Lilac)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pdf.name, color = IX.TextHigh, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                Text("${fmt.format(Date(pdf.modified))} • ${fmtSize(pdf.sizeBytes)}", color = IX.TextLow, style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton({ onShare(pdf) }) { Icon(Icons.Rounded.Share, "Compartilhar", tint = IX.Lilac) }
                            IconButton({ toDelete = pdf }) { Icon(Icons.Rounded.Delete, "Excluir", tint = IX.TextLow) }
                        }
                    }
                }
            }
        }
        GradientButton(
            "Escanear", Icons.Rounded.DocumentScanner, onScan,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)
        )
    }
    toDelete?.let { pdf ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            containerColor = IX.Surface,
            title = { Text("Excluir PDF?", color = IX.TextHigh) },
            text = { Text("\"${pdf.name}\" será removido do app. A cópia em Downloads não é afetada.", color = IX.TextLow) },
            confirmButton = { TextButton({ onDelete(pdf); toDelete = null }) { Text("Excluir", color = IX.Purple) } },
            dismissButton = { TextButton({ toDelete = null }) { Text("Cancelar", color = IX.TextLow) } }
        )
    }
}
