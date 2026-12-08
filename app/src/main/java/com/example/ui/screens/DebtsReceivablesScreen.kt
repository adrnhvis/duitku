package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.DebtGroup
import com.example.domain.model.DebtInitialCashOption
import com.example.domain.model.DebtPaymentCashOption
import com.example.domain.model.PersonNetDebtSummary
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import com.example.ui.components.AnimatedMoneyStatTile
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.DebtWhatsAppShareDialog
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

private val debtTypes = listOf(ReminderType.HUTANG_SAYA, ReminderType.PIUTANG)

private data class WhatsAppShareTarget(
    val personName: String,
    val message: String
)

/**
 * Halaman Hutang & Piutang (dibuka dari Sidebar):
 * - Dua kartu ringkas beranimasi: Total Hutang Saya dan Total Piutang.
 * - Rekap Bersih per Orang (selisih hutang vs piutang) + tombol kirim pengingat WhatsApp.
 * - Kontrol segmen [Hutang Saya | Piutang].
 * - Pencarian nama orang/judul/catatan + filter chip per orang beserta ringkasan per orang.
 * - Daftar dikelompokkan: Terlambat, Mendatang, Lunas.
 * - Setiap item menampilkan nama orang, progress cicilan, sisa, jatuh tempo, tombol "Catat Pembayaran", dan "WA".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsReceivablesScreen(
    uiState: AturDuitUiState,
    onSelectDebtType: (ReminderType) -> Unit,
    onSearchQueryChange: (String) -> Unit = {},
    onSelectPersonFilter: (String?) -> Unit = {},
    onSaveDebtReminder: (
        editId: String?,
        jenis: ReminderType,
        judul: String,
        catatan: String,
        tanggalJatuhTempo: String,
        jam: String,
        prioritas: ReminderPriority,
        pengulangan: ReminderRecurrence,
        daftarPengingat: List<ReminderOffset>,
        namaOrang: String,
        nominalTotal: Long,
        initialCashOption: DebtInitialCashOption
    ) -> String?,
    onToggleStatus: (String) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onRecordPayment: (
        reminderId: String,
        amount: Long,
        dateIso: String,
        cashOption: DebtPaymentCashOption,
        paymentNote: String
    ) -> Unit,
    onNotifyMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val reminders = uiState.reminders
    val activeType = if (uiState.selectedDebtType.isDebtOrReceivable) {
        uiState.selectedDebtType
    } else {
        ReminderType.HUTANG_SAYA
    }

    var showCreateFlow by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var deletingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var paymentTarget by remember { mutableStateOf<ReminderItem?>(null) }
    var waShareTarget by remember { mutableStateOf<WhatsAppShareTarget?>(null) }
    var netSummaryExpanded by remember { mutableStateOf(false) }

    val totalHutang = remember(reminders) { ReminderEngine.totalHutangSaya(reminders) }
    val totalPiutang = remember(reminders) { ReminderEngine.totalPiutang(reminders) }

    val netPersonSummaries = remember(reminders) {
        ReminderEngine.extractNetPersonSummaries(reminders)
    }

    val personSummaries = remember(reminders, activeType) {
        ReminderEngine.extractPersonSummaries(reminders = reminders, type = activeType)
    }
    val selectedPersonSummary = remember(personSummaries, uiState.debtSelectedPerson) {
        val target = uiState.debtSelectedPerson
        if (target.isNullOrBlank()) null
        else personSummaries.find { it.personName.equals(target, ignoreCase = true) }
    }

    val grouped = remember(
        reminders,
        activeType,
        uiState.reminderCheckNowMillis,
        uiState.debtSearchQuery,
        uiState.debtSelectedPerson
    ) {
        ReminderEngine.groupDebtsAndReceivables(
            reminders = reminders,
            type = activeType,
            nowMillis = uiState.reminderCheckNowMillis,
            searchQuery = uiState.debtSearchQuery,
            selectedPersonName = uiState.debtSelectedPerson
        )
    }

    waShareTarget?.let { target ->
        DebtWhatsAppShareDialog(
            personName = target.personName,
            initialMessage = target.message,
            onDismiss = { waShareTarget = null },
            onNotifyMessage = onNotifyMessage
        )
    }

    if (showCreateFlow || editingReminder != null) {
        ReminderFormDialog(
            editing = editingReminder,
            allowedTypes = debtTypes,
            defaultType = activeType,
            positions = uiState.snapshot.positions,
            bufferBalance = uiState.snapshot.bufferBalance,
            jajanBalance = uiState.snapshot.jajanBalance,
            onDismiss = {
                showCreateFlow = false
                editingReminder = null
            },
            onSaveWithCash = { jenis, judul, catatan, tanggal, jam, prioritas, pengulangan, offsets, namaOrang, nominal, initialCashOption ->
                val err = onSaveDebtReminder(
                    editingReminder?.id,
                    jenis,
                    judul,
                    catatan,
                    tanggal,
                    jam,
                    prioritas,
                    pengulangan,
                    offsets,
                    namaOrang,
                    nominal,
                    initialCashOption
                )
                if (err == null) {
                    showCreateFlow = false
                    editingReminder = null
                }
                err
            }
        )
    }

    deletingReminder?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingReminder = null },
            title = { Text("Hapus Catatan?") },
            text = { Text("Yakin ingin menghapus \"${target.judul}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        if (!uiState.isProcessingTransaction) {
                            onDeleteReminder(target.id)
                            deletingReminder = null
                        }
                    },
                    enabled = !uiState.isProcessingTransaction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_debt_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingReminder = null }) {
                    Text("Batal")
                }
            }
        )
    }

    paymentTarget?.let { target ->
        InstallmentPaymentDialog(
            reminder = target,
            positions = uiState.snapshot.positions,
            bufferBalance = uiState.snapshot.bufferBalance,
            jajanBalance = uiState.snapshot.jajanBalance,
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, dateIso, cashOption, paymentNote ->
                onRecordPayment(target.id, amount, dateIso, cashOption, paymentNote)
                paymentTarget = null
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("debts_receivables_list"),
            contentPadding = appScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Dua kartu ringkas beranimasi: Total Hutang Saya & Total Piutang
            item(key = "debts_summary_tiles") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedMoneyStatTile(
                        label = "Total Hutang Saya",
                        amount = totalHutang,
                        valueColor = if (totalHutang > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_total_hutang")
                    )
                    AnimatedMoneyStatTile(
                        label = "Total Piutang",
                        amount = totalPiutang,
                        valueColor = if (totalPiutang > 0L) sem.success else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_total_piutang")
                    )
                }
            }

            // 1b. Rekap Bersih per Orang + Kirim Tagihan WhatsApp
            if (netPersonSummaries.isNotEmpty()) {
                item(key = "debts_net_person_summary") {
                    NetPersonSummaryCard(
                        summaries = netPersonSummaries,
                        expanded = netSummaryExpanded,
                        onToggleExpanded = { netSummaryExpanded = !netSummaryExpanded },
                        onSelectPerson = { summary ->
                            val targetType = if (summary.netReceivableAmount >= 0L && summary.totalReceivableRemaining > 0L) {
                                ReminderType.PIUTANG
                            } else if (summary.totalDebtRemaining > 0L) {
                                ReminderType.HUTANG_SAYA
                            } else {
                                activeType
                            }
                            onSelectDebtType(targetType)
                            onSelectPersonFilter(summary.personName)
                        },
                        onShareWhatsApp = { summary ->
                            waShareTarget = WhatsAppShareTarget(
                                personName = summary.personName,
                                message = ReminderEngine.buildPersonNetWhatsAppMessage(summary)
                            )
                        }
                    )
                }
            }

            // 2. Segmented control [Hutang Saya | Piutang]
            item(key = "debts_segmented_control") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debts_segmented_row")
                ) {
                    debtTypes.forEachIndexed { index, type ->
                        SegmentedButton(
                            selected = activeType == type,
                            onClick = { onSelectDebtType(type) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = debtTypes.size
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("debt_segment_${type.key}")
                        ) {
                            Text(
                                text = type.label,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (activeType == type) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 3. Pencarian nama orang / judul / catatan
            item(key = "debts_search_bar") {
                OutlinedTextField(
                    value = uiState.debtSearchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari nama orang, judul, atau catatan...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari catatan hutang piutang"
                        )
                    },
                    trailingIcon = {
                        if (uiState.debtSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.testTag("debt_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Hapus pencarian"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_search_input")
                )
            }

            // 4. Filter chip per orang & ringkasan singkat + tombol WA
            if (personSummaries.isNotEmpty()) {
                item(key = "debts_person_chips") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val totalActive = personSummaries.sumOf { it.activeCount }
                            FilterChip(
                                selected = uiState.debtSelectedPerson == null,
                                onClick = { onSelectPersonFilter(null) },
                                label = { Text("Semua ($totalActive)") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("debt_person_chip_all")
                            )
                            personSummaries.forEach { summary ->
                                val isSelected = uiState.debtSelectedPerson.equals(
                                    summary.personName,
                                    ignoreCase = true
                                )
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        onSelectPersonFilter(if (isSelected) null else summary.personName)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text("${summary.personName} (${summary.activeCount})")
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("debt_person_chip_${summary.personName}")
                                )
                            }
                        }

                        AnimatedVisibility(visible = selectedPersonSummary != null) {
                            selectedPersonSummary?.let { person ->
                                val matchedNet = netPersonSummaries.find {
                                    it.personName.equals(person.personName, ignoreCase = true)
                                }
                                SectionCard(modifier = Modifier.testTag("debt_selected_person_summary")) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = person.personName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${person.itemCount} catatan • ${person.activeCount} belum lunas",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = sem.mutedText
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "Total Sisa",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sem.mutedText
                                            )
                                            AnimatedMoneyText(
                                                amount = person.remainingTotal,
                                                color = if (activeType == ReminderType.HUTANG_SAYA) sem.danger else sem.success,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { onSelectPersonFilter(null) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Reset filter")
                                        }
                                        if (matchedNet != null && (matchedNet.totalReceivableRemaining > 0L || matchedNet.totalDebtRemaining > 0L)) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            OutlinedButton(
                                                onClick = {
                                                    waShareTarget = WhatsAppShareTarget(
                                                        personName = matchedNet.personName,
                                                        message = ReminderEngine.buildPersonNetWhatsAppMessage(matchedNet)
                                                    )
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("debt_person_wa_button"),
                                                contentPadding = PaddingValues(horizontal = 12.dp),
                                                shape = MaterialTheme.shapes.small
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Tagih / WA")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val totalShown = grouped.values.sumOf { it.size }
            if (totalShown == 0) {
                item(key = "debts_empty_state") {
                    val hasFilter = uiState.debtSearchQuery.isNotBlank() || !uiState.debtSelectedPerson.isNullOrBlank()
                    SectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = "Belum ada catatan",
                                tint = sem.mutedText,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (hasFilter) {
                                    "Tidak ada catatan yang cocok"
                                } else {
                                    "Belum ada catatan ${activeType.label.lowercase()}"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (hasFilter) {
                                    "Ubah kata kunci pencarian atau pilih filter orang lain."
                                } else {
                                    "Tekan tombol \"+ Hutang/Piutang\" di kanan bawah untuk mencatat."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                DebtGroup.entries.forEach { group ->
                    val list = grouped[group].orEmpty()
                    if (list.isNotEmpty()) {
                        val isOverdue = group == DebtGroup.TERLAMBAT
                        item(key = "debt_header_${group.name}") {
                            GroupSectionHeader(
                                title = group.label,
                                count = list.size,
                                isDanger = isOverdue
                            )
                        }
                        items(
                            items = list,
                            key = { it.id }
                        ) { item ->
                            val canShareWa = item.status == ReminderStatus.BELUM && item.sisa > 0L
                            ReminderItemCard(
                                item = item,
                                isOverdue = isOverdue,
                                isProcessing = uiState.isProcessingTransaction,
                                onToggleStatus = { onToggleStatus(item.id) },
                                onEdit = { editingReminder = item },
                                onDelete = { deletingReminder = item },
                                onRecordPayment = { paymentTarget = item },
                                onShareWhatsApp = if (canShareWa) {
                                    {
                                        waShareTarget = WhatsAppShareTarget(
                                            personName = item.namaOrang.ifBlank { item.judul },
                                            message = ReminderEngine.buildWhatsAppDebtMessage(item)
                                        )
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }
            }

            // Ruang kosong agar FAB tidak menimpa kartu terakhir
            item(key = "debts_bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingReminder = null
                showCreateFlow = true
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    text = "Hutang/Piutang",
                    style = MaterialTheme.typography.labelLarge
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 16.dp)
                .testTag("add_debt_fab")
        )
    }
}

@Composable
private fun NetPersonSummaryCard(
    summaries: List<PersonNetDebtSummary>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectPerson: (PersonNetDebtSummary) -> Unit,
    onShareWhatsApp: (PersonNetDebtSummary) -> Unit
) {
    val sem = LocalSemanticColors.current
    SectionCard(modifier = Modifier.testTag("debt_net_person_summary_card")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onToggleExpanded)
                .testTag("toggle_net_person_summary_button"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Rekap Bersih per Orang",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${summaries.size} orang • Gabungan hutang & piutang aktif",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Tutup rekap bersih per orang" else "Buka rekap bersih per orang",
                tint = sem.mutedText
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                summaries.forEachIndexed { idx, summary ->
                    val net = summary.netReceivableAmount
                    val statusText = when {
                        net > 0L -> "Piutang Bersih ${AllocationEngine.formatRupiah(net)}"
                        net < 0L -> "Hutang Bersih ${AllocationEngine.formatRupiah(-net)}"
                        else -> "Imbang (Rp 0)"
                    }
                    val statusColor = when {
                        net > 0L -> sem.success
                        net < 0L -> sem.danger
                        else -> sem.mutedText
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, sem.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onSelectPerson(summary) }
                            .testTag("net_person_row_${summary.personName}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.personName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (summary.totalDebtRemaining > 0L && summary.totalReceivableRemaining > 0L) {
                                    Text(
                                        text = "Piutang ${AllocationEngine.formatRupiah(summary.totalReceivableRemaining)} • Hutang ${AllocationEngine.formatRupiah(summary.totalDebtRemaining)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.mutedText
                                    )
                                }
                            }
                            if (summary.totalReceivableRemaining > 0L || summary.totalDebtRemaining > 0L) {
                                OutlinedButton(
                                    onClick = { onShareWhatsApp(summary) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("net_person_wa_${summary.personName}"),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Kirim ringkasan ke ${summary.personName} via WhatsApp",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("WA", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    if (idx < summaries.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}
