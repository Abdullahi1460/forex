package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AuditLogEntity
import com.example.ui.AppState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ActivityScreen(
    state: AppState,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit
) {
    val sc = LocalStatusColors.current
    var search by remember { mutableStateOf("") }
    var resultFilter by remember { mutableStateOf("all") } // all | success | failure | pending
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(state.auditLogs, search, resultFilter) {
        state.auditLogs.filter { log ->
            val matchesResult = resultFilter == "all" || log.result.equals(resultFilter, true)
            val matchesQuery = search.isBlank() ||
                log.eventType.contains(search, true) ||
                log.userName.contains(search, true) ||
                (log.deviceName?.contains(search, true) == true) ||
                (log.currencyCode?.contains(search, true) == true) ||
                (log.newValue?.contains(search, true) == true)
            matchesResult && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Activity & Audit Log", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Append-only immutable history (${state.auditLogs.size} events)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Export Bar
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = state.auditLogs.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("export_csv_button")
                ) {
                    Icon(Icons.Rounded.TableChart, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV")
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    enabled = state.auditLogs.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("export_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PDF")
                }
            }
        }

        // Search & Result Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Filter by event, user, currency, or device...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("audit_search_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("all" to "All", "success" to "Success", "failure" to "Failure", "pending" to "Pending").forEach { (key, label) ->
                        FilterChip(
                            selected = resultFilter == key,
                            onClick = { resultFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.History,
                    title = "No matching audit records",
                    description = "Rate publications, device registrations, commands, and configuration changes are recorded automatically and cannot be edited by operators."
                )
            }
        } else {
            items(filtered, key = { it.id }) { log ->
                AuditLogRow(
                    log = log,
                    expanded = expandedId == log.id,
                    onToggle = { expandedId = if (expandedId == log.id) null else log.id }
                )
            }
        }
    }
}

@Composable
private fun AuditLogRow(
    log: AuditLogEntity,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val sc = LocalStatusColors.current
    val (color, bg) = when (log.result.lowercase()) {
        "success" -> sc.success to sc.successContainer
        "failure" -> sc.danger to sc.dangerContainer
        else -> sc.warning to sc.warningContainer
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = log.eventType.replace("_", " "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${log.userName} • ${formatTimestamp(log.createdAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(log.result.uppercase(), color, bg, showDot = false)
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                log.deviceName?.let { DetailLine("Device", it) }
                log.currencyCode?.let { DetailLine("Currency", it) }
                log.previousValue?.let { DetailLine("Previous", it) }
                log.newValue?.let { DetailLine("New Value", it) }
                log.commandReference?.let { DetailLine("Command Ref", it.take(16)) }
                log.failureReason?.let { DetailLine("Reason", it) }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), modifier = Modifier.padding(start = 12.dp))
    }
}
