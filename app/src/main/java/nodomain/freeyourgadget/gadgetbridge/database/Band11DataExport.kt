/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.database

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Base64
import android.util.JsonWriter
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummaryDao
import nodomain.freeyourgadget.gadgetbridge.entities.GenericHrvValueSampleDao
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiActivitySampleDao
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiDailySummarySampleDao
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiManualSampleDao
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiSleepStageSampleDao
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiSleepTimeSampleDao
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object Band11DataExport {
    private val tables = linkedMapOf(
        "activity" to XiaomiActivitySampleDao.TABLENAME,
        "daily_summary" to XiaomiDailySummarySampleDao.TABLENAME,
        "manual_measurements" to XiaomiManualSampleDao.TABLENAME,
        "sleep_sessions" to XiaomiSleepTimeSampleDao.TABLENAME,
        "sleep_stages" to XiaomiSleepStageSampleDao.TABLENAME,
        "heart_rate_variability" to GenericHrvValueSampleDao.TABLENAME,
        "workout_summaries" to BaseActivitySummaryDao.TABLENAME,
    )

    fun write(context: Context, destination: Uri, band: GBDevice, csv: Boolean) {
        GBApplication.acquireDB().use { db ->
            val deviceId = DBHelper.findDevice(band, db.daoSession)?.id
                ?: throw IOException("No local device record")
            val database = db.database
            database.beginTransactionNonExclusive()
            try {
                val stream = context.contentResolver.openOutputStream(destination, "wt")
                    ?: throw IOException("Output could not be opened")
                stream.use { output ->
                    if (csv) writeCsv(output, database, deviceId) else writeJson(output, database, deviceId)
                }
                database.setTransactionSuccessful()
            } finally {
                database.endTransaction()
            }
        }
    }

    private fun writeJson(output: OutputStream, database: SQLiteDatabase, deviceId: Long) {
        JsonWriter(output.bufferedWriter(Charsets.UTF_8)).use { json ->
            json.setSerializeNulls(true)
            json.beginObject()
            json.name("schema_version").value(1L)
            for ((name, table) in tables) {
                json.name(name).beginArray()
                rows(database, table, deviceId).use { cursor ->
                    val columns = cursor.columnNames
                    while (cursor.moveToNext()) {
                        json.beginObject()
                        for ((index, column) in columns.withIndex()) {
                            json.name(column)
                            when (cursor.getType(index)) {
                                Cursor.FIELD_TYPE_NULL -> json.nullValue()
                                Cursor.FIELD_TYPE_INTEGER -> json.value(cursor.getLong(index))
                                Cursor.FIELD_TYPE_FLOAT -> {
                                    val reading = cursor.getDouble(index)
                                    if (reading.isFinite()) json.value(reading) else json.nullValue()
                                }
                                Cursor.FIELD_TYPE_BLOB -> json.value(Base64.encodeToString(cursor.getBlob(index), Base64.NO_WRAP))
                                else -> json.value(cursor.getString(index))
                            }
                        }
                        json.endObject()
                    }
                }
                json.endArray()
            }
            json.endObject()
        }
    }

    private fun writeCsv(output: OutputStream, database: SQLiteDatabase, deviceId: Long) {
        ZipOutputStream(output).use { archive ->
            val writer = archive.bufferedWriter(Charsets.UTF_8)
            for ((name, table) in tables) {
                archive.putNextEntry(ZipEntry("$name.csv"))
                rows(database, table, deviceId).use { cursor ->
                    writer.write(cursor.columnNames.joinToString(",") { quote(it) })
                    writer.write("\r\n")
                    while (cursor.moveToNext()) {
                        writer.write((0 until cursor.columnCount).joinToString(",") { index ->
                            when (cursor.getType(index)) {
                                Cursor.FIELD_TYPE_NULL -> ""
                                Cursor.FIELD_TYPE_BLOB -> quote(Base64.encodeToString(cursor.getBlob(index), Base64.NO_WRAP))
                                Cursor.FIELD_TYPE_STRING -> {
                                    val text = cursor.getString(index)
                                    val first = text.trimStart(' ', '\n').firstOrNull()
                                    quote(if (first != null && first in "=+-@\t\r") "'$text" else text)
                                }
                                else -> cursor.getString(index)
                            }
                        })
                        writer.write("\r\n")
                    }
                }
                writer.flush()
                archive.closeEntry()
            }
        }
    }

    private fun rows(database: SQLiteDatabase, table: String, deviceId: Long): Cursor =
        database.query(table, null, "DEVICE_ID = ?", arrayOf(deviceId.toString()), null, null, null)

    private fun quote(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
}
