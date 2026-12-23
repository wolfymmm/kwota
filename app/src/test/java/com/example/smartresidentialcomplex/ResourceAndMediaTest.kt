package com.example.smartresidentialcomplex

import com.example.smartresidentialcomplex.data.media.DocumentPreviews
import com.example.smartresidentialcomplex.data.media.FileTypeDetector
import com.example.smartresidentialcomplex.data.media.MediaFileType
import com.example.smartresidentialcomplex.data.resources.ResourceLevel
import com.example.smartresidentialcomplex.data.resources.ResourceMath
import com.example.smartresidentialcomplex.ui.components.GaugeLevel
import com.example.smartresidentialcomplex.ui.components.GaugeMetric
import com.example.smartresidentialcomplex.ui.components.Trend
import org.junit.Assert.assertEquals
import org.junit.Test

/** Обчислення моніторингу, анімованої шкали та розпізнавання файлів. */
class ResourceAndMediaTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun cpuPercent_usesAllCores_andHandlesZeroInterval() {
        assertEquals(50f, ResourceMath.cpuPercent(2000, 1000, 4), 0.01f)
        assertEquals(100f, ResourceMath.cpuPercent(9000, 1000, 4), 0.01f)
        assertEquals(0f, ResourceMath.cpuPercent(100, 0, 4), 0f)
        assertEquals(0f, ResourceMath.cpuPercent(100, 100, 0), 0f)
    }

    @Test fun percent_andNetworkSpeed() {
        assertEquals(25f, ResourceMath.percent(1, 4), 0f)
        assertEquals(0f, ResourceMath.percent(1, 0), 0f)
        assertEquals(8f, ResourceMath.kilobitsPerSecond(1000, 1000), 0f)
        assertEquals(0f, ResourceMath.kilobitsPerSecond(-1, 1000), 0f)
    }

    @Test fun levels_changeAtThresholds() {
        assertEquals(ResourceLevel.NORMAL, ResourceMath.level(69.9f))
        assertEquals(ResourceLevel.ELEVATED, ResourceMath.level(70f))
        assertEquals(ResourceLevel.CRITICAL, ResourceMath.level(90f))
        assertEquals(ResourceLevel.CRITICAL, ResourceMath.batteryLevel(15f, isCharging = false))
        assertEquals(ResourceLevel.NORMAL, ResourceMath.batteryLevel(15f, isCharging = true))
    }

    @Test fun gauge_levelFractionAndTrend() {
        assertEquals(GaugeLevel.NORMAL, GaugeMetric.TEMPERATURE.level(55.0))
        assertEquals(GaugeLevel.WARNING, GaugeMetric.TEMPERATURE.level(65.0))
        assertEquals(GaugeLevel.CRITICAL, GaugeMetric.TEMPERATURE.level(65.1))
        assertEquals(1f, GaugeMetric.POWER.fraction(500.0), 0f)
        assertEquals(Trend.STEADY, Trend.of(null, 10.0, 100.0))
        assertEquals(Trend.STEADY, Trend.of(10.0, 10.5, 100.0))
        assertEquals(Trend.UP, Trend.of(10.0, 12.0, 100.0))
        assertEquals(Trend.DOWN, Trend.of(12.0, 10.0, 100.0))
    }

    @Test fun fileType_isDetectedByContent() {
        val zip = bytes(0x50, 0x4B, 0x03, 0x04)
        assertEquals(MediaFileType.IMAGE, FileTypeDetector.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0), "a.pdf"))
        assertEquals(MediaFileType.PDF, FileTypeDetector.detect("%PDF-1.7".toByteArray(), "без розширення"))
        assertEquals(MediaFileType.DOCX, FileTypeDetector.detect(zip, "Акт.DOCX"))
        assertEquals(MediaFileType.UNSUPPORTED, FileTypeDetector.detect(zip, "app.apk"))
        assertEquals(MediaFileType.UNSUPPORTED, FileTypeDetector.detect("MZ".toByteArray(), "photo.jpg"))
        assertEquals(MediaFileType.UNSUPPORTED, FileTypeDetector.detect(ByteArray(0), "a.jpg"))
    }

    @Test fun docxXml_isConvertedToText() {
        val xml = "<w:p><w:r><w:t>Акт &amp; огляд</w:t></w:r></w:p><w:p><w:t>Рядок</w:t><w:br/><w:t>2</w:t></w:p>"
        assertEquals("Акт & огляд\nРядок 2", DocumentPreviews.docxXmlToText(xml))
    }
}
