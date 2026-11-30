package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.ReminderGroup
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.OutlineDeleteIconButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatTile
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState
import java.util.Locale

@Composable
fun RemindersScreen(
    uiState: AturDuitUiState,
    onFilterChange: (ReminderType?) -> Unit,
    onSaveReminder: (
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
        nominalTotal: Long
    ) -> String?,
    onToggleStatus: (String) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onRecordPayment: (reminderId: String, amount: Long, dateIso: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val reminders = uiState.reminders

    var showCreateFlow by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var deletingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var paymentTarget by remember { mutableStateOf<ReminderItem?>(null) }
    var completedExpanded by remember { mutableStateOf(false) }

    val totalHutang = remember(reminders) { ReminderEngine.totalHutangSaya(reminders) }
    val totalPiutang = remember(reminders) { ReminderEngine.totalPiutang(reminders) }
    val nearestThree = remember(reminders) { ReminderEngine.getNearestUpcoming(reminders, 3) }
    val grouped = remember(reminders, uiState.reminderFilterType, uiState.reminderCheckNowMillis) {
        ReminderEngine.groupReminders(
            reminders = reminders,
            filterType = uiState.reminderFilterType,
            nowMillis = uiState.reminderCheckNowMillis
        )
    }

    if (showCreateFlow || editingReminder != null) {
        ReminderFormDialog(
            editing = editingReminder,
            onDismiss = {
                showCreateFlow = false
                editingReminder = null
            },
            onSave = { jenis, judul, catatan, tanggal, jam, prioritas, pengulangan, offsets, namaOrang, nominal ->
                val err = onSaveReminder(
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
                    nominal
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
            title = { Text("Hapus Pengingat?") },
            text = { Text("Yakin ingin menghapus pengingat \"${target.judul}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteReminder(target.id)
                        deletingReminder = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    )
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
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, dateIso ->
                onRecordPayment(target.id, amount, dateIso)
                paymentTarget = null
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Ringkasan di atas (Total Hutang Saya, Total Piutang, 3 Pengingat Terdekat)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    label = "Total Hutang Saya",
                    value = AllocationEngine.formatRupiah(totalHutang),
                    valueColor = if (totalHutang > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("summary_total_hutang")
                )
                StatTile(
                    label = "Total Piutang",
                    value = AllocationEngine.formatRupiah(totalPiutang),
                    valueColor = if (totalPiutang > 0L) sem.success else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("summary_total_piutang")
                )
            }
        }

        item {
            SectionCard(modifier = Modifier.testTag("nearest_reminders_card")) {
                Text(
                    text = "3 Pengingat Terdekat",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (nearestThree.isEmpty()) {
                    Text(
                        text = "Belum ada jadwal pengingat aktif.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        nearestThree.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.judul,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${item.jenis.label} • ${AllocationEngine.formatFriendlyDate(item.tanggalJatuhTempo)} ${item.jam}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.mutedText
                                    )
                                }
                                if (item.jenis.isDebtOrReceivable) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    MoneyText(
                                        text = AllocationEngine.formatRupiah(item.sisa),
                                        fontSize = 14.sp,
                                        color = when {
                                            item.sisa == 0L -> MaterialTheme.colorScheme.onSurface
                                            item.jenis == ReminderType.HUTANG_SAYA -> sem.danger
                                            else -> sem.success
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Tombol Besar "+ Pengingat"
        item {
            val buttonBrush = Brush.horizontalGradient(
                colors = listOf(MaterialTheme.colorScheme.primary, Color(0xFF115E59))
            )
            Button(
                onClick = {
                    editingReminder = null
                    showCreateFlow = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("add_reminder_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(buttonBrush, shape = MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "+ Pengingat",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 3. Filter Jenis
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.reminderFilterType == null,
                    onClick = { onFilterChange(null) },
                    label = { Text("Semua") },
                    modifier = Modifier.testTag("filter_all")
                )
                ReminderType.entries.forEach { type ->
                    FilterChip(
                        selected = uiState.reminderFilterType == type,
                        onClick = { onFilterChange(type) },
                        label = { Text(type.label) },
                        modifier = Modifier.testTag("filter_${type.key}")
                    )
                }
            }
        }

        // Empty state if nothing matches
        val totalShown = grouped.values.sumOf { it.size }
        if (totalShown == 0) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsNone,
                            contentDescription = "Tidak ada pengingat",
                            tint = sem.mutedText,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Belum ada pengingat",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tekan tombol \"+ Pengingat\" di atas untuk mencatat tugas, hutang, piutang, atau deadline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // 4. Grouped Reminder Sections
            val activeGroups = listOf(
                ReminderGroup.TERLAMBAT,
                ReminderGroup.HARI_INI,
                ReminderGroup.BESOK,
                ReminderGroup.MINGGU_INI,
                ReminderGroup.MENDATANG
            )

            activeGroups.forEach { group ->
                val list = grouped[group].orEmpty()
                if (list.isNotEmpty()) {
                    val isOverdue = group == ReminderGroup.TERLAMBAT
                    item(key = "header_${group.name}") {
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
                        ReminderItemCard(
                            item = item,
                            isOverdue = isOverdue,
                            onToggleStatus = { onToggleStatus(item.id) },
                            onEdit = { editingReminder = item },
                            onDelete = { deletingReminder = item },
                            onRecordPayment = { paymentTarget = item }
                        )
                    }
                }
            }

            // Selesai (Collapsible)
            val completedList = grouped[ReminderGroup.SELESAI].orEmpty()
            if (completedList.isNotEmpty()) {
                item(key = "header_SELESAI") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { completedExpanded = !completedExpanded }
                            .testTag("toggle_completed_group"),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Selesai (${completedList.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = sem.mutedText,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = if (completedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (completedExpanded) "Tutup Selesai" else "Buka Selesai",
                                tint = sem.mutedText
                            )
                        }
                    }
                }
                if (completedExpanded) {
                    items(
                        items = completedList,
                        key = { it.id }
                    ) { item ->
                        ReminderItemCard(
                            item = item,
                            isOverdue = false,
                            onToggleStatus = { onToggleStatus(item.id) },
                            onEdit = { editingReminder = item },
                            onDelete = { deletingReminder = item },
                            onRecordPayment = { paymentTarget = item }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSectionHeader(
    title: String,
    count: Int,
    isDanger: Boolean
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isDanger) sem.danger else MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderItemCard(
    item: ReminderItem,
    isOverdue: Boolean,
    onToggleStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRecordPayment: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val isDone = item.status == ReminderStatus.SELESAI
    val containerColor = when {
        isOverdue -> sem.dangerContainer
        isDone -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isOverdue -> sem.dangerBorder
        else -> sem.cardBorder
    }

    var showPayments by remember(item.id) { mutableStateOf(false) }

    SectionCard(
        containerColor = containerColor,
        borderColor = borderColor,
        modifier = Modifier.testTag("reminder_card_${item.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = isDone,
                onCheckedChange = { onToggleStatus() },
                modifier = Modifier.testTag("checkbox_reminder_${item.id}")
            )
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.judul,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (isOverdue) sem.onDangerContainer else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SmallBadge(
                        text = item.jenis.label,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        fg = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    val (prioBg, prioFg) = when (item.prioritas) {
                        ReminderPriority.TINGGI -> sem.dangerBadge to sem.onDangerContainer
                        ReminderPriority.SEDANG -> sem.warningContainer to sem.onWarningContainer
                        ReminderPriority.RENDAH -> sem.successBadge to sem.onSuccessContainer
                    }
                    SmallBadge(text = "Prioritas ${item.prioritas.label}", bg = prioBg, fg = prioFg)

                    if (item.pengulangan != ReminderRecurrence.SEKALI) {
                        SmallBadge(
                            text = item.pengulangan.label,
                            bg = MaterialTheme.colorScheme.surfaceVariant,
                            fg = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = if (isOverdue) sem.danger else sem.mutedText,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${AllocationEngine.formatFriendlyDate(item.tanggalJatuhTempo)} • ${item.jam}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Medium,
                        color = if (isOverdue) sem.danger else sem.mutedText
                    )
                }

                if (item.daftarPengingat.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Ingatkan: ${item.daftarPengingat.joinToString(", ") { it.label }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }

                if (item.catatan.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.catatan,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                }

                if (item.jenis.isDebtOrReceivable) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, sem.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            if (item.namaOrang.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = sem.mutedText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = item.namaOrang,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total: ${AllocationEngine.formatRupiah(item.nominalTotal)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                                Text(
                                    text = "Sisa: ${AllocationEngine.formatRupiah(item.sisa)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.sisa == 0L) sem.success else sem.danger
                                )
                            }
                            if (item.riwayatPembayaran.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${item.riwayatPembayaran.size}x pembayaran (${AllocationEngine.formatRupiah(item.totalTerbayar)}) • ${if (showPayments) "Sembunyikan" else "Lihat rincian"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { showPayments = !showPayments }
                                        .padding(vertical = 2.dp)
                                )
                                AnimatedVisibility(visible = showPayments) {
                                    Column(modifier = Modifier.padding(top = 4.dp)) {
                                        item.riwayatPembayaran.forEach { pay ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = AllocationEngine.formatIndonesianDate(pay.dateIso),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sem.mutedText
                                                )
                                                Text(
                                                    text = AllocationEngine.formatRupiah(pay.amount),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = JetBrainsMono
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = sem.cardBorder)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (item.jenis.isDebtOrReceivable && item.sisa > 0L && !isDone) {
                Button(
                    onClick = onRecordPayment,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("pay_installment_${item.id}"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Payments,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Catat pembayaran", style = MaterialTheme.typography.labelLarge)
                }
            }
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("edit_reminder_${item.id}"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Ubah ${item.judul}",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Edit", style = MaterialTheme.typography.labelLarge)
            }
            OutlineDeleteIconButton(
                contentDescription = "Hapus ${item.judul}",
                onClick = onDelete,
                modifier = Modifier.testTag("delete_reminder_${item.id}")
            )
        }
    }
}

@Composable
private fun SmallBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReminderFormDialog(
    editing: ReminderItem?,
    onDismiss: () -> Unit,
    onSave: (
        jenis: ReminderType,
        judul: String,
        catatan: String,
        tanggalJatuhTempo: String,
        jam: String,
        prioritas: ReminderPriority,
        pengulangan: ReminderRecurrence,
        daftarPengingat: List<ReminderOffset>,
        namaOrang: String,
        nominalTotal: Long
    ) -> String?
) {
    var stepSelectType by remember(editing?.id) { mutableStateOf(editing == null) }
    var selectedType by remember(editing?.id) { mutableStateOf(editing?.jenis ?: ReminderType.TUGAS) }

    var judul by remember(editing?.id) { mutableStateOf(editing?.judul ?: "") }
    var catatan by remember(editing?.id) { mutableStateOf(editing?.catatan ?: "") }
    var tanggalIso by remember(editing?.id) {
        mutableStateOf(editing?.tanggalJatuhTempo ?: AllocationEngine.todayIso())
    }
    var jamHm by remember(editing?.id) {
        mutableStateOf(editing?.jam ?: ReminderEngine.currentTimeHm())
    }
    var prioritas by remember(editing?.id) {
        mutableStateOf(editing?.prioritas ?: ReminderPriority.SEDANG)
    }
    var pengulangan by remember(editing?.id) {
        mutableStateOf(editing?.pengulangan ?: ReminderRecurrence.SEKALI)
    }
    var selectedOffsets by remember(editing?.id) {
        mutableStateOf(
            editing?.daftarPengingat?.toSet()
                ?: ReminderOffset.defaultForType(selectedType).toSet()
        )
    }
    var namaOrang by remember(editing?.id) { mutableStateOf(editing?.namaOrang ?: "") }
    var nominalStr by remember(editing?.id) {
        mutableStateOf(if (editing != null && editing.nominalTotal > 0L) editing.nominalTotal.toString() else "")
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = tanggalIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                tanggalIso = it
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        val parts = jamHm.split(":")
        val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
        val initMin = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val timeState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMin,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pilih Jam Pengingat") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        jamHm = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Batal")
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    stepSelectType -> "Pilih Jenis Pengingat"
                    editing != null -> "Ubah ${selectedType.label}"
                    else -> "Tambah ${selectedType.label}"
                }
            )
        },
        text = {
            if (stepSelectType) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pilih jenis pengingat terlebih dahulu agar form & jadwal pengingat otomatis menyesuaikan:",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalSemanticColors.current.mutedText
                    )
                    ReminderType.entries.forEach { type ->
                        val desc = when (type) {
                            ReminderType.TUGAS -> "Pekerjaan atau keperluan harian • Default: pada waktunya"
                            ReminderType.HUTANG_SAYA -> "Catatan hutang & cicilan • Default: 3 hari, 1 hari, pada waktunya"
                            ReminderType.PIUTANG -> "Tagihan ke orang lain & cicilan • Default: 3 hari, 1 hari, pada waktunya"
                            ReminderType.DEADLINE -> "Batas waktu penting • Default: 1 hari, 1 jam, pada waktunya"
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    selectedType = type
                                    selectedOffsets = ReminderOffset.defaultForType(type).toSet()
                                    stepSelectType = false
                                }
                                .testTag("choose_type_${type.key}"),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, LocalSemanticColors.current.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalSemanticColors.current.mutedText
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (editing == null) {
                        TextButton(
                            onClick = { stepSelectType = true },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Ganti Jenis (${selectedType.label})")
                        }
                    }

                    OutlinedTextField(
                        value = judul,
                        onValueChange = {
                            judul = it
                            errorMsg = null
                        },
                        label = { Text("Judul (Wajib)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reminder_title_input")
                    )

                    if (selectedType.isDebtOrReceivable) {
                        OutlinedTextField(
                            value = namaOrang,
                            onValueChange = {
                                namaOrang = it
                                errorMsg = null
                            },
                            label = { Text("Nama Orang") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reminder_person_input")
                        )
                        MoneyInput(
                            valueDigits = nominalStr,
                            onValueDigitsChange = {
                                nominalStr = it
                                errorMsg = null
                            },
                            label = "Nominal Total (Rp)",
                            modifier = Modifier.testTag("reminder_nominal_input")
                        )
                    }

                    // Tanggal & Jam (Wajib)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 52.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { showDatePicker = true }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("reminder_date_button")
                        ) {
                            Column {
                                Text(
                                    text = "Tanggal (Wajib)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalSemanticColors.current.mutedText
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = AllocationEngine.formatFriendlyDate(tanggalIso),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { showTimePicker = true }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("reminder_time_button")
                        ) {
                            Column {
                                Text(
                                    text = "Jam (Wajib)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalSemanticColors.current.mutedText
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccessTime,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = jamHm,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Prioritas
                    Text("Prioritas", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReminderPriority.entries.forEach { p ->
                            FilterChip(
                                selected = prioritas == p,
                                onClick = { prioritas = p },
                                label = { Text(p.label) }
                            )
                        }
                    }

                    // Pengulangan
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = LocalSemanticColors.current.mutedText
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pengulangan", style = MaterialTheme.typography.labelLarge)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReminderRecurrence.entries.forEach { rec ->
                            FilterChip(
                                selected = pengulangan == rec,
                                onClick = { pengulangan = rec },
                                label = { Text(rec.label) }
                            )
                        }
                    }

                    // Daftar Pengingat (multi-select)
                    Text("Waktu Pengingat (Boleh pilih > 1)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReminderOffset.entries.forEach { offset ->
                            val isSelected = offset in selectedOffsets
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedOffsets = if (isSelected) {
                                        selectedOffsets - offset
                                    } else {
                                        selectedOffsets + offset
                                    }
                                },
                                label = { Text(offset.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = catatan,
                        onValueChange = { catatan = it },
                        label = { Text("Catatan (Opsional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorMsg?.let { err ->
                        AlertBanner(tone = BannerTone.Danger) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!stepSelectType) {
                Button(
                    onClick = {
                        val nominal = nominalStr.toLongOrNull() ?: 0L
                        val orderedOffsets = ReminderOffset.entries.filter { it in selectedOffsets }
                        val err = onSave(
                            selectedType,
                            judul,
                            catatan,
                            tanggalIso,
                            jamHm,
                            prioritas,
                            pengulangan,
                            orderedOffsets,
                            namaOrang,
                            nominal
                        )
                        if (err != null) {
                            errorMsg = err
                        }
                    },
                    modifier = Modifier.testTag("save_reminder_button")
                ) {
                    Text("Simpan")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun InstallmentPaymentDialog(
    reminder: ReminderItem,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, dateIso: String) -> Unit
) {
    var amountStr by remember(reminder.id) { mutableStateOf(reminder.sisa.toString()) }
    var dateIso by remember(reminder.id) { mutableStateOf(AllocationEngine.todayIso()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = dateIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                dateIso = it
                showDatePicker = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Pembayaran / Cicilan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${reminder.judul} — Sisa tagihan: ${AllocationEngine.formatRupiah(reminder.sisa)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalSemanticColors.current.mutedText
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tanggal bayar: ${AllocationEngine.formatFriendlyDate(dateIso)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Pilih tanggal bayar",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                MoneyInput(
                    valueDigits = amountStr,
                    onValueDigitsChange = {
                        amountStr = it
                        errorMsg = null
                    },
                    label = "Nominal Pembayaran (Rp)",
                    isError = errorMsg != null,
                    supportingText = errorMsg,
                    modifier = Modifier.testTag("installment_amount_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountStr.toLongOrNull()
                    if (amount == null || amount <= 0L) {
                        errorMsg = "Masukkan nominal pembayaran yang valid."
                    } else {
                        onConfirm(amount, dateIso)
                    }
                },
                modifier = Modifier.testTag("confirm_installment_button")
            ) {
                Text("Simpan Pembayaran")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
