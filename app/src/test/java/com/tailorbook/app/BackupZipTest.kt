package com.tailorbook.app

import com.tailorbook.app.data.backup.BackupZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupZipTest {
    private fun tmp(): File = Files.createTempDirectory("tb").toFile()

    private fun makeSource(): Triple<File, File, ByteArray> {
        val dir = tmp()
        val db = File(dir, "db.sqlite").apply { writeBytes(ByteArray(50_000) { (it % 251).toByte() }) }
        val photos = File(dir, "photos").apply { mkdirs() }
        File(photos, "a.jpg").writeBytes(ByteArray(1234) { 7 })
        File(photos, "b.jpg").writeBytes(ByteArray(4321) { 9 })
        return Triple(db, photos, db.readBytes())
    }

    private val meta = BackupZip.Meta("1.0.0", 1, 1_700_000_000_000, 12, 30)

    @Test fun roundTripPreservesEveryByte() {
        val (db, photos, dbBytes) = makeSource()
        val out = ByteArrayOutputStream()
        BackupZip.write(db, photos, meta, out)

        val v = BackupZip.extractAndVerify(ByteArrayInputStream(out.toByteArray()), tmp(), maxSchemaVersion = 1)
        assertArrayEquals(dbBytes, v.dbFile.readBytes())
        assertEquals(2, v.photoCount)
        assertArrayEquals(File(photos, "a.jpg").readBytes(), File(v.photosDir, "a.jpg").readBytes())
        assertEquals(12, v.meta.customerCount)
        assertEquals(30, v.meta.orderCount)
    }

    @Test fun tamperedFileIsRejected() {
        val (db, photos, _) = makeSource()
        val out = ByteArrayOutputStream()
        BackupZip.write(db, photos, meta, out)

        // Rebuild the zip with one byte of the database changed.
        val tampered = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zin ->
            ZipOutputStream(tampered).use { zout ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    val bytes = zin.readBytes()
                    if (e.name == BackupZip.DB_ENTRY) bytes[100] = (bytes[100] + 1).toByte()
                    zout.putNextEntry(ZipEntry(e.name)); zout.write(bytes); zout.closeEntry()
                }
            }
        }
        try {
            BackupZip.extractAndVerify(ByteArrayInputStream(tampered.toByteArray()), tmp(), 1)
            fail("Tampered backup should be rejected")
        } catch (_: BackupZip.CorruptBackupException) { }
    }

    @Test fun truncatedFileIsRejected() {
        val (db, photos, _) = makeSource()
        val out = ByteArrayOutputStream()
        BackupZip.write(db, photos, meta, out)
        val half = out.toByteArray().copyOf(out.size() / 2)
        try {
            BackupZip.extractAndVerify(ByteArrayInputStream(half), tmp(), 1)
            fail("Truncated backup should be rejected")
        } catch (_: Exception) { }
    }

    @Test fun newerSchemaIsRejected() {
        val (db, photos, _) = makeSource()
        val out = ByteArrayOutputStream()
        BackupZip.write(db, photos, meta.copy(schemaVersion = 5), out)
        try {
            BackupZip.extractAndVerify(ByteArrayInputStream(out.toByteArray()), tmp(), 1)
            fail("Newer schema should be rejected")
        } catch (_: BackupZip.CorruptBackupException) { }
    }

    @Test fun zipSlipIsRejected() {
        val evil = ByteArrayOutputStream()
        ZipOutputStream(evil).use { z ->
            z.putNextEntry(ZipEntry("photos/../../evil.txt")); z.write(1); z.closeEntry()
        }
        try {
            BackupZip.extractAndVerify(ByteArrayInputStream(evil.toByteArray()), tmp(), 1)
            fail("Path traversal should be rejected")
        } catch (_: BackupZip.CorruptBackupException) { }
    }
}
