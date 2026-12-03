package com.roymodi.aquariumstatus

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AquariumDashboard()
                }
            }
        }
    }
}

@Composable
private fun AquariumDashboard() {
    val context = LocalContext.current
    var rawMessage by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(AquariumStatus()) }
    var lastUpdated by remember { mutableStateOf("No Telegram messages received yet") }
    val events = remember { mutableStateListOf<AquariumEvent>() }
    var feedback by remember { mutableStateOf("Connect your Telegram account to load aquarium data.") }
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var twoStepPassword by remember { mutableStateOf("") }
    var telegramState by remember { mutableStateOf(TelegramUiState()) }

    val telegram = remember {
        TelegramManager(
            context = context,
            onState = { telegramState = it },
            onTextMessage = { message ->
                val parsed = StatusParser.parse(message)
                when {
                    parsed.isStatusMessage -> {
                        status = parsed
                        feedback = "Live ESP STATUS received from Telegram."
                    }
                    parsed.isTemperatureMessage -> {
                        status = status.copy(
                            temperature = parsed.temperature,
                            time = if (parsed.time != "—") parsed.time else status.time
                        )
                        feedback = "Temperature notification received from Telegram."
                    }
                }
                events.add(0, StatusParser.eventFrom(message))
                while (events.size > 100) events.removeAt(events.lastIndex)
                lastUpdated = "Updated from Telegram"
            }
        )
    }

    LaunchedEffect(Unit) {
        telegram.savedCredentials()?.let {
            apiId = it.first
            apiHash = it.second
        }
        telegram.reconnectSaved()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Aquarium Status", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text("ESP12F controller dashboard", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Telegram connection", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold)
                    }
                    Text(telegramState.message, style = MaterialTheme.typography.bodyMedium)
                    telegramState.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    if (!telegramState.connected && telegramState.qrLink == null) {
                        OutlinedTextField(
                            value = apiId,
                            onValueChange = { apiId = it.filter(Char::isDigit) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Telegram api_id") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = apiHash,
                            onValueChange = { apiHash = it.trim() },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Telegram api_hash") },
                            singleLine = true
                        )
                        Button(
                            onClick = { telegram.connect(apiId.toIntOrNull() ?: 0, apiHash) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Connect Telegram") }
                        Text(
                            "Create api_id and api_hash at my.telegram.org → API development tools. No phone-number field is used here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (telegramState.needsPassword) {
                        OutlinedTextField(
                            value = twoStepPassword,
                            onValueChange = { twoStepPassword = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Telegram two-step verification password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                telegram.submitTwoStepPassword(twoStepPassword)
                                twoStepPassword = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Verify Telegram password") }
                    }

                    telegramState.qrLink?.let { link ->
                        val qr = remember(link) { createQrBitmap(link) }
                        if (qr != null) {
                            Image(
                                bitmap = qr.asImageBitmap(),
                                contentDescription = "Telegram QR login code",
                                modifier = Modifier.size(230.dp)
                            )
                        }
                        Text("Approve this login from your already signed-in Telegram account.")
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                }.onFailure {
                                    telegramState = telegramState.copy(error = "Could not open Telegram. Use Telegram Settings → Devices to scan the QR code from another device.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open Telegram to approve") }
                    }

                    if (telegramState.connected) {
                        Text("Select the conversation that receives your aquarium bot messages.",
                            style = MaterialTheme.typography.bodySmall)
                        if (telegramState.chats.isEmpty()) {
                            Text("Loading conversations… If your aquarium bot chat is missing, open it in Telegram and return here.")
                        } else {
                            telegramState.chats.forEach { chat ->
                                Button(
                                    onClick = { telegram.openTelegramChat(chat.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (telegramState.selectedChatId == chat.id) "✓  ${chat.title}" else chat.title,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        TextButton(onClick = { telegram.logout() }) { Text("Disconnect Telegram") }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("WATER TEMPERATURE", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text(status.temperature, style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold)
                        if (status.temperature != "—" && status.temperature != "ERROR" && !status.temperature.contains("°")) {
                            Text(" °C", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    Text("Controller time: ${status.time}", style = MaterialTheme.typography.bodyMedium)
                    Text(listOf(status.weekday, status.month).filter { it != "—" }.joinToString(" • ")
                        .ifBlank { "Controller date unavailable" },
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusCard("PUMP OUT", status.pumpOut, Modifier.weight(1f))
                StatusCard("PUMP IN", status.pumpIn, Modifier.weight(1f))
            }
        }
        item { StatusCard("WI-FI", status.wifi, Modifier.fillMaxWidth()) }

        item {
            Text("Controller messages", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
            Text(lastUpdated, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(feedback, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary)
        }

        item {
            OutlinedTextField(
                value = rawMessage,
                onValueChange = { rawMessage = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Paste a Telegram message (test mode)") },
                placeholder = { Text("ESP STATUS\nTime: ...\nTemperature: ...") },
                minLines = 4
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (rawMessage.isNotBlank()) {
                        val parsed = StatusParser.parse(rawMessage)
                        when {
                            parsed.isStatusMessage -> {
                                status = parsed
                                feedback = "ESP STATUS message parsed."
                            }
                            parsed.isTemperatureMessage -> {
                                status = status.copy(
                                    temperature = parsed.temperature,
                                    time = if (parsed.time != "—") parsed.time else status.time
                                )
                                feedback = "Temperature notification parsed."
                            }
                            else -> feedback = "Message saved as an event; no status fields updated."
                        }
                        events.add(0, StatusParser.eventFrom(rawMessage))
                        lastUpdated = "Imported just now"
                        rawMessage = ""
                    }
                }) { Text("Import message") }
                TextButton(onClick = {
                    rawMessage = ""
                    status = AquariumStatus()
                    events.clear()
                    lastUpdated = "Cleared"
                    feedback = "Local dashboard data cleared."
                }) { Text("Clear") }
            }
        }

        item {
            Text("Recent events", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
        }
        if (events.isEmpty()) {
            item { Text("No events received yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(events.take(50)) { event ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(event.title, fontWeight = FontWeight.SemiBold)
                        Text(event.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Text("Telegram connection is read-only. No pump commands are sent from this app.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
        }
    }
}

private fun createQrBitmap(value: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 640, 640)
    Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).also { bitmap ->
        for (x in 0 until 640) {
            for (y in 0 until 640) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
    }
}.getOrNull()

@Composable
private fun StatusCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(5.dp))
            Text(value, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold)
        }
    }
}
