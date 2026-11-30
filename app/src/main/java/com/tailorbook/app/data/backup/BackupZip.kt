package com.tailorbook.app.data.backup

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-JVM backup format (no Android imports, so it is unit-testable).
 *
 * Zip layout:
 *   manifest.properties   app/schema version, counts, SHA-256 of every other entry
 *   tailorbook.db         consistent copy of the Room database
 *   photos/<name>.jpg     every photo
 */
object BackupZip {
    const val MANIFEST = "manifest.properties"
    const val DB_ENTRY = "tailorbook.db"
    const val PHOTOS_DIR = "photos/"
    const val FORMAT_VERSION = 1

    data class Meta(
        val appVersion: String,
        val schemaVersion: Int,
        val createdAtMillis: Long,
        val customerCount: Int,
        val orderCount: Int,
    )

    data class Verified(val meta: Meta, val dbFile: File, val photosDir: File, val photoCount: Int)

    class CorruptBackupException(message: String) : Exception(message)

    fun write(dbFile: File, photosDir: File, meta: Meta, out: OutputStream) {
        val checksums = linkedMapOf<String, String>()
        ZipOutputStream(out.buffered()).use { zip ->
            fun put(name: String, file: File) {
                zip.putNextEntry(ZipEntry(name))
                val md = MessageDigest.getInstance("SHA-256")
                FileInputStream(file).use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n)
                        zip.write(buf, 0, n)
                    }
                }
                zip.closeEntry()
                checksums[name] = md.digest().toHex()
            }
            put(DB_ENTRY, dbFile)
            photosDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { put(PHOTOS_DIR + it.name, it) }

            val props = Properties().apply {
                setProperty("format", FORMAT_VERSION.toString())
                setProperty("appVersion", meta.appVersion)
                setProperty("schemaVersion", meta.schemaVersion.toString())
                setProperty("createdAt", meta.createdAtMillis.toString())
                setProperty("customers", meta.customerCount.toString())
                setProperty("orders", meta.orderCount.toString())
                setProperty("fileCount", checksums.size.toString())
                checksums.forEach { (k, v) -> setProperty("sha256.$k", v) }
            }
            zip.putNextEntry(ZipEntry(MANIFEST))
            props.store(zip, "Tailor Book backup")
            zip.closeEntry()
        }
    }

    /**
     * Extracts into [workDir] (wiped first) and verifies every checksum.
     * Throws [CorruptBackupException] if anything is missing, extra or altered.
     */
    fun extractAndVerify(input: InputStream, workDir: File, maxSchemaVersion: Int): Verified {
        workDir.deleteRecursively()
        workDir.mkdirs()
        val photosOut = File(workDir, "photos").apply { mkdirs() }
        val actual = linkedMapOf<String, String>()
        var props: Properties? = null

        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory) continue
                // Zip-slip protection: only accept our known names.
                val target: File? = when {
                    name == MANIFEST -> null
                    name == DB_ENTRY -> File(workDir, DB_ENTRY)
                    name.startsWith(PHOTOS_DIR) && !name.contains("..") &&
                        name.removePrefix(PHOTOS_DIR).let { it.isNotEmpty() && !it.contains('/') && !it.contains('\\') } ->
                        File(photosOut, name.removePrefix(PHOTOS_DIR))
                    else -> throw CorruptBackupException("Unexpected file in backup: $name")
                }
                if (target == null) {
                    props = Properties().apply { load(zip.readBytes().inputStream()) }
                } else {
                    val md = MessageDigest.getInstance("SHA-256")
                    FileOutputStream(target).use { fos ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = zip.read(buf)
                            if (n < 0) break
                            md.update(buf, 0, n)
                            fos.write(buf, 0, n)
                        }
                    }
                    actual[name] = md.digest().toHex()
                }
            }
        }

        val p = props ?: throw CorruptBackupException("Backup manifest missing")
        val expected = p.stringPropertyNames().filter { it.startsWith("sha256.") }
            .associate { it.removePrefix("sha256.") to p.getProperty(it) }
        if (expected.isEmpty() || !expected.containsKey(DB_ENTRY)) throw CorruptBackupException("Database missing from backup")
        if (expected.keys != actual.keys) throw CorruptBackupException("Backup files do not match manifest")
        expected.forEach { (name, sum) ->
            if (actual[name] != sum) throw CorruptBackupException("Checksum mismatch: $name")
        }
        val schema = p.getProperty("schemaVersion")?.toIntOrNull() ?: throw CorruptBackupException("Unknown schema")
        if (schema > maxSchemaVersion) throw CorruptBackupException("Backup is from a newer app version. Update the app first.")

        val meta = Meta(
            appVersion = p.getProperty("appVersion", "?"),
            schemaVersion = schema,
            createdAtMillis = p.getProperty("createdAt")?.toLongOrNull() ?: 0L,
            customerCount = p.getProperty("customers")?.toIntOrNull() ?: 0,
            orderCount = p.getProperty("orders")?.toIntOrNull() ?: 0,
        )
        return Verified(meta, File(workDir, DB_ENTRY), photosOut, actual.keys.count { it.startsWith(PHOTOS_DIR) })
    }

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
