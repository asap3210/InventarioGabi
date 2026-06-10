package com.example.inventoryscanner.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InventoryRecord(
    val id: Long,
    val objectCode: String,
    val roomCode: String,
    val scannedAtMillis: Long
) {
    fun formattedTimestamp(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return formatter.format(Date(scannedAtMillis))
    }
}
