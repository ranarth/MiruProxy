package com.ranarth.miruproxy.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.core.LogEntry
import com.ranarth.miruproxy.core.LogFilter
import com.ranarth.miruproxy.core.Outcome
import com.ranarth.miruproxy.core.matches
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTime(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

fun statusColor(log: LogEntry): Color = when {
    log.outcome == Outcome.TIMEOUT -> TimeoutColor
    log.outcome != Outcome.SUCCESS -> FailedColor
    log.fallbackUsed -> FallbackColor
    else -> SuccessColor
}

fun statusLabel(log: LogEntry): String = when {
    log.outcome == Outcome.TIMEOUT -> "● Timeout"
    log.outcome == Outcome.CANCELLED -> "● Cancelled"
    log.outcome == Outcome.FAILED -> "● Failed"
    log.fallbackUsed -> "● Success (Fallback Used)"
    else -> "● Success"
}

@Composable
fun LogDetails(log: LogEntry, includeBodies: Boolean) {
    val tokens = if (log.promptTokens == null) "Tidak tersedia"
    else "${log.promptTokens} in / ${log.completionTokens} out"
    val rows = listOf(
        "Timestamp" to formatTime(log.timestamp),
        "Sumber" to log.source,
        "Provider" to log.provider,
        "API Key" to log.keyLabel,
        "Model" to log.model,
        "Status" to log.outcome.name,
        "HTTP" to (log.httpStatus?.toString() ?: "-"),
        "Response Time" to "%.1fs".format(Locale.US, log.durationMs / 1000.0),
        "Token Usage" to tokens,
        "Cache" to log.cache,
        "Chunk" to log.chunks.toString(),
    )
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (label, value) -> Text("$label: $value") }
            Text("Attempts", fontWeight = FontWeight.SemiBold)
            log.attempts.forEachIndexed { i, a ->
                Text("${i + 1}. ${if (a.chunk.isEmpty()) "" else "[${a.chunk}] "}${a.outcome} ${a.status ?: ""} ${a.model} ${a.durationMs}ms")
                if (a.detail.isNotBlank() && a.outcome != "OK") Text(a.detail, style = MaterialTheme.typography.bodySmall)
            }
            if (log.error.isNotBlank()) Text("Error: ${log.error}", color = MaterialTheme.colorScheme.error)
            if (includeBodies) {
                HorizontalDivider()
                Text("Request", fontWeight = FontWeight.SemiBold)
                Text(log.request, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Text("Response", fontWeight = FontWeight.SemiBold)
                Text(log.response, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun LogsScreen(vm: MainViewModel) {
    val logs by vm.logs.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<LogEntry?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val shown = logs.filter { it.matches(filter, query, formatTime(it.timestamp)) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Activity Logs 📚", style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Cari provider, model, atau waktu") }, singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LogFilter.entries.forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }) }
                    }
                    if (shown.isEmpty()) Text("Belum ada log yang cocok ✨")
                }
            }
            items(shown, key = { it.id }) { log ->
                MiruCard(modifier = Modifier.animateItem().clickable { selected = log }) {
                    Text(statusLabel(log), color = statusColor(log), fontWeight = FontWeight.SemiBold)
                    Text("${log.model} · ${log.provider}")
                    Text("${formatTime(log.timestamp)} · HTTP ${log.httpStatus ?: "-"} · ${log.durationMs} ms · cache ${log.cache}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        AnimatedVisibility(logs.isNotEmpty(), Modifier.align(Alignment.BottomEnd).padding(16.dp), enter = scaleIn(), exit = scaleOut()) {
            FloatingActionButton(onClick = { confirm = true }, shape = CircleShape, containerColor = Color(0xFFF2A0A8), contentColor = Color(0xFF4A1018)) {
                Icon(Icons.Filled.Delete, contentDescription = "Clear all logs")
            }
        }
    }

    if (confirm) {
        ConfirmDialog("Clear All Logs?", "Are you sure you want to delete all activity logs? This action cannot be undone.",
            "Delete All", onConfirm = vm::clearLogs, onDismiss = { confirm = false })
    }
    selected?.let { log ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(statusLabel(log), color = statusColor(log)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { LogDetails(log, includeBodies = true) } },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } },
        )
    }
}
