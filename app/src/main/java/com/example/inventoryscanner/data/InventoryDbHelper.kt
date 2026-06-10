package com.example.inventoryscanner.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class InventoryDbHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_INVENTORY (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                object_code TEXT NOT NULL UNIQUE,
                room_code TEXT NOT NULL,
                scanned_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_inventory_room_code ON $TABLE_INVENTORY(room_code)")
        db.execSQL("CREATE INDEX idx_inventory_scanned_at ON $TABLE_INVENTORY(scanned_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_INVENTORY")
        onCreate(db)
    }

    fun findByObjectCode(objectCode: String): InventoryRecord? {
        readableDatabase.query(
            TABLE_INVENTORY,
            COLUMNS,
            "object_code = ?",
            arrayOf(objectCode),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toInventoryRecord() else null
        }
    }

    fun insert(record: InventoryRecord): Long {
        val values = ContentValues().apply {
            put("object_code", record.objectCode)
            put("room_code", record.roomCode)
            put("scanned_at", record.scannedAtMillis)
        }
        return writableDatabase.insertOrThrow(TABLE_INVENTORY, null, values)
    }

    fun updateObjectLocation(objectCode: String, roomCode: String, scannedAtMillis: Long): Int {
        val values = ContentValues().apply {
            put("room_code", roomCode)
            put("scanned_at", scannedAtMillis)
        }
        return writableDatabase.update(
            TABLE_INVENTORY,
            values,
            "object_code = ?",
            arrayOf(objectCode)
        )
    }

    fun listAll(): List<InventoryRecord> {
        val records = mutableListOf<InventoryRecord>()
        readableDatabase.query(
            TABLE_INVENTORY,
            COLUMNS,
            null,
            null,
            null,
            null,
            "scanned_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) records.add(cursor.toInventoryRecord())
        }
        return records
    }

    fun deleteAll() {
        writableDatabase.delete(TABLE_INVENTORY, null, null)
    }

    private fun android.database.Cursor.toInventoryRecord(): InventoryRecord {
        return InventoryRecord(
            id = getLong(getColumnIndexOrThrow("id")),
            objectCode = getString(getColumnIndexOrThrow("object_code")),
            roomCode = getString(getColumnIndexOrThrow("room_code")),
            scannedAtMillis = getLong(getColumnIndexOrThrow("scanned_at"))
        )
    }

    companion object {
        private const val DB_NAME = "inventory.db"
        private const val DB_VERSION = 1
        private const val TABLE_INVENTORY = "inventory_records"
        private val COLUMNS = arrayOf("id", "object_code", "room_code", "scanned_at")
    }
}
