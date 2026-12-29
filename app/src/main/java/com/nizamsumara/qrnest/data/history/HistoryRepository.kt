package com.nizamsumara.qrnest.data.history

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.WorkerThread
import androidx.room.Room
import com.nizamsumara.qrnest.qr.customization.QrDesign
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Callable

/** Blocking operations for use on an IO dispatcher. Each record owns its imported artwork. */
@WorkerThread
internal class HistoryRepository internal constructor(
    private val db: HistoryDatabase,
    private val logos: File,
) {
    private val dao get() = db.history()

    fun list(): List<HistoryRecord> = dao.newestFirst()
    fun observeHistory() = dao.observeNewestFirst()
    fun get(id: Long): HistoryRecord? = dao.find(id)

    fun logoBytes(id: Long): ByteArray? = synchronized(lock) {
        dao.find(id)?.importedLogo?.let { File(logos, it).readBytes() }
    }

    fun create(record: HistoryRecord, logo: Bitmap? = null): Long = mutate {
        val now = System.currentTimeMillis()
        record.id = 0
        record.createdAt = now
        record.updatedAt = now
        record.importedLogo = logo?.let(::writeLogo)
        if (logo != null) record.bundledLogo = null
        val id = dao.insert(record)
        dao.trim()
        id
    }

    /** A retrieved record retains its own logo unless cleared, replaced or switched to a bundled one. */
    fun update(record: HistoryRecord, logo: Bitmap? = null): Boolean = mutate(reportCleanupFailure = false) {
        val previous = dao.find(record.id) ?: return@mutate false
        updateRecord(previous, record, logo)
    }

    fun updateAppearance(id: Long, design: QrDesign, keepImportedLogo: Boolean): Boolean =
        mutate(reportCleanupFailure = false) {
            val previous = dao.find(id) ?: return@mutate false
            val record = design.historyRecord().apply {
                this.id = id
                qrType = previous.qrType
                originalInput = previous.originalInput
                payload = previous.payload
                if (keepImportedLogo) importedLogo = previous.importedLogo
            }
            val newLogo = design.logo.takeIf { design.logoSample == null && !keepImportedLogo }
            updateRecord(previous, record, newLogo)
        }

    private fun updateRecord(previous: HistoryRecord, record: HistoryRecord, logo: Bitmap?): Boolean {
        record.createdAt = previous.createdAt
        record.updatedAt = System.currentTimeMillis()
        record.importedLogo = when {
            logo != null -> writeLogo(logo)
            record.bundledLogo != null -> null
            else -> previous.importedLogo?.takeIf { it == record.importedLogo }
        }
        if (logo != null) record.bundledLogo = null
        return dao.update(record) == 1
    }

    fun delete(id: Long): Boolean = mutate { dao.delete(id) == 1 }
    fun clear() = mutate { dao.clear() }

    private fun writeLogo(bitmap: Bitmap): String {
        if (!logos.isDirectory && !logos.mkdirs()) throw IOException("Cannot create history artwork folder")
        val file = File(logos, UUID.randomUUID().toString() + ".png")
        FileOutputStream(file).use {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Cannot save history artwork")
            it.fd.sync()
        }
        return file.name
    }

    private fun <T> mutate(reportCleanupFailure: Boolean = true, operation: () -> T): T = synchronized(lock) {
        val result = try {
            db.runInTransaction(Callable { operation() })
        } catch (failure: Exception) {
            runCatching { cleanArtwork() }
            throw failure
        }
        // Once an edit commits, cleanup can retry on the next write or repository open.
        if (reportCleanupFailure) cleanArtwork() else runCatching { cleanArtwork() }
        result
    }

    private fun cleanArtwork() {
        val referenced = dao.logoFiles().toSet()
        logos.listFiles()?.filter { it.isFile && managedLogoName.matches(it.name) && it.name !in referenced }?.forEach {
            if (!it.delete() && it.exists()) throw IOException("Cannot remove unused history artwork")
        }
    }

    companion object {
        private val managedLogoName = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.png")
        private val lock = Any()
        @Volatile private var instance: HistoryRepository? = null

        fun open(context: Context): HistoryRepository = synchronized(lock) {
            instance ?: run {
                val app = context.applicationContext
                val root = app.noBackupFilesDir
                val db = Room.databaseBuilder(app, HistoryDatabase::class.java, File(root, "created-history.db").absolutePath).build()
                HistoryRepository(db, File(root, "created-history-logos")).also {
                    it.cleanArtwork()
                    instance = it
                }
            }
        }
    }
}
