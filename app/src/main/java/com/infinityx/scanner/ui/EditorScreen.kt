package com.infinityx.scanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.infinityx.scanner.scan.ScanFilter
import com.infinityx.scanner.scan.ScanPage

@Composable
fun EditorScreen(page: ScanPage, onFilter: (ScanFilter) -> Unit, onRotate: (Int) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().background(IX.Bg).statusBarsPadding()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Rounded.Check, "Concluir", onDone, container = IX.SurfaceHigh, tint = IX.Lilac)
            Spacer(Modifier.width(14.dp))
            Text("Editar página", style = MaterialTheme.typography.headlineMedium, color = IX.TextHigh)
            Spacer(Modifier.weight(1f))
            RoundIconButton(Icons.Rounded.RotateLeft, "Girar à esquerda", { onRotate(-90) }, container = IX.SurfaceHigh, tint = IX.Lilac)
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Icons.Rounded.RotateRight, "Girar à direita", { onRotate(90) }, container = IX.SurfaceHigh, tint = IX.Lilac)
        }
        PageThumb(
            page, 1800,
            Modifier.weight(1f).fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0F0A18))
        )
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScanFilter.values().forEach { f ->
                val selected = page.filter == f
                FilterChip(
                    selected = selected, onClick = { onFilter(f) }, label = { Text(f.label) },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = IX.SurfaceHigh, labelColor = IX.TextLow,
                        selectedContainerColor = Color(0xFF3B1D63), selectedLabelColor = IX.Lilac
                    ),
                    border = null
                )
            }
        }
    }
}
