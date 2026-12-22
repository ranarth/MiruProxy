package com.ranarth.miruproxy.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ranarth.miruproxy.I18n
import com.ranarth.miruproxy.R
import com.ranarth.miruproxy.Lang
import com.ranarth.miruproxy.MainViewModel
import com.ranarth.miruproxy.core.LineKind
import com.ranarth.miruproxy.core.LogEntry
import com.ranarth.miruproxy.core.LogFilter
import com.ranarth.miruproxy.core.Outcome
import com.ranarth.miruproxy.core.TermLine
import com.ranarth.miruproxy.core.buildTerminal
import com.ranarth.miruproxy.core.matches
import com.ranarth.miruproxy.localize
import com.ranarth.miruproxy.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private fun formatTime(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

fun statusColor(log: LogEntry): Color = when {
    log.outcome == Outcome.RUNNING -> FallbackColor
    log.outcome == Outcome.TIMEOUT -> TimeoutColor
    log.outcome != Outcome.SUCCESS -> FailedColor
    log.fallbackUsed -> FallbackColor
    else -> SuccessColor
}

fun statusLabel(log: LogEntry): String = when {
    log.outcome == Outcome.RUNNING -> tr("● Berjalan", "● Running")
    log.outcome == Outcome.TIMEOUT -> "● Timeout"
    log.outcome == Outcome.CANCELLED -> tr("● Dibatalkan", "● Cancelled")
    log.outcome == Outcome.FAILED -> tr("● Gagal", "● Failed")
    log.fallbackUsed -> tr("● Sukses (pakai Fallback)", "● Success (Fallback Used)")
    else -> tr("● Sukses", "● Success")
}

@Composable
fun LogDetails(log: LogEntry, includeBodies: Boolean) {
    val tokens = if (log.promptTokens == null) tr("Tidak tersedia", "Not available")
    else "${log.promptTokens} in / ${log.completionTokens} out"
    val rows = listOf(
        tr("Waktu", "Timestamp") to formatTime(log.timestamp),
        tr("Sumber", "Source") to log.source,
        "Provider" to log.provider,
        "API Key" to log.keyLabel,
        "Model" to log.model,
        "Status" to statusLabel(log),
        "HTTP" to (log.httpStatus?.toString() ?: "-"),
        tr("Waktu respons", "Response time") to "%.1fs".format(Locale.US, log.durationMs / 1000.0),
        tr("Pemakaian token", "Token usage") to tokens,
        "Cache" to log.cache,
        "Chunk" to log.chunks.toString(),
    )
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (label, value) -> Text("$label: $value") }
            Text(tr("Percobaan", "Attempts"), fontWeight = FontWeight.SemiBold)
            log.attempts.forEachIndexed { i, a ->
                Text("${i + 1}. ${if (a.chunk.isEmpty()) "" else "[${a.chunk}] "}${a.outcome} ${a.status ?: ""} ${a.model} ${a.durationMs}ms")
                if (a.detail.isNotBlank() && a.outcome != "OK") Text(localize(a.detail), style = MaterialTheme.typography.bodySmall)
            }
            if (log.error.isNotBlank()) Text("Error: ${localize(log.error)}", color = MaterialTheme.colorScheme.error)
            if (includeBodies) {
                HorizontalDivider()
                Text("Request", fontWeight = FontWeight.SemiBold)
                Text(log.request, fontFamily = MonoFont, style = MaterialTheme.typography.bodySmall)
                Text("Response", fontWeight = FontWeight.SemiBold)
                Text(log.response, fontFamily = MonoFont, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun colored(line: TermLine, dark: Boolean) = buildAnnotatedString {
    append(line.text)
    fun mark(from: Int, length: Int, style: SpanStyle) {
        if (from >= 0) addStyle(style, from, from + length)
    }
    val accent = terminalColors(dark).accent.let { if (dark) it else Color(0xFF6E5AA8) }
    val color = when {
        line.badge == "429" -> FailedColor
        line.badge == "503" || line.badge == "TO" -> WarningColor
        line.kind == LineKind.OK -> if (dark) SuccessColor else Color(0xFF2F7A57)
        line.kind == LineKind.CACHE -> if (dark) Color(0xFF9DBFF5) else Color(0xFF3D6BC4)
        line.kind == LineKind.WARN -> if (dark) WarningColor else OnWarningContainer
        line.kind == LineKind.ERROR -> if (dark) FailedColor else Color(0xFFB03A47)
        else -> accent
    }
    Regex("#\\d+\\(\\d+\\)").find(line.text)?.let { mark(it.range.first, it.value.length, SpanStyle(color = accent, fontWeight = FontWeight.Bold)) }
    when {
        line.kind == LineKind.HEADER -> mark(0, line.text.length, SpanStyle(color = accent, fontWeight = FontWeight.Bold))
        line.badge == "Success" || line.badge == "Failed" || line.badge == "Cache" ->
            mark(line.text.indexOf(line.badge), line.badge.length, SpanStyle(color = color, fontWeight = FontWeight.Bold))
        line.badge.isNotEmpty() ->
            mark(line.text.indexOf(" ${line.badge}") + 1, line.badge.length, SpanStyle(color = Color(0xFF271622), background = color, fontWeight = FontWeight.Bold))
        line.kind != LineKind.PLAIN -> mark(0, line.text.length, SpanStyle(color = color))
    }
}

private fun LogFilter.dot(): Color = when (this) {
    LogFilter.ALL -> InfoColor
    LogFilter.SUCCESS -> SuccessColor
    LogFilter.FAILED -> FailedColor
    LogFilter.TIMEOUT -> WarningColor
    LogFilter.CACHE -> CacheColor
    LogFilter.FALLBACK -> FallbackColor
}

private fun LogFilter.label(): String = when (this) {
    LogFilter.ALL -> tr("Semua", "All")
    LogFilter.SUCCESS -> tr("Sukses", "Success")
    LogFilter.FAILED -> tr("Gagal", "Failed")
    LogFilter.TIMEOUT -> "Timeout"
    LogFilter.CACHE -> "Cache"
    LogFilter.FALLBACK -> "Fallback"
}

@Composable
fun LogsScreen(vm: MainViewModel) {
    val logs by vm.logs.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<LogEntry?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<List<LogEntry>?>(null) }
    var frozenNow by remember { mutableStateOf(0L) }
    val context = LocalContext.current
    val displayed = if (paused) frozen ?: logs else logs
    // Detik berjalan dipakai untuk menutup batch dengan blok STATUS setelah jeda.
    val liveNow by produceState(System.currentTimeMillis(), displayed) {
        while (true) { value = System.currentTimeMillis(); delay(1_000) }
    }
    val now = if (paused && frozenNow > 0L) frozenNow else liveNow
    val lines = buildTerminal(
        displayed.filter { it.matches(filter, query, formatTime(it.timestamp)) },
        now, I18n.lang == Lang.EN,
    )
    val list = rememberLazyListState()
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val terminal = terminalColors(dark)
    // Seperti terminal: ikuti baris terbaru, kecuali saat dijeda.
    LaunchedEffect(lines.size, paused) { if (!paused && lines.isNotEmpty()) list.scrollToItem(lines.lastIndex) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Log Aktivitas", "Activity Logs"), style = MaterialTheme.typography.headlineMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            tr("Aliran proxy langsung", "Live proxy stream"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (paused) {
                            StatusBadge(
                                tr("Dijeda", "Paused"),
                                container = WarningContainer,
                                content = OnWarningContainer,
                            )
                        }
                    }
                }
                FilledTonalButton(onClick = {
                    if (!paused) {
                        frozen = logs
                        frozenNow = liveNow
                    }
                    paused = !paused
                }) {
                    if (paused) PlayIcon(Modifier.size(16.dp)) else PauseIcon(Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (paused) tr("Lanjut", "Resume") else tr("Jeda", "Pause"))
                }
            }
            MiruTextField(
                query, { query = it }, Modifier.fillMaxWidth(),
                placeholder = { Text(tr("Cari model, ID request, atau status...", "Search model, request ID, or status...")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LogFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f, onClick = { filter = f },
                        label = { Text(f.label()) },
                        leadingIcon = if (f == LogFilter.ALL) null else {
                            { Box(Modifier.size(10.dp).background(f.dot(), CircleShape)) }
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            selectedContainerColor = f.dot().copy(alpha = .20f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = filter == f,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = f.dot(),
                        ),
                    )
                }
            }
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .background(terminal.background, RoundedCornerShape(20.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = list,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    if (lines.isEmpty()) item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                tr("Belum ada log", "No logs yet"),
                                color = terminal.text, fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            )
                            Text(
                                tr(
                                    "Kirim request terjemahan untuk melihat aktivitas proxy langsung di sini.",
                                    "Send a translation request to see live proxy activity here.",
                                ),
                                color = terminal.text, fontFamily = MonoFont, fontSize = 12.sp,
                            )
                        }
                    }
                    items(lines) { line ->
                        Text(
                            colored(line, dark),
                            Modifier.fillMaxWidth().clickable(enabled = line.entryId != null) {
                                selected = displayed.firstOrNull { it.id == line.entryId }
                            },
                            color = terminal.text, fontFamily = MonoFont, fontSize = 12.sp, lineHeight = 19.sp,
                        )
                    }
                }
            }
            MiruCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("✦ Quiet Library Monitor", style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr("Menjaga aliran terjemahanmu tetap nyaman dan stabil.", "Keeping your translation stream cozy and steady."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            enabled = lines.isNotEmpty(),
                            onClick = {
                                copyText(context, lines.joinToString("\n") { it.text })
                                vm.message = tr("Log disalin", "Log copied")
                            },
                        ) { Text(tr("⧉ Salin log", "⧉ Copy raw log")) }
                    }
                    Image(
                        painterResource(R.drawable.mascot_reading),
                        contentDescription = null,
                        modifier = Modifier.width(118.dp).height(88.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
        AnimatedVisibility(logs.isNotEmpty(), Modifier.align(Alignment.BottomEnd).padding(20.dp), enter = scaleIn(), exit = scaleOut()) {
            FloatingActionButton(
                onClick = { confirm = true }, shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Icon(Icons.Filled.Delete, contentDescription = tr("Hapus semua log", "Clear all logs"))
            }
        }
    }

    if (confirm) ClearLogsDialog(vm) { confirm = false }
    selected?.let { log ->
        AlertDialog(
            onDismissRequest = { selected = null },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = { Text(statusLabel(log), color = statusColor(log)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { LogDetails(log, includeBodies = true) } },
            confirmButton = { TextButton(onClick = { selected = null }) { Text(tr("Tutup", "Close")) } },
        )
    }
}

@Composable
fun ClearLogsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    ConfirmDialog(
        tr("Hapus Semua Log?", "Clear All Logs?"),
        tr("Yakin ingin menghapus semua log aktivitas? Tindakan ini tidak bisa dibatalkan.",
            "Are you sure you want to delete all activity logs? This action cannot be undone."),
        tr("Hapus Semua", "Delete All"), onConfirm = vm::clearLogs, onDismiss = onDismiss,
    )
}
