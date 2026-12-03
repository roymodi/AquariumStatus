package com.roymodi.aquariumstatus

data class AquariumStatus(
    val time: String = "—",
    val weekday: String = "—",
    val month: String = "—",
    val temperature: String = "—",
    val pumpOut: String = "Unknown",
    val pumpIn: String = "Unknown",
    val wifi: String = "Unknown",
    val isStatusMessage: Boolean = false,
    val isTemperatureMessage: Boolean = false
)

data class AquariumEvent(
    val title: String,
    val detail: String,
    val raw: String
)

object StatusParser {
    fun parse(message: String): AquariumStatus {
        val lines = message.lines()
        val values = mutableMapOf<String, String>()

        lines.forEach { line ->
            val splitAt = line.indexOf(':')
            if (splitAt > 0) {
                val key = line.substring(0, splitAt).trim()
                    .lowercase()
                    .replace(" ", "")
                values[key] = line.substring(splitAt + 1).trim()
            }
        }

        val header = lines.firstOrNull()?.trim().orEmpty()
        val isStatus = header.equals("ESP STATUS", ignoreCase = true)
        val isTemperature = header.equals("WATER TEMPERATURE", ignoreCase = true)

        return AquariumStatus(
            time = values["time"] ?: "—",
            weekday = values["weekday"] ?: "—",
            month = values["month"] ?: "—",
            temperature = values["temperature"] ?: "—",
            pumpOut = values["gpioout"]?.let(::normalisePump) ?: "Unknown",
            pumpIn = values["gpioin"]?.let(::normalisePump) ?: "Unknown",
            wifi = values["wifi"]?.let(::normaliseWifi) ?: "Unknown",
            isStatusMessage = isStatus,
            isTemperatureMessage = isTemperature
        )
    }

    fun eventFrom(message: String): AquariumEvent {
        val title = message.lines().firstOrNull()?.trim()
            ?.takeIf { it.isNotBlank() } ?: "Controller message"
        val detail = message.lines().drop(1).joinToString(" ")
            .ifBlank { message.trim() }
        return AquariumEvent(title, detail, message)
    }

    private fun normalisePump(value: String): String {
        return when (value.trim().uppercase()) {
            "ON", "1", "HIGH", "TRUE", "ACTIVE" -> "ON"
            "OFF", "0", "LOW", "FALSE", "INACTIVE" -> "OFF"
            else -> value
        }
    }

    private fun normaliseWifi(value: String): String {
        val v = value.trim().uppercase()
        return when {
            v.contains("OFFLINE") || v.contains("DISCONNECTED") || v.contains("FAILED") || v == "OFF" || v == "0" -> "Disconnected"
            v.contains("CONNECTED") || v == "ON" || v == "1" -> "Connected"
            else -> value
        }
    }
}
