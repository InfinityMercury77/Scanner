# InfinityX - Scanner

Scanner de documentos para Android (Kotlin + Jetpack Compose + CameraX + OpenCV). 100% local.

## Gerar o APK
**Opção A – Android Studio:** abra a pasta, aguarde o sync e use *Build > Build APK(s)*.
O APK sai em `app/build/outputs/apk/debug/`.

**Opção B – GitHub (sem instalar nada):** crie um repositório, envie estes arquivos,
abra a aba *Actions > Build APK > Run workflow*. Baixe o artefato `InfinityX-Scanner-APK`.

## Estrutura
- `scan/DocumentDetector.kt` detecção de folha (Canny + Otsu), cantos e suavização
- `scan/ImageProcessor.kt` perspectiva, filtros, rotação, pipeline
- `pdf/PdfExporter.kt` gerador de PDF próprio (JPEG embutido) + salvamento em Downloads/InfinityX
- `ui/` telas Compose (câmera, páginas, editor, início) e tema lilás
