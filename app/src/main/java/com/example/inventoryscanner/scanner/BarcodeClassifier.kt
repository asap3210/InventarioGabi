package com.example.inventoryscanner.scanner

object BarcodeClassifier {

    private val prefixedRoomRegex =
        Regex("^(SALA|ROOM)[:_-]?[A-Za-z0-9._-]+$", RegexOption.IGNORE_CASE)

    private val prefixedObjectRegex =
        Regex("^(OBJ|ITEM|ASSET)[:_-]?[A-Za-z0-9._-]+$", RegexOption.IGNORE_CASE)

    private val numericObjectRegex =
        Regex("^[0-9]{8,14}$")

    // Ejemplos válidos de sala: A107, B203, LAB01, A-107, SALA:A107, ROOM:A107
    private val simpleRoomRegex =
        Regex("^[A-Z]{1,5}[-_]?[0-9]{1,5}[A-Z0-9._-]*$", RegexOption.IGNORE_CASE)

    fun classify(rawValue: String): BarcodeScanType {
        val normalized = rawValue.trim().uppercase()

        return when {
            normalized.isBlank() ->
                BarcodeScanType.Invalid(rawValue, "Código vacío")

            prefixedRoomRegex.matches(normalized) ->
                BarcodeScanType.Room(normalizePrefixedRoom(normalized))

            simpleRoomRegex.matches(normalized) && !numericObjectRegex.matches(normalized) ->
                BarcodeScanType.Room(normalized)

            prefixedObjectRegex.matches(normalized) ->
                BarcodeScanType.ObjectCode(normalizePrefixedObject(normalized))

            numericObjectRegex.matches(normalized) ->
                BarcodeScanType.ObjectCode(normalized)

            else ->
                BarcodeScanType.Invalid(
                    normalized,
                    "Código leído, pero formato no reconocido: $normalized"
                )
        }
    }

    private fun normalizePrefixedRoom(value: String): String {
        return value
            .replace(Regex("^SALA[:_-]?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^ROOM[:_-]?", RegexOption.IGNORE_CASE), "")
            .trim()
            .uppercase()
    }

    private fun normalizePrefixedObject(value: String): String {
        return value
            .replace(Regex("^OBJ[:_-]?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^ITEM[:_-]?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^ASSET[:_-]?", RegexOption.IGNORE_CASE), "")
            .trim()
            .uppercase()
    }
}

sealed class BarcodeScanType {
    data class Room(val code: String) : BarcodeScanType()
    data class ObjectCode(val code: String) : BarcodeScanType()
    data class Invalid(val raw: String, val reason: String) : BarcodeScanType()
}
