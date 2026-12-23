package com.example.smartresidentialcomplex

import com.example.smartresidentialcomplex.data.records.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Інтеграція репозиторію з реальною файловою системою, зокрема відновлення після пошкодження. */
class StationRecordRepositoryTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var directory: File
    private lateinit var repository: StationRecordRepository
    private val csv get() = File(directory, RecordFileFormat.CSV.fileName)
    private val json get() = File(directory, RecordFileFormat.JSON.fileName)

    private fun record(id: String) =
        StationRecord(id, StationKind.BATTERY, 1000, 5.0, 20.0, RecordStatus.NORMAL)

    @Before fun setUp() {
        directory = File(temp.root, "records")
        repository = StationRecordRepository(directory)
    }

    @Test fun missingFile_isNotAnError() = runBlocking {
        repository.load(RecordFileFormat.JSON)
        assertFalse(repository.state.value.isError)
        assertTrue(repository.state.value.records.isEmpty())
    }

    @Test fun savedRecords_areReadByNewInstance_fromBothFormats() = runBlocking {
        repository.add(record("a"))
        RecordFileFormat.entries.forEach { format ->
            val other = StationRecordRepository(directory)
            other.load(format)
            assertEquals(listOf(record("a")), other.state.value.records)
        }
    }

    @Test fun corruptedJson_isRestoredFromCsv_andBackedUp() = runBlocking {
        repository.add(record("a"))
        json.writeText("{ broken")
        repository.load(RecordFileFormat.JSON)
        assertEquals(1, repository.state.value.records.size)
        assertTrue(repository.state.value.isError)
        assertEquals("{ broken", File(directory, "${json.name}.bak").readText())
        assertEquals(1, JsonRecordCodec.decode(json.readText()).records.size)
    }

    @Test fun bothFilesCorrupted_reportsErrorWithoutCrash() = runBlocking {
        directory.mkdirs()
        csv.writeText("???")
        json.writeText("???")
        repository.load(RecordFileFormat.CSV)
        assertTrue(repository.state.value.isError)
        assertTrue(repository.state.value.records.isEmpty())
    }

    @Test fun concurrentAdds_loseNothing() = runBlocking {
        List(50) { i -> launch(Dispatchers.Default) { repository.add(record("r$i")) } }.forEach { it.join() }
        assertEquals(50, CsvRecordCodec.decode(csv.readText()).records.size)
    }

    @Test fun addAll_ignoresKnownIds_andDeleteRemoves() = runBlocking {
        repository.addAll(listOf(record("a"), record("b")))
        repository.addAll(listOf(record("b"), record("c")))
        assertEquals(listOf("a", "b", "c"), repository.state.value.records.map { it.id })
        repository.delete("b")
        assertEquals(listOf("a", "c"), JsonRecordCodec.decode(json.readText()).records.map { it.id })
    }

    @Test fun writeFailure_keepsPreviousState() = runBlocking {
        val blocked = StationRecordRepository(File(temp.newFile("not_a_directory"), "records"))
        assertFalse(blocked.add(record("a")))
        assertTrue(blocked.state.value.isError)
        assertTrue(blocked.state.value.records.isEmpty())
    }
}
