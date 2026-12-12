package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.ReportAnalyticsAndSearchEngine
import com.example.domain.model.GlobalSearchKind
import com.example.domain.model.GlobalSearchResult
import com.example.ui.components.MoneyText
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

@Composable
fun GlobalSearchScreen(
    uiState: AturDuitUiState,
    onQueryChange: (String) -> Unit,
    onKindFilterChange: (GlobalSearchKind?) -> Unit,
    onResultClick: (GlobalSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val results = remember(
        uiState.globalSearchQuery,
        uiState.globalSearchKindFilter,
        uiState.snapshot,
        uiState.dailyExpenses,
        uiState.expenseCategories,
        uiState.expenseTypes,
        uiState.dailyNotes,
        uiState.reminders,
        uiState.dailyCashCloses
    ) {
        ReportAnalyticsAndSearchEngine.searchAll(
            query = uiState.globalSearchQuery,
            kindFilter = uiState.globalSearchKindFilter,
            snapshot = uiState.snapshot,
            dailyExpenses = uiState.dailyExpenses,
            categories = uiState.expenseCategories,
            dailyNotes = uiState.dailyNotes,
            reminders = uiState.reminders,
            cashCloses = uiState.dailyCashCloses,
            expenseTypes = uiState.expenseTypes
        )
    }

    val isSearching = uiState.globalSearchQuery.isNotBlank() || uiState.globalSearchKindFilter != null

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("global_search_screen_list"),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "global_search_controls") {
            SectionCard {
                Text(
                    text = "Cari Lintas Data Lokal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Temukan pemasukan, pengeluaran, catatan harian, tugas, hutang/piutang, hingga tutup kas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = uiState.globalSearchQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Cari nama, nominal, orang, tanggal, atau catatan...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari"
                        )
                    },
                    trailingIcon = {
                        if (uiState.globalSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("global_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Bersihkan pencarian"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_search_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.globalSearchKindFilter == null,
                        onClick = { onKindFilterChange(null) },
                        label = { Text("Semua") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("global_search_filter_all")
                    )
                    GlobalSearchKind.entries.forEach { kind ->
                        FilterChip(
                            selected = uiState.globalSearchKindFilter == kind,
                            onClick = {
                                onKindFilterChange(
                                    if (uiState.globalSearchKindFilter == kind) null else kind
                                )
                            },
                            label = { Text(kind.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("global_search_filter_${kind.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (!isSearching) {
            item(key = "global_search_overview") {
                SectionCard {
                    Text(
                        text = "Ringkasan Data Tersimpan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ketik kata kunci di atas atau ketuk jenis data untuk langsung melihat daftarnya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    val summaryCounts = listOf(
                        GlobalSearchKind.INCOME to uiState.snapshot.history.size,
                        GlobalSearchKind.EXPENSE to uiState.dailyExpenses.size,
                        GlobalSearchKind.NOTE to uiState.dailyNotes.size,
                        GlobalSearchKind.REMINDER to uiState.reminders.size,
                        GlobalSearchKind.CASH_CLOSE to uiState.dailyCashCloses.size
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summaryCounts.forEach { (kind, count) ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, sem.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(role = Role.Button) {
                                        onKindFilterChange(kind)
                                    }
                                    .testTag("global_search_quick_${kind.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = kind.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "$count data",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = sem.mutedText
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = sem.mutedText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (results.isEmpty()) {
            item(key = "global_search_empty") {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = sem.mutedText,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada data yang cocok.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Coba kata kunci lain atau ubah filter jenis data di atas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                }
            }
        } else {
            item(key = "global_search_result_count") {
                Text(
                    text = "Ditemukan ${results.size} hasil",
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.mutedText,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            items(
                items = results,
                key = { it.id }
            ) { result ->
                GlobalSearchResultCard(
                    result = result,
                    onClick = { onResultClick(result) }
                )
            }
        }
    }
}

@Composable
private fun GlobalSearchResultCard(
    result: GlobalSearchResult,
    onClick: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val (badgeBg, badgeFg) = when (result.kind) {
        GlobalSearchKind.INCOME -> sem.successBadge to sem.onSuccessContainer
        GlobalSearchKind.EXPENSE -> sem.dangerBadge to sem.onDangerContainer
        GlobalSearchKind.NOTE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        GlobalSearchKind.REMINDER -> sem.warningContainer to sem.onWarningContainer
        GlobalSearchKind.CASH_CLOSE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    SectionCard(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("global_search_result_${result.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = result.kind.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = AllocationEngine.formatFriendlyDate(result.dateIso),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = result.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (result.subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = result.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                result.amount?.let { amt ->
                    MoneyText(
                        text = AllocationEngine.formatRupiah(amt),
                        color = if (result.isPositiveAmount) sem.success else MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Buka detail",
                    tint = sem.mutedText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
