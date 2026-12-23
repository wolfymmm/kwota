package com.example.smartresidentialcomplex.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartresidentialcomplex.data.attachments.*
import com.example.smartresidentialcomplex.data.media.ImageLoader
import com.example.smartresidentialcomplex.data.media.MediaFileType
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class KindFilter(val label: String, val kind: AttachmentKind?) {
    ALL("Усі", null), PHOTO("Фото", AttachmentKind.PHOTO), DOCUMENT("Документи", AttachmentKind.DOCUMENT)
}

/**
 * Фото й документи обраного енергооб'єкта (Завдання 23).
 *
 * Файли обирає системний діалог, тому дозвіл на читання пам'яті не потрібен: застосунок
 * отримує доступ лише до вибраного файлу й копіює його у внутрішнє сховище.
 */
@Composable
fun NodeAttachmentsCard(nodeId: String, nodeCode: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<EnergyNodeAttachment>>(emptyList()) }
    var filter by remember { mutableStateOf(KindFilter.ALL) }
    var sort by remember { mutableStateOf(AttachmentSortOption.DATE_DESC) }
    var isGallery by remember { mutableStateOf(false) }
    var message by remember(nodeId) { mutableStateOf<Pair<String, Boolean>?>(null) }
    var previewItem by remember { mutableStateOf<EnergyNodeAttachment?>(null) }
    var renamedItem by remember { mutableStateOf<EnergyNodeAttachment?>(null) }

    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { EnergyNodeAttachmentStorage.loadAll(context) } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                EnergyNodeAttachmentStorage.importAttachment(context, nodeId, uri) to
                    EnergyNodeAttachmentStorage.loadAll(context)
            }
            all = result.second
            message = when (val r = result.first) {
                is ImportResult.Success -> "Додано: ${r.attachment.displayName}" to false
                is ImportResult.Failure -> r.reason to true
            }
        }
    }

    val items = remember(all, nodeId, filter, sort) {
        all.filter { it.nodeId == nodeId && (filter.kind == null || it.kind == filter.kind) }
            .sortedWith(
                when (sort) {
                    AttachmentSortOption.DATE_DESC -> compareByDescending { it.addedAtMillis }
                    AttachmentSortOption.TYPE ->
                        compareBy<EnergyNodeAttachment> { it.kind.ordinal }.thenByDescending { it.addedAtMillis }
                }
            )
    }

    SectionCard("Матеріали об'єкта $nodeCode", "Фото та документи: ${items.size}", modifier.testTag("attachments_card")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val buttonColors = ButtonDefaults.buttonColors(containerColor = colors.brandPurple)
            Button({ picker.launch(arrayOf("image/*")) }, Modifier.weight(1f), colors = buttonColors) {
                AppText("+ Фото", color = androidx.compose.ui.graphics.Color.White, weight = FontWeight.SemiBold)
            }
            Button({ picker.launch(EnergyNodeAttachmentStorage.DOCUMENT_MIME_TYPES) }, Modifier.weight(1f), colors = buttonColors) {
                AppText("+ Документ", color = androidx.compose.ui.graphics.Color.White, weight = FontWeight.SemiBold)
            }
        }
        message?.let { (text, isError) -> StatusMessage(text, isError) }
        ChoiceRow(KindFilter.entries, filter, { it.label }, { filter = it })
        ChoiceRow(AttachmentSortOption.entries, sort, { it.label }, { sort = it })
        ChoiceRow(listOf(false, true), isGallery, { if (it) "Галерея" else "Список" }, { isGallery = it })

        when {
            items.isEmpty() -> AppText("Для об'єкта $nodeCode ще немає матеріалів цього типу", color = colors.textSecondary)
            isGallery -> items.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { item ->
                        Column(Modifier.weight(1f).clickable { previewItem = item }) {
                            Thumbnail(item, Modifier.fillMaxWidth().aspectRatio(1f))
                            AppText(item.displayName, size = 11.sp, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            else -> items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { previewItem = item },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Thumbnail(item, Modifier.size(54.dp))
                    Column(Modifier.weight(1f)) {
                        AppText(item.displayName, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                        AppText("${item.formattedSizeKb()}, ${item.formattedDate()}", size = 11.sp, color = colors.textSecondary)
                    }
                    TextButton({ renamedItem = item }, contentPadding = PaddingValues(4.dp)) { AppText("Назва", color = colors.brandPurple) }
                    TextButton(
                        {
                            scope.launch {
                                all = withContext(Dispatchers.IO) { EnergyNodeAttachmentStorage.deleteAttachment(context, item.id) }
                            }
                        },
                        contentPadding = PaddingValues(4.dp)
                    ) { AppText("Видалити", color = AlertColor) }
                }
            }
        }
    }

    previewItem?.let { FilePreviewDialog(it.filePath, it.displayName, it.fileType) { previewItem = null } }
    renamedItem?.let { target ->
        RenameDialog(target.displayName, onDismiss = { renamedItem = null }) { newName ->
            renamedItem = null
            scope.launch {
                all = withContext(Dispatchers.IO) { EnergyNodeAttachmentStorage.renameAttachment(context, target.id, newName) }
            }
        }
    }
}

@Composable
private fun Thumbnail(item: EnergyNodeAttachment, modifier: Modifier) {
    val colors = AppTheme.colors
    // key скидає стан, щоб після сортування рядок не показував мініатюру попереднього файлу
    val bitmap by key(item.id) {
        produceState<Bitmap?>(null) {
            if (item.kind == AttachmentKind.PHOTO) value = ImageLoader.thumbnail(item.filePath, 256)
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(colors.brandPurple.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(image.asImageBitmap(), item.displayName, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val label = when (item.fileType) {
                MediaFileType.PDF -> "PDF"
                MediaFileType.DOCX -> "DOCX"
                MediaFileType.IMAGE -> "ФОТО"
                MediaFileType.UNSUPPORTED -> "ФАЙЛ"
            }
            AppText(label, weight = FontWeight.Bold, color = colors.brandPurple)
        }
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppTheme.colors.backgroundEdge,
        title = { AppText("Назва файлу", size = 16.sp, weight = FontWeight.Bold) },
        text = {
            FormField(
                name, { name = it.take(80) }, "Нова назва", "rename_field",
                error = if (name.isBlank()) "Назва не може бути порожньою" else null
            )
        },
        confirmButton = {
            TextButton({ onSave(name) }, enabled = name.isNotBlank()) { AppText("Зберегти", color = AppTheme.colors.brandPurple) }
        },
        dismissButton = { TextButton(onDismiss) { AppText("Скасувати") } }
    )
}
