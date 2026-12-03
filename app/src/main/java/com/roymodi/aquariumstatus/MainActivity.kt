package com.roymodi.aquariumstatus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
    var rawMessage by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(AquariumStatus()) }
    var lastUpdated by remember { mutableStateOf("No message imported yet") }
    val events = remember { mutableStateListOf<AquariumEvent>() }
    var feedback by remember { mutableStateOf("Telegram connection is not configured yet.") }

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
        item {
            StatusCard("WI-FI", status.wifi, Modifier.fillMaxWidth())
        }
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
                label = { Text("Paste a Telegram message") },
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
            item {
                Text("No events imported yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(events.take(30)) { event ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(event.title, fontWeight = FontWeight.SemiBold)
                        Text(event.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Text("Connection: Manual import mode • Telegram MTProto integration is the next build step.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
        }
    }
}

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
