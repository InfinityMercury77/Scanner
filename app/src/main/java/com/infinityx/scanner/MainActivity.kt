package com.infinityx.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.infinityx.scanner.ui.*
import com.infinityx.scanner.util.openPdf
import com.infinityx.scanner.util.sharePdf
import org.opencv.android.OpenCVLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cvOk = OpenCVLoader.initLocal()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent { InfinityXTheme { AppRoot(cvOk) } }
    }
}

@Composable
fun AppRoot(cvOk: Boolean, vm: ScannerViewModel = viewModel()) {
    val context = LocalContext.current
    val screen by vm.screen.collectAsStateWithLifecycle()
    val pages by vm.pages.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val editingId by vm.editingId.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { vm.refreshLibrary() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(cvOk) { if (!cvOk) snackbar.showSnackbar("Falha ao carregar o motor de imagem (OpenCV)") }

    var pendingExport by remember { mutableStateOf<String?>(null) }
    val writePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingExport?.let(vm::export); pendingExport = null // se negado, ainda salva no app
    }
    fun requestExport(name: String) {
        val needs = Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needs) { pendingExport = name; writePerm.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) } else vm.export(name)
    }

    BackHandler(enabled = !(screen == Screen.CAMERA && pages.isEmpty())) { vm.back() }

    Box(Modifier.fillMaxSize().background(IX.Bg)) {
        AnimatedContent(
            targetState = screen, label = "screen",
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) }
        ) { s ->
            when (s) {
                Screen.CAMERA -> CameraGate {
                    CameraScreen(
                        pageCount = pages.size, lastPage = pages.lastOrNull(),
                        onCapture = vm::onCapture, onImport = vm::importUri,
                        onPages = { vm.go(Screen.PAGES) },
                        onLibrary = { vm.refreshLibrary(); vm.go(Screen.HOME) }
                    )
                }
                Screen.HOME -> HomeScreen(
                    library = library, pendingPages = pages.size,
                    onScan = { vm.go(Screen.CAMERA) }, onResume = { vm.go(Screen.PAGES) },
                    onOpen = { openPdf(context, it.file) }, onShare = { sharePdf(context, it.file) },
                    onDelete = vm::deletePdf
                )
                Screen.PAGES -> PagesScreen(
                    pages = pages, onEdit = vm::edit, onMove = vm::move, onDelete = vm::deletePage,
                    onFilterAll = vm::setFilterAll, onAddMore = { vm.go(Screen.CAMERA) },
                    onExport = ::requestExport, onDiscard = vm::discardAll
                )
                Screen.EDITOR -> {
                    val page = pages.find { it.id == editingId }
                    if (page == null) LaunchedEffect(Unit) { vm.go(Screen.PAGES) }
                    else EditorScreen(
                        page, onFilter = { vm.setFilter(page.id, it) },
                        onRotate = { vm.rotate(page.id, it) }, onDone = { vm.go(Screen.PAGES) }
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
        AnimatedVisibility(busy != null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x99000000))
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = IX.Purple)
                    Spacer(Modifier.height(14.dp))
                    Text(busy ?: "", color = IX.TextHigh)
                }
            }
        }
    }
}
