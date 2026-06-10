package com.example.inventoryscanner.scanner

object BarcodeClassifier {
    private val roomRegex = Regex("^(SALA|ROOM)[:_-][A-Za-z0-9._-]+$", RegexOption.IGNORE_CASE)
    private val objectRegex = Regex("^((OBJ|ITEM|ASSET)[:_-][A-Za-z0-9._-]+|[0-9]{8,14})$", RegexOption.IGNORE_CASE)

    fun classify(rawValue: String): BarcodeScanType {
        val normalized = rawValue.trim().uppercase()
        return when {
            normalized.isBlank() -> BarcodeScanType.Invalid(rawValue, "Código vacío")
            roomRegex.matches(normalized) -> BarcodeScanType.Room(normalized)
            objectRegex.matches(normalized) -> BarcodeScanType.ObjectCode(normalized)
            else -> BarcodeScanType.Invalid(
                normalized,
                "Formato no reconocido. Usa SALA:<id> para salas y OBJ:<id> o EAN/UPC numérico para objetos."
            )
        }
    }
}

sealed class BarcodeScanType {
    data class Room(val code: String) : BarcodeScanType()
    data class ObjectCode(val code: String) : BarcodeScanType()
    data class Invalid(val raw: String, val reason: String) : BarcodeScanType()
}
