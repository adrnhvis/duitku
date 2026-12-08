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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.BudgetPosition
import com.example.domain.model.DebtInitialCashMode
import com.example.domain.model.DebtInitialCashOption
import com.example.domain.model.DebtPaymentCashMode
import com.example.domain.model.DebtPaymentCashOption
import com.example.domain.model.ReminderGroup
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import com.example.ui.components.AlertBanner
import com.example.ui.components.AnimatedBudgetProgressBar
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.BannerTone
import com.example.ui.components.FloatingBottomNavTotalHeight
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.OutlineDeleteIconButton
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState
import java.util.Locale

private val taskAllowedTypes = listOf(ReminderType.TUGAS, ReminderType.DEADLINE)

/**
 * Tab Tugas (sebelumnya Pengingat):
 * - Hanya menampilkan jenis Tugas dan Deadline (penyimpanan tetap satu tabel Pengingat).
 * - Kartu "Pengingat Terdekat" hanya muncul jika ada isinya.
 * - Baris filter non-gulir: Semua | Tugas | Deadline.
 * - Dikelompokkan: Terlambat, Hari ini, Besok, Minggu ini, Mendatang, Selesai (bisa dilipat).
 * - Tombol mengambang "+ Tugas" dengan satu ikon plus.
 */
@Composable
fun TasksScreen(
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
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val taskReminders = remember(uiState.reminders) {
        ReminderEngine.filterTasksAndDeadlines(uiState.reminders)
    }

    var showCreateFlow by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var deletingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var completedExpanded by remember { mutableStateOf(false) }

    val nearestThree = remember(taskReminders) {
        ReminderEngine.getNearestUpcoming(taskReminders, 3)
    }
    val activeFilter = uiState.reminderFilterType?.takeIf { !it.isDebtOrReceivable }
    val grouped = remember(taskReminders, activeFilter, uiState.reminderCheckNowMillis) {
        ReminderEngine.groupTasks(
            reminders = taskReminders,
            filterType = activeFilter,
            nowMillis = uiState.reminderCheckNowMillis
        )
    }

    if (showCreateFlow || editingReminder != null) {
        ReminderFormDialog(
            editing = editingReminder,
            allowedTypes = taskAllowedTypes,
            defaultType = activeFilter ?: ReminderType.TUGAS,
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
            title = { Text("Hapus Tugas?") },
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
                    modifier = Modifier.testTag("confirm_delete_reminder_button")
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

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tasks_screen_list"),
            contentPadding = appScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Kartu "Pengingat Terdekat" hanya tampil jika ada isinya
            if (nearestThree.isNotEmpty()) {
                item(key = "tasks_nearest_card") {
                    SectionCard(modifier = Modifier.testTag("nearest_reminders_card")) {
                        Text(
                            text = "Pengingat Terdekat",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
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
                                }
                            }
                        }
                    }
                }
            }

            // Filter chip non-gulir: Semua | Tugas | Deadline
            item(key = "tasks_filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasks_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeFilter == null,
                        onClick = { onFilterChange(null) },
                        label = {
                            Text(
                                text = "Semua",
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("filter_all")
                    )
                    taskAllowedTypes.forEach { type ->
                        FilterChip(
                            selected = activeFilter == type,
                            onClick = { onFilterChange(type) },
                            label = {
                                Text(
                                    text = type.label,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("filter_${type.key}")
                        )
                    }
                }
            }

            val totalShown = grouped.values.sumOf { it.size }
            if (totalShown == 0) {
                item(key = "tasks_empty_state") {
                    SectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsNone,
                                contentDescription = "Belum ada tugas",
                                tint = sem.mutedText,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Belum ada tugas",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tekan tombol \"+ Tugas\" di kanan bawah untuk mencatat tugas atau deadline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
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
                                isProcessing = uiState.isProcessingTransaction,
                                onToggleStatus = { onToggleStatus(item.id) },
                                onEdit = { editingReminder = item },
                                onDelete = { deletingReminder = item },
                                onRecordPayment = {}
                            )
                        }
                    }
                }

                // Selesai (bisa dilipat)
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
                                isProcessing = uiState.isProcessingTransaction,
                                onToggleStatus = { onToggleStatus(item.id) },
                                onEdit = { editingReminder = item },
                                onDelete = { deletingReminder = item },
                                onRecordPayment = {}
                            )
                        }
                    }
                }
            }

            // Ruang kosong agar FAB tidak menimpa kartu terakhir
            item(key = "tasks_bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        val fabBottomOffset = if (LocalFloatingNavBottomPadding.current > 24.dp) {
            FloatingBottomNavTotalHeight + 16.dp
        } else {
            16.dp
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
                    text = "Tugas",
                    style = MaterialTheme.typography.labelLarge
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomOffset)
                .testTag("add_task_fab")
        )
    }
}

@Composable
internal fun GroupSectionHeader(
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
internal fun ReminderItemCard(
    item: ReminderItem,
    isOverdue: Boolean,
    isProcessing: Boolean = false,
    onToggleStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRecordPayment: () -> Unit,
    onShareWhatsApp: (() -> Unit)? = null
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
                enabled = !isProcessing,
                onCheckedChange = {
                    if (!isProcessing) onToggleStatus()
                },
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
                    val progressRatio = if (item.nominalTotal > 0L) {
                        (item.totalTerbayar.toFloat() / item.nominalTotal.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val percentPaid = (progressRatio * 100f).toInt().coerceIn(0, 100)
                    val sisaColor = when {
                        item.sisa == 0L -> sem.success
                        item.jenis == ReminderType.HUTANG_SAYA -> sem.danger
                        else -> sem.success
                    }
                    val progressColor = when {
                        item.sisa == 0L -> sem.success
                        item.jenis == ReminderType.HUTANG_SAYA -> sem.danger
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, sem.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.namaOrang.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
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
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                SmallBadge(
                                    text = if (item.sisa == 0L) "Lunas 100%" else "$percentPaid% lunas",
                                    bg = if (item.sisa == 0L) sem.successBadge else MaterialTheme.colorScheme.surfaceVariant,
                                    fg = if (item.sisa == 0L) sem.onSuccessContainer else sem.mutedText
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            AnimatedBudgetProgressBar(
                                progress = progressRatio,
                                color = progressColor,
                                height = 7.dp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Total: ${AllocationEngine.formatRupiah(item.nominalTotal)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                                AnimatedMoneyText(
                                    amount = item.sisa,
                                    color = sisaColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    formatter = { "Sisa: ${AllocationEngine.formatRupiah(it)}" }
                                )
                            }
                            if (item.riwayatPembayaran.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${item.riwayatPembayaran.size}x pembayaran (${AllocationEngine.formatRupiah(item.totalTerbayar)}) • ${if (showPayments) "Sembunyikan" else "Lihat rincian"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { showPayments = !showPayments }
                                        .padding(vertical = 2.dp)
                                        .testTag("toggle_payment_history_${item.id}")
                                )
                                AnimatedVisibility(visible = showPayments) {
                                    Column(
                                        modifier = Modifier.padding(top = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        item.riwayatPembayaran.forEach { pay ->
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(
                                                            text = AllocationEngine.formatIndonesianDate(pay.dateIso),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = sem.mutedText
                                                        )
                                                        if (pay.sourceLabel.isNotBlank()) {
                                                            SmallBadge(
                                                                text = pay.sourceLabel,
                                                                bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                                                fg = MaterialTheme.colorScheme.onPrimaryContainer
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = AllocationEngine.formatRupiah(pay.amount),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = JetBrainsMono,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                if (pay.note.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "Catatan: ${pay.note}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = sem.mutedText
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
                    Text("Catat Pembayaran", style = MaterialTheme.typography.labelLarge)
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
            if (onShareWhatsApp != null) {
                OutlinedButton(
                    onClick = onShareWhatsApp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("share_wa_reminder_${item.id}"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("WA", style = MaterialTheme.typography.labelLarge)
                }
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
internal fun ReminderFormDialog(
    editing: ReminderItem?,
    allowedTypes: List<ReminderType>,
    defaultType: ReminderType,
    positions: List<BudgetPosition> = emptyList(),
    bufferBalance: Long = 0L,
    jajanBalance: Long = 0L,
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
    ) -> String? = { _, _, _, _, _, _, _, _, _, _ -> null },
    onSaveWithCash: ((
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
    ) -> String?)? = null
) {
    val safeDefaultType = if (defaultType in allowedTypes) defaultType else allowedTypes.first()
    var stepSelectType by remember(editing?.id) {
        mutableStateOf(editing == null && allowedTypes.size > 1)
    }
    var selectedType by remember(editing?.id) {
        mutableStateOf(editing?.jenis ?: safeDefaultType)
    }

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
    var initialCashMode by remember(editing?.id) { mutableStateOf(DebtInitialCashMode.RECORD_ONLY) }
    var initialCashTargetId by remember(editing?.id) { mutableStateOf(AllocationEngine.BUFFER_POS_ID) }

    val initialFundSources = remember(positions, bufferBalance, jajanBalance) {
        buildList {
            add(DebtCashFundSource(AllocationEngine.BUFFER_POS_ID, "Dana Penyangga", bufferBalance, false))
            add(DebtCashFundSource(AllocationEngine.JAJAN_POS_ID, "Jajan", jajanBalance, false))
            positions.sortedBy { it.priority }.forEach { pos ->
                add(
                    DebtCashFundSource(
                        id = pos.id,
                        name = pos.name,
                        balance = pos.balance,
                        isObligation = AllocationEngine.isObligationPriorityPos(pos.id, pos.priority)
                    )
                )
            }
        }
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
                    stepSelectType -> "Pilih Jenis"
                    editing != null -> "Ubah ${selectedType.label}"
                    else -> "Tambah ${selectedType.label}"
                }
            )
        },
        text = {
            if (stepSelectType) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pilih jenis terlebih dahulu agar form & jadwal pengingat otomatis menyesuaikan:",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalSemanticColors.current.mutedText
                    )
                    allowedTypes.forEach { type ->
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
                                    initialCashMode = DebtInitialCashMode.RECORD_ONLY
                                    errorMsg = null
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
                    if (editing == null && allowedTypes.size > 1) {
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
                        if (editing == null && onSaveWithCash != null) {
                            val semDialog = LocalSemanticColors.current
                            val parsedNominal = nominalStr.toLongOrNull() ?: 0L
                            val adjustMode = if (selectedType == ReminderType.HUTANG_SAYA) {
                                DebtInitialCashMode.DEPOSIT_BALANCE
                            } else {
                                DebtInitialCashMode.DEDUCT_BALANCE
                            }
                            val selectedInitSrc = initialFundSources.find { it.id == initialCashTargetId }
                                ?: initialFundSources.first()

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Pengaruh ke Saldo Sekarang",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = initialCashMode == DebtInitialCashMode.RECORD_ONLY,
                                        onClick = {
                                            initialCashMode = DebtInitialCashMode.RECORD_ONLY
                                            errorMsg = null
                                        },
                                        label = { Text("Hanya Catat") },
                                        modifier = Modifier.testTag("debt_init_cash_record_only")
                                    )
                                    FilterChip(
                                        selected = initialCashMode == adjustMode,
                                        onClick = {
                                            initialCashMode = adjustMode
                                            errorMsg = null
                                        },
                                        label = {
                                            Text(
                                                if (selectedType == ReminderType.HUTANG_SAYA) {
                                                    "Tambah ke Saldo"
                                                } else {
                                                    "Ambil dari Saldo"
                                                }
                                            )
                                        },
                                        modifier = Modifier.testTag("debt_init_cash_adjust")
                                    )
                                }

                                AnimatedVisibility(visible = initialCashMode == adjustMode) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            initialFundSources.forEach { src ->
                                                FilterChip(
                                                    selected = src.id == selectedInitSrc.id,
                                                    onClick = {
                                                        initialCashTargetId = src.id
                                                        errorMsg = null
                                                    },
                                                    label = {
                                                        Text("${src.name} (${AllocationEngine.formatRupiah(src.balance)})")
                                                    },
                                                    modifier = Modifier.testTag("debt_init_source_${src.id}")
                                                )
                                            }
                                        }
                                        val projected = if (selectedType == ReminderType.HUTANG_SAYA) {
                                            selectedInitSrc.balance + parsedNominal
                                        } else {
                                            selectedInitSrc.balance - parsedNominal
                                        }
                                        val isInsufficient = selectedType == ReminderType.PIUTANG &&
                                            parsedNominal > selectedInitSrc.balance
                                        Text(
                                            text = "Saldo ${selectedInitSrc.name}: ${AllocationEngine.formatRupiah(selectedInitSrc.balance)} → ${AllocationEngine.formatRupiah(projected)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                isInsufficient -> semDialog.danger
                                                selectedType == ReminderType.HUTANG_SAYA -> semDialog.success
                                                else -> semDialog.mutedText
                                            }
                                        )
                                        if (isInsufficient) {
                                            Text(
                                                text = "Saldo ${selectedInitSrc.name} tidak mencukupi untuk memberi piutang ini.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = semDialog.danger
                                            )
                                        }
                                    }
                                }
                            }
                        }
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
                        val cashOpt = if (editing == null &&
                            selectedType.isDebtOrReceivable &&
                            initialCashMode != DebtInitialCashMode.RECORD_ONLY
                        ) {
                            DebtInitialCashOption(
                                mode = initialCashMode,
                                targetPosId = initialCashTargetId
                            )
                        } else {
                            DebtInitialCashOption()
                        }
                        val err = if (onSaveWithCash != null) {
                            onSaveWithCash(
                                selectedType,
                                judul,
                                catatan,
                                tanggalIso,
                                jamHm,
                                prioritas,
                                pengulangan,
                                orderedOffsets,
                                namaOrang,
                                nominal,
                                cashOpt
                            )
                        } else {
                            onSave(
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
                        }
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

private data class DebtCashFundSource(
    val id: String,
    val name: String,
    val balance: Long,
    val isObligation: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InstallmentPaymentDialog(
    reminder: ReminderItem,
    positions: List<BudgetPosition>,
    bufferBalance: Long,
    jajanBalance: Long,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, dateIso: String, cashOption: DebtPaymentCashOption, paymentNote: String) -> Unit
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDebt = reminder.jenis == ReminderType.HUTANG_SAYA

    val sources = remember(positions, bufferBalance, jajanBalance) {
        buildList {
            add(
                DebtCashFundSource(
                    id = AllocationEngine.BUFFER_POS_ID,
                    name = "Dana Penyangga",
                    balance = bufferBalance,
                    isObligation = false
                )
            )
            add(
                DebtCashFundSource(
                    id = AllocationEngine.JAJAN_POS_ID,
                    name = "Jajan",
                    balance = jajanBalance,
                    isObligation = false
                )
            )
            positions.sortedBy { it.priority }.forEach { pos ->
                add(
                    DebtCashFundSource(
                        id = pos.id,
                        name = pos.name,
                        balance = pos.balance,
                        isObligation = AllocationEngine.isObligationPriorityPos(pos.id, pos.priority)
                    )
                )
            }
        }
    }

    val smartDebtDefault = remember(reminder.id, positions, bufferBalance, jajanBalance) {
        ReminderEngine.suggestDefaultDebtPaymentOption(
            reminder = reminder,
            positions = positions,
            bufferBalance = bufferBalance,
            jajanBalance = jajanBalance
        )
    }

    var amountStr by remember(reminder.id) { mutableStateOf(reminder.sisa.toString()) }
    var dateIso by remember(reminder.id) { mutableStateOf(AllocationEngine.todayIso()) }
    var paymentNote by remember(reminder.id) { mutableStateOf("") }
    var cashMode by remember(reminder.id) { mutableStateOf(smartDebtDefault.mode) }
    var selectedPosId by remember(reminder.id) {
        mutableStateOf(smartDebtDefault.targetPosId ?: AllocationEngine.BUFFER_POS_ID)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingConfirm by remember(reminder.id) {
        mutableStateOf<Triple<Long, String, DebtCashFundSource>?>(null)
    }
    var isSubmitting by remember(reminder.id) { mutableStateOf(false) }

    val parsedAmount = amountStr.toLongOrNull() ?: 0L
    val selectedSource = remember(sources, selectedPosId) {
        sources.find { it.id == selectedPosId } ?: sources.first()
    }
    val exceedsBalance = isDebt &&
        cashMode == DebtPaymentCashMode.DEDUCT_POS &&
        parsedAmount > 0L &&
        parsedAmount > selectedSource.balance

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

    pendingConfirm?.let { (amount, pickedDate, src) ->
        val srcExceeds = amount > src.balance
        val message = when {
            src.isObligation && srcExceeds ->
                "Pos ${src.name} adalah pos kewajiban dan nominal melebihi saldo (${AllocationEngine.formatRupiah(src.balance)}). Saldo pos akan menjadi ${AllocationEngine.formatRupiah(src.balance - amount)}. Yakin dipakai untuk pembayaran ini?"
            src.isObligation ->
                "Pos ini untuk kewajiban. Yakin dipakai untuk pengeluaran ini?"
            else ->
                "Nominal ${AllocationEngine.formatRupiah(amount)} melebihi saldo ${src.name} (${AllocationEngine.formatRupiah(src.balance)}). Saldo akan menjadi ${AllocationEngine.formatRupiah(src.balance - amount)}. Yakin tetap dipakai?"
        }

        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Konfirmasi sumber dana",
                    tint = sem.warning
                )
            },
            title = {
                Text(if (src.isObligation) "Konfirmasi Pemakaian Pos" else "Nominal Melebihi Saldo")
            },
            text = {
                Text(
                    text = message,
                    modifier = Modifier.testTag("debt_pos_confirm_message")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSubmitting) return@Button
                        isSubmitting = true
                        pendingConfirm = null
                        onConfirm(
                            amount,
                            pickedDate,
                            DebtPaymentCashOption(mode = DebtPaymentCashMode.DEDUCT_POS, targetPosId = src.id),
                            paymentNote.trim()
                        )
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.warning,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_debt_pos_button")
                ) {
                    Text("Ya, pakai")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirm = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_debt_pos_button")
                ) {
                    Text("Batal")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isDebt) "Catat Pembayaran Hutang" else "Catat Penerimaan Piutang",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(reminder.judul)
                            if (reminder.namaOrang.isNotBlank()) {
                                append(" • ${reminder.namaOrang}")
                            }
                            append(" — Sisa: ${AllocationEngine.formatRupiah(reminder.sisa)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }

            MoneyInput(
                valueDigits = amountStr,
                onValueDigitsChange = {
                    amountStr = it
                    errorMsg = null
                },
                label = "Nominal Pembayaran (Rp)",
                isLarge = true,
                isError = errorMsg != null,
                supportingText = errorMsg,
                modifier = Modifier.testTag("installment_amount_input")
            )

            if (reminder.sisa > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickOptions = listOf(
                        "25%" to ((reminder.sisa * 25L) / 100L).coerceAtLeast(1L) to "installment_quick_25",
                        "50%" to ((reminder.sisa * 50L) / 100L).coerceAtLeast(1L) to "installment_quick_50",
                        "Lunas" to reminder.sisa to "installment_quick_full"
                    )
                    quickOptions.forEach { (pair, tag) ->
                        val (label, quickNominal) = pair
                        FilterChip(
                            selected = parsedAmount == quickNominal,
                            onClick = {
                                amountStr = quickNominal.toString()
                                errorMsg = null
                            },
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = paymentNote,
                onValueChange = { paymentNote = it },
                label = { Text("Catatan cicilan (opsional)") },
                placeholder = { Text("Misal: Transfer BCA atau cicilan ke-2") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("installment_note_input")
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { showDatePicker = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("installment_date_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isDebt) {
                            "Tanggal bayar: ${AllocationEngine.formatFriendlyDate(dateIso)}"
                        } else {
                            "Tanggal terima: ${AllocationEngine.formatFriendlyDate(dateIso)}"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = "Pilih tanggal bayar",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

            if (isDebt) {
                Text(
                    text = "Sumber Dana Pembayaran",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentOptionCard(
                        selected = cashMode == DebtPaymentCashMode.DEDUCT_POS,
                        title = "Potong Saldo Pos / Penyangga / Jajan",
                        subtitle = "Saldo sumber dana otomatis berkurang dan masuk ke catatan Pengeluaran.",
                        onClick = { cashMode = DebtPaymentCashMode.DEDUCT_POS },
                        modifier = Modifier.testTag("debt_mode_deduct_pos")
                    )

                    if (cashMode == DebtPaymentCashMode.DEDUCT_POS) {
                        val quickPrimary = sources.filter {
                            it.id == AllocationEngine.BUFFER_POS_ID || it.id == AllocationEngine.JAJAN_POS_ID
                        }
                        val otherPositions = sources.filter {
                            it.id != AllocationEngine.BUFFER_POS_ID && it.id != AllocationEngine.JAJAN_POS_ID
                        }
                        Text(
                            text = "Prioritas Cepat: Dana Penyangga & Jajan",
                            style = MaterialTheme.typography.labelMedium,
                            color = sem.mutedText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickPrimary.forEach { src ->
                                val isSelected = src.id == selectedSource.id
                                Surface(
                                    onClick = { selectedPosId = src.id },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else sem.cardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .testTag("debt_source_chip_${src.id}")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = src.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = AllocationEngine.formatRupiah(src.balance),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMono,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else sem.mutedText
                                        )
                                    }
                                }
                            }
                        }

                        if (otherPositions.isNotEmpty()) {
                            Text(
                                text = "Atau dari Pos Anggaran",
                                style = MaterialTheme.typography.labelMedium,
                                color = sem.mutedText
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                otherPositions.forEach { src ->
                                    val isSelected = src.id == selectedSource.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedPosId = src.id },
                                        label = {
                                            Text(
                                                text = "${src.name} (${AllocationEngine.formatRupiah(src.balance)})",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("debt_source_chip_${src.id}")
                                    )
                                }
                            }
                        }

                        val projected = selectedSource.balance - parsedAmount
                        Text(
                            text = "Saldo ${selectedSource.name}: ${AllocationEngine.formatRupiah(selectedSource.balance)} → ${AllocationEngine.formatRupiah(projected)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (projected < 0L) sem.danger else sem.mutedText,
                            modifier = Modifier.testTag("debt_balance_preview")
                        )

                        if (exceedsBalance) {
                            AlertBanner(
                                tone = BannerTone.Warning,
                                modifier = Modifier.testTag("debt_overbalance_warning")
                            ) {
                                Text(
                                    text = "Nominal melebihi saldo ${selectedSource.name} (${AllocationEngine.formatRupiah(selectedSource.balance)}). Saldo akan menjadi ${AllocationEngine.formatRupiah(projected)}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    PaymentOptionCard(
                        selected = cashMode == DebtPaymentCashMode.RECORD_ONLY,
                        title = "Hanya catat cicilan",
                        subtitle = "Mengurangi sisa hutang tanpa memotong saldo pos atau mencatat pengeluaran.",
                        onClick = { cashMode = DebtPaymentCashMode.RECORD_ONLY },
                        modifier = Modifier.testTag("debt_mode_record_only")
                    )
                }
            } else {
                Text(
                    text = "Tujuan Uang Masuk",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentOptionCard(
                        selected = cashMode == DebtPaymentCashMode.ALLOCATE_INCOME,
                        title = "Bagi seperti pendapatan harian",
                        subtitle = "Otomatis masuk hitungan tanggal ini dan dibagi ke pos prioritas, kekurangan, Penyangga & Jajan.",
                        onClick = { cashMode = DebtPaymentCashMode.ALLOCATE_INCOME },
                        modifier = Modifier.testTag("receivable_mode_allocate_income")
                    )

                    PaymentOptionCard(
                        selected = cashMode == DebtPaymentCashMode.DEPOSIT_POS,
                        title = "Simpan langsung ke Pos / Penyangga",
                        subtitle = "Tambahkan ke saldo target yang dipilih tanpa memengaruhi target harian.",
                        onClick = { cashMode = DebtPaymentCashMode.DEPOSIT_POS },
                        modifier = Modifier.testTag("receivable_mode_deposit_pos")
                    )

                    if (cashMode == DebtPaymentCashMode.DEPOSIT_POS) {
                        val quickPrimary = sources.filter {
                            it.id == AllocationEngine.BUFFER_POS_ID || it.id == AllocationEngine.JAJAN_POS_ID
                        }
                        val otherPositions = sources.filter {
                            it.id != AllocationEngine.BUFFER_POS_ID && it.id != AllocationEngine.JAJAN_POS_ID
                        }
                        Text(
                            text = "Prioritas Cepat: Dana Penyangga & Jajan",
                            style = MaterialTheme.typography.labelMedium,
                            color = sem.mutedText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickPrimary.forEach { src ->
                                val isSelected = src.id == selectedSource.id
                                Surface(
                                    onClick = { selectedPosId = src.id },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else sem.cardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .testTag("receivable_target_chip_${src.id}")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = src.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = AllocationEngine.formatRupiah(src.balance),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMono,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else sem.mutedText
                                        )
                                    }
                                }
                            }
                        }

                        if (otherPositions.isNotEmpty()) {
                            Text(
                                text = "Atau Masuk ke Pos Anggaran",
                                style = MaterialTheme.typography.labelMedium,
                                color = sem.mutedText
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                otherPositions.forEach { src ->
                                    val isSelected = src.id == selectedSource.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedPosId = src.id },
                                        label = {
                                            Text(
                                                text = "${src.name} (${AllocationEngine.formatRupiah(src.balance)})",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("receivable_target_chip_${src.id}")
                                    )
                                }
                            }
                        }

                        val projected = selectedSource.balance + parsedAmount
                        Text(
                            text = "Saldo ${selectedSource.name}: ${AllocationEngine.formatRupiah(selectedSource.balance)} → ${AllocationEngine.formatRupiah(projected)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = sem.success,
                            modifier = Modifier.testTag("receivable_balance_preview")
                        )
                    }

                    PaymentOptionCard(
                        selected = cashMode == DebtPaymentCashMode.RECORD_ONLY,
                        title = "Hanya catat cicilan",
                        subtitle = "Mengurangi sisa piutang tanpa mengubah saldo pos atau catatan pendapatan.",
                        onClick = { cashMode = DebtPaymentCashMode.RECORD_ONLY },
                        modifier = Modifier.testTag("receivable_mode_record_only")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    val amount = amountStr.toLongOrNull()
                    if (amount == null || amount <= 0L) {
                        errorMsg = "Masukkan nominal pembayaran yang valid."
                    } else if (isDebt && cashMode == DebtPaymentCashMode.DEDUCT_POS) {
                        val src = selectedSource
                        if (src.isObligation || amount > src.balance) {
                            pendingConfirm = Triple(amount, dateIso, src)
                        } else {
                            isSubmitting = true
                            onConfirm(
                                amount,
                                dateIso,
                                DebtPaymentCashOption(mode = DebtPaymentCashMode.DEDUCT_POS, targetPosId = src.id),
                                paymentNote.trim()
                            )
                        }
                    } else if (!isDebt && cashMode == DebtPaymentCashMode.DEPOSIT_POS) {
                        isSubmitting = true
                        onConfirm(
                            amount,
                            dateIso,
                            DebtPaymentCashOption(mode = DebtPaymentCashMode.DEPOSIT_POS, targetPosId = selectedSource.id),
                            paymentNote.trim()
                        )
                    } else {
                        isSubmitting = true
                        onConfirm(
                            amount,
                            dateIso,
                            DebtPaymentCashOption(mode = cashMode, targetPosId = null),
                            paymentNote.trim()
                        )
                    }
                },
                enabled = !isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("confirm_installment_button")
            ) {
                Text("Simpan Pembayaran", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun PaymentOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else sem.cardBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else sem.mutedText,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
        }
    }
}

