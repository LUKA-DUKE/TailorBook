package com.tailorbook.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CustomerEntity::class,
        MeasurementSetEntity::class,
        MeasurementValueEntity::class,
        OrderEntity::class,
        FabricDetailEntity::class,
        PaymentEntity::class,
        DraftEntity::class,
    ],
    version = AppDatabase.SCHEMA_VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customers(): CustomerDao
    abstract fun measurements(): MeasurementDao
    abstract fun orders(): OrderDao
    abstract fun drafts(): DraftDao

    /** Flushes the WAL into the main file and truncates it. */
    fun checkpoint() {
        openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
    }

    /**
     * Copies a consistent snapshot of the database file to [dest].
     * The copy runs inside a write transaction so nothing can change the file meanwhile.
     */
    fun snapshotTo(dbFile: java.io.File, dest: java.io.File) {
        val wal = java.io.File(dbFile.path + "-wal")
        repeat(3) {
            checkpoint()
            var ok = false
            runInTransaction(Runnable {
                if (!wal.exists() || wal.length() == 0L) {
                    dbFile.copyTo(dest, overwrite = true)
                    ok = true
                }
            })
            if (ok) return
        }
        error("Database is busy. Try the backup again.")
    }

    companion object {
        const val NAME = "tailorbook.db"
        const val SCHEMA_VERSION = 1

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                // WAL protects against corruption on sudden power loss.
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                // Add Migration objects here for future schema versions.
                // Never use fallbackToDestructiveMigration: it would delete customer data.
                .build()
    }
}
