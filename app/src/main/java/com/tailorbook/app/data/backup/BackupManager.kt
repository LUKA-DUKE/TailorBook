package com.tailorbook.app.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.tailorbook.app.BuildConfig
import com.tailorbook.app.data.ImageStore
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.data.db.AppDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.system.exitProcess

data class BackupResult(val customers: Int, val orders: Int, val bytes: Long)

/**
 * Local-only backup and restore through the Storage Access Framework
 * (phone storage, SD card or USB OTG drive). Nothing is sent anywhere.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val repo: TailorRepository,
    private val images: ImageStore,
    private val settings: SettingsRepository,
) {
    fun suggestedFileName(auto: Boolean = false): String =
        (if (auto) "TailorBook-auto-" else "TailorBook-backup-") + LocalDate.now() + ".zip"

    /** Writes a full backup to [uri] (from ACTION_CREATE_DOCUMENT or a tree folder). */
    suspend fun backupTo(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        val snapshot = snapshotDb()
        try {
            val (customers, orders) = repo.counts()
            val meta = BackupZip.Meta(BuildConfig.VERSION_NAME, AppDatabase.SCHEMA_VERSION, System.currentTimeMillis(), customers, orders)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                BackupZip.write(snapshot, images.photosDir, meta, out)
            } ?: error("Cannot open destination")
            settings.setLastBackup(System.currentTimeMillis())
            val size = DocumentFile.fromSingleUri(context, uri)?.length() ?: 0L
            BackupResult(customers, orders, size)
        } finally {
            snapshot.delete()
        }
    }

    /** Backup into app storage (used as the safety copy before a restore). */
    suspend fun backupToFile(dest: File) = withContext(Dispatchers.IO) {
        val snapshot = snapshotDb()
        try {
            val (customers, orders) = repo.counts()
            val meta = BackupZip.Meta(BuildConfig.VERSION_NAME, AppDatabase.SCHEMA_VERSION, System.currentTimeMillis(), customers, orders)
            dest.parentFile?.mkdirs()
            dest.outputStream().use { BackupZip.write(snapshot, images.photosDir, meta, it) }
        } finally {
            snapshot.delete()
        }
    }

    /** Weekly automatic backup into the folder the user picked. Keeps the newest 4. */
    suspend fun autoBackup(treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext false
        if (!tree.canWrite()) return@withContext false
        val name = suggestedFileName(auto = true)
        tree.findFile(name)?.delete()
        val file = tree.createFile("application/zip", name) ?: return@withContext false
        backupTo(file.uri)
        tree.listFiles()
            .filter { it.name?.startsWith("TailorBook-auto-") == true }
            .sortedByDescending { it.name }
            .drop(4)
            .forEach { it.delete() }
        true
    }

    /** Step 1 of restore: check the file. Nothing is changed yet. */
    suspend fun verify(uri: Uri): BackupZip.Verified = withContext(Dispatchers.IO) {
        val work = File(context.cacheDir, "restore")
        context.contentResolver.openInputStream(uri)?.use {
            BackupZip.extractAndVerify(it, work, AppDatabase.SCHEMA_VERSION)
        } ?: throw BackupZip.CorruptBackupException("Cannot open file")
    }

    /**
     * Step 2 of restore: safety copy, then swap database and photos, then restart the app.
     * Room runs any migrations when the restored (older) database is opened again.
     */
    suspend fun applyRestore(verified: BackupZip.Verified) = withContext(Dispatchers.IO) {
        backupToFile(File(context.filesDir, "safety/before-restore.zip"))

        db.close()
        val dbFile = context.getDatabasePath(AppDatabase.NAME)
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
        val tmpDb = File(dbFile.path + ".restore")
        verified.dbFile.copyTo(tmpDb, overwrite = true)
        if (!tmpDb.renameTo(dbFile)) { verified.dbFile.copyTo(dbFile, overwrite = true); tmpDb.delete() }

        val photos = images.photosDir
        photos.listFiles()?.forEach { it.delete() }
        verified.photosDir.listFiles()?.forEach { it.copyTo(File(photos, it.name), overwrite = true) }
        File(context.cacheDir, "restore").deleteRecursively()
    }

    fun restartApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        exitProcess(0)
    }

    fun databaseBytes(): Long {
        val f = context.getDatabasePath(AppDatabase.NAME)
        return f.length() + File(f.path + "-wal").length()
    }

    /** A consistent copy of the database file (WAL flushed first). */
    private fun snapshotDb(): File {
        val dest = File(context.cacheDir, "backup-snapshot.db")
        db.snapshotTo(context.getDatabasePath(AppDatabase.NAME), dest)
        return dest
    }
}
