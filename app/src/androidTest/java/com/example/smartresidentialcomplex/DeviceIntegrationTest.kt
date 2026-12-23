package com.example.smartresidentialcomplex

import android.graphics.Bitmap
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.smartresidentialcomplex.data.attachments.AttachmentKind
import com.example.smartresidentialcomplex.data.attachments.EnergyNodeAttachmentStorage
import com.example.smartresidentialcomplex.data.attachments.ImportResult
import com.example.smartresidentialcomplex.data.media.DocumentPreviews
import com.example.smartresidentialcomplex.data.media.ImageLoader
import com.example.smartresidentialcomplex.data.records.DemoRecords
import com.example.smartresidentialcomplex.data.records.RecordPeriod
import com.example.smartresidentialcomplex.data.records.RecordQuery
import com.example.smartresidentialcomplex.data.report.PdfReportGenerator
import com.example.smartresidentialcomplex.data.report.ReportComposer
import com.example.smartresidentialcomplex.data.report.ReportInput
import com.example.smartresidentialcomplex.data.resources.ResourceMonitor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Перевірка модулів, які працюють лише зі справжнім Android API. */
@RunWith(AndroidJUnit4::class)
class DeviceIntegrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "integration_test").apply { mkdirs() }
    private val nodeId = "integration_test_node"

    @After fun cleanUp() {
        directory.deleteRecursively()
        EnergyNodeAttachmentStorage.loadAll(context).filter { it.nodeId == nodeId }
            .forEach { EnergyNodeAttachmentStorage.deleteAttachment(context, it.id) }
    }

    private fun import(file: File) =
        EnergyNodeAttachmentStorage.importAttachment(context, nodeId, Uri.fromFile(file))

    @Test fun pdfReport_hasSeveralReadablePages() = runBlocking {
        val now = System.currentTimeMillis()
        val input = ReportInput(author = "Тест", comment = "Довгий коментар. ".repeat(60))
        val content = ReportComposer.compose(input, RecordQuery(RecordPeriod.ALL), DemoRecords.generate(now), now)
        val result = PdfReportGenerator(directory).generate(content)
        val preview = DocumentPreviews.pdfPage(result.file.path, 0, 400)
        assertTrue(result.pageCount >= 6) // 140 рядків таблиці займають щонайменше 3 сторінки
        assertEquals(result.pageCount, preview?.pageCount)
    }

    @Test fun pdfReport_withoutRecords_isGenerated() = runBlocking {
        val content = ReportComposer.compose(ReportInput(author = "Тест"), RecordQuery(), emptyList(), 0L)
        assertEquals(4, PdfReportGenerator(directory).generate(content).pageCount)
    }

    @Test fun largePhoto_isDownscaled_renamedAndDeleted() {
        val source = File(directory, "photo.png")
        val bitmap = Bitmap.createBitmap(3000, 1500, Bitmap.Config.RGB_565)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val attachment = (import(source) as ImportResult.Success).attachment
        assertEquals(AttachmentKind.PHOTO, attachment.kind)
        assertEquals(2048, ImageLoader.decode(attachment.filePath, 4000)?.width)
        val renamed = EnergyNodeAttachmentStorage.renameAttachment(context, attachment.id, "Щит ТП-1")
        assertEquals("Щит ТП-1", renamed.first { it.id == attachment.id }.displayName)
        EnergyNodeAttachmentStorage.deleteAttachment(context, attachment.id)
        assertFalse(File(attachment.filePath).exists())
    }

    @Test fun unsupportedFile_isRejected() {
        val fake = File(directory, "virus.jpg").apply { writeText("це не зображення") }
        assertTrue(import(fake) is ImportResult.Failure)
        assertTrue(EnergyNodeAttachmentStorage.loadAll(context).none { it.nodeId == nodeId })
    }

    @Test fun sampleSize_neverGoesBelowTarget() {
        assertEquals(1, ImageLoader.sampleSize(500, 300, 256))
        assertEquals(8, ImageLoader.sampleSize(4000, 3000, 500))
    }

    @Test fun resourceMonitor_returnsRealValues() = runBlocking {
        val snapshot = ResourceMonitor(context).observe(200).first()
        assertTrue(snapshot.memory.totalMb > 0 && snapshot.memory.percent in 0f..100f)
        assertTrue(snapshot.storage.totalMb > 0)
        assertTrue(snapshot.appCpuPercent in 0f..100f)
    }
}
