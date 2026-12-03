package com.roymodi.aquariumstatus

data class AquariumStatus(
    val time: String = "—",
    val weekday: String = "—",
    val month: String = "—",
    val temperature: String = "—",
    val pumpOut: String = "Unknown",
    val pumpIn: String = "Unknown",
    val wifi: String = "Unknown",
    val isStatusMessage: Boolean = false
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
                val value = line.substring(splitAt + 1).trim()
                values[key] = value
            }
        }

        val header = lines.firstOrNull()?.trim().orEmpty()
        val looksLikeStatus = header.equals("ESP STATUS", ignoreCase = true) ||
            (values.containsKey("temperature") &&
             (values.containsKey("gpioout") || values.containsKey("gpioin")))

        return AquariumStatus(
            time = values["time"] ?: "—",
            weekday = values["weekday"] ?: "—",
            month = values["month"] ?: "—",
            temperature = values["temperature"] ?: "—",
            pumpOut = values["gpioout"]?.let(::normaliseState) ?: "Unknown",
            pumpIn = values["gpioin"]?.let(::normaliseState) ?: "Unknown",
            wifi = values["wifi"]?.let(::normaliseWifi) ?: "Unknown",
            isStatusMessage = looksLikeStatus
        )
    }

    fun eventFrom(message: String): AquariumEvent {
        val title = message.lines().firstOrNull()?.trim()
            ?.takeIf { it.isNotBlank() } ?: "Controller message"
        val detail = message.lines().drop(1).joinToString(" ")
            .ifBlank { message.trim() }
        return AquariumEvent(title, detail, message)
    }

    private fun normaliseState(value: String): String {
        val v = value.trim().lowercase()
        return when {
            v in listOf("1", "on", "high", "true", "active") -> "ON"
            v in listOf("0", "off", "low", "false", "inactive") -> "OFF"
            else -> value
        }
    }

    private fun normaliseWifi(value: String): String {
        val v = value.trim().lowercase()
        return when {
            v.contains("connected") || v == "on" || v == "1" -> "Connected"
            v.contains("disconnected") || v.contains("failed") || v == "off" || v == "0" -> "Disconnected"
            else -> value
        }
    }
}
