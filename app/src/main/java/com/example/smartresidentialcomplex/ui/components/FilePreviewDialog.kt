package com.example.smartresidentialcomplex.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.smartresidentialcomplex.data.media.DocumentPreviews
import com.example.smartresidentialcomplex.data.media.ImageLoader
import com.example.smartresidentialcomplex.data.media.MediaFileType
import com.example.smartresidentialcomplex.data.media.PdfPagePreview
import com.example.smartresidentialcomplex.ui.theme.AppTheme

private sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T?) : Loadable<T>
}

/** Перегляд фото, PDF та DOCX без виходу із застосунку (Завдання 23, 24). */
@Composable
fun FilePreviewDialog(path: String, title: String, type: MediaFileType, onDismiss: () -> Unit) {
    val colors = AppTheme.colors
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f).testTag("file_preview"),
            shape = RoundedCornerShape(22.dp),
            color = colors.backgroundEdge
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppText(title, size = 15.sp, weight = FontWeight.Bold, maxLines = 2)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when (type) {
                        MediaFileType.IMAGE -> PhotoPreview(path)
                        MediaFileType.PDF -> PdfPreview(path)
                        MediaFileType.DOCX -> DocxPreview(path)
                        MediaFileType.UNSUPPORTED -> AppText("Попередній перегляд недоступний")
                    }
                }
                TextButton(onDismiss, Modifier.align(Alignment.End)) {
                    AppText("Закрити", color = colors.brandPurple, weight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PhotoPreview(path: String) {
    val image by produceState<Loadable<Bitmap>>(Loadable.Loading, path) {
        value = Loadable.Ready(ImageLoader.full(path, 1600))
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val gestures = rememberTransformableState { zoomChange, pan, _ ->
        zoom = (zoom * zoomChange).coerceIn(1f, 5f)
        offset = if (zoom == 1f) Offset.Zero else offset + pan
    }
    LoadedContent(image, "Не вдалося відкрити зображення") { bitmap ->
        Image(
            bitmap.asImageBitmap(), "Фото об'єкта", contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .transformable(gestures)
                .graphicsLayer {
                    scaleX = zoom; scaleY = zoom
                    translationX = offset.x; translationY = offset.y
                }
        )
    }
}

@Composable
private fun PdfPreview(path: String) {
    var pageIndex by remember(path) { mutableIntStateOf(0) }
    val page by produceState<Loadable<PdfPagePreview>>(Loadable.Loading, path, pageIndex) {
        value = Loadable.Ready(DocumentPreviews.pdfPage(path, pageIndex, 1100))
    }
    LoadedContent(page, "Не вдалося відкрити PDF") { preview ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Image(
                    preview.bitmap.asImageBitmap(), "Сторінка ${preview.pageIndex + 1}",
                    Modifier.fillMaxWidth().background(Color.White), contentScale = ContentScale.FillWidth
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ pageIndex-- }, enabled = preview.pageIndex > 0) { AppText("‹ Назад") }
                AppText("${preview.pageIndex + 1} / ${preview.pageCount}", weight = FontWeight.SemiBold)
                TextButton({ pageIndex++ }, enabled = preview.pageIndex < preview.pageCount - 1) { AppText("Далі ›") }
            }
        }
    }
}

@Composable
private fun DocxPreview(path: String) {
    val text by produceState<Loadable<String>>(Loadable.Loading, path) {
        value = Loadable.Ready(DocumentPreviews.docxText(path))
    }
    LoadedContent(text, "Не вдалося прочитати документ") {
        AppText(it.ifBlank { "Документ не містить тексту" }, Modifier.fillMaxSize().verticalScroll(rememberScrollState()), size = 13.sp)
    }
}

@Composable
private fun <T> LoadedContent(state: Loadable<T>, error: String, content: @Composable (T) -> Unit) {
    when (state) {
        Loadable.Loading -> CircularProgressIndicator(color = AppTheme.colors.brandPurple)
        is Loadable.Ready -> state.value?.let { content(it) } ?: AppText(error, color = AlertColor)
    }
}
