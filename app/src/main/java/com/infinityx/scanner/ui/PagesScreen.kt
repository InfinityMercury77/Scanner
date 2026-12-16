package com.infinityx.scanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.infinityx.scanner.scan.ScanFilter
import com.infinityx.scanner.scan.ScanPage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PagesScreen(
    pages: List<ScanPage>,
    onEdit: (String) -> Unit, onMove: (String, Int) -> Unit, onDelete: (String) -> Unit,
    onFilterAll: (ScanFilter) -> Unit, onAddMore: () -> Unit,
    onExport: (String) -> Unit, onDiscard: () -> Unit
) {
    var askName by remember { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(IX.Bg).statusBarsPadding()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Rounded.Close, "Descartar", { askDiscard = true }, container = IX.SurfaceHigh, tint = IX.Lilac)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("${pages.size} página${if (pages.size == 1) "" else "s"}", style = MaterialTheme.typography.headlineMedium, color = IX.TextHigh)
                Text("Toque para editar • use as setas para reordenar", color = IX.TextLow, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Todas:", color = IX.TextLow, style = MaterialTheme.typography.labelLarge)
            ScanFilter.values().forEach { f ->
                AssistChip(
                    onClick = { onFilterAll(f) }, label = { Text(f.label) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = IX.SurfaceHigh, labelColor = IX.Lilac),
                    border = null, shape = RoundedCornerShape(12.dp)
                )
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(pages, key = { _, p -> p.id }) { index, page ->
                Column(Modifier.animateItem().clip(RoundedCornerShape(18.dp)).background(IX.Surface)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clickable { onEdit(page.id) }.background(Color(0xFF0F0A18))) {
                        PageThumb(page, 500, Modifier.fillMaxSize().padding(8.dp))
                        Box(
                            Modifier.padding(8.dp).size(26.dp).clip(CircleShape).background(IX.Gradient).align(Alignment.TopStart),
                            contentAlignment = Alignment.Center
                        ) { Text("${index + 1}", color = IX.OnPurple, style = MaterialTheme.typography.labelLarge) }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ onMove(page.id, -1) }, enabled = index > 0) { Icon(Icons.Rounded.ChevronLeft, "Mover para trás", tint = if (index > 0) IX.Lilac else IX.SurfaceHigh) }
                        IconButton({ onMove(page.id, 1) }, enabled = index < pages.lastIndex) { Icon(Icons.Rounded.ChevronRight, "Mover para frente", tint = if (index < pages.lastIndex) IX.Lilac else IX.SurfaceHigh) }
                        Spacer(Modifier.weight(1f))
                        IconButton({ onDelete(page.id) }) { Icon(Icons.Rounded.Delete, "Remover", tint = IX.TextLow) }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GhostButton("Adicionar", Icons.Rounded.Add, onAddMore, Modifier.weight(1f))
            GradientButton("Gerar PDF", Icons.Rounded.PictureAsPdf, { askName = true }, Modifier.weight(1.4f))
        }
    }

    if (askName) {
        var name by remember { mutableStateOf("Scan_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())) }
        AlertDialog(
            onDismissRequest = { askName = false }, containerColor = IX.Surface,
            title = { Text("Nome do PDF", color = IX.TextHigh) },
            text = {
                OutlinedTextField(
                    name, { name = it }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IX.Purple, unfocusedBorderColor = Color(0xFF4A3A66),
                        focusedTextColor = IX.TextHigh, unfocusedTextColor = IX.TextHigh, cursorColor = IX.Purple
                    )
                )
            },
            confirmButton = { TextButton({ askName = false; onExport(name) }) { Text("Salvar", color = IX.Purple) } },
            dismissButton = { TextButton({ askName = false }) { Text("Cancelar", color = IX.TextLow) } }
        )
    }
    if (askDiscard) AlertDialog(
        onDismissRequest = { askDiscard = false }, containerColor = IX.Surface,
        title = { Text("Descartar páginas?", color = IX.TextHigh) },
        text = { Text("Todas as páginas digitalizadas serão apagadas.", color = IX.TextLow) },
        confirmButton = { TextButton({ askDiscard = false; onDiscard() }) { Text("Descartar", color = IX.Purple) } },
        dismissButton = { TextButton({ askDiscard = false }) { Text("Voltar", color = IX.TextLow) } }
    )
}
