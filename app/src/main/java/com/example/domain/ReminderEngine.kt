package com.example.domain

import com.example.domain.model.DebtGroup
import com.example.domain.model.DebtPersonSummary
import com.example.domain.model.FiredReminderAlert
import com.example.domain.model.PaymentRecord
import com.example.domain.model.ReminderGroup
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

object ReminderEngine {

    fun parseDueDateTimeMillis(dateIso: String, timeHm: String): Long? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                isLenient = false
            }
            sdf.parse("$dateIso $timeHm")?.time
        } catch (_: Exception) {
            null
        }
    }

    fun isValidTimeHm(timeHm: String): Boolean {
        val parts = timeHm.split(":")
        if (parts.size != 2) return false
        val h = parts[0].toIntOrNull() ?: return false
        val m = parts[1].toIntOrNull() ?: return false
        return h in 0..23 && m in 0..59
    }

    fun currentTimeHm(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        return sdf.format(Date(nowMillis))
    }

    fun dateIsoFromMillis(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun computeNextDueDateIso(currentDateIso: String, recurrence: ReminderRecurrence): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(currentDateIso) ?: return currentDateIso
            val cal = Calendar.getInstance()
            cal.time = date
            when (recurrence) {
                ReminderRecurrence.SEKALI -> {}
                ReminderRecurrence.HARIAN -> cal.add(Calendar.DAY_OF_MONTH, 1)
                ReminderRecurrence.MINGGUAN -> cal.add(Calendar.DAY_OF_MONTH, 7)
                ReminderRecurrence.BULANAN -> cal.add(Calendar.MONTH, 1)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            currentDateIso
        }
    }

    fun createNextRecurringReminder(
        completed: ReminderItem,
        newId: String = "rem-${UUID.randomUUID()}"
    ): ReminderItem? {
        if (completed.pengulangan == ReminderRecurrence.SEKALI) return null
        val nextDate = computeNextDueDateIso(completed.tanggalJatuhTempo, completed.pengulangan)
        return completed.copy(
            id = newId,
            tanggalJatuhTempo = nextDate,
            status = ReminderStatus.BELUM,
            riwayatPembayaran = emptyList(),
            createdAtMillis = System.currentTimeMillis()
        )
    }

    fun applyInstallmentPayment(
        reminder: ReminderItem,
        paymentAmount: Long,
        paymentDateIso: String,
        paymentId: String = "pay-${UUID.randomUUID()}",
        note: String = "",
        sourceLabel: String = ""
    ): ReminderItem {
        val cleanAmount = paymentAmount.coerceAtLeast(0L)
        if (cleanAmount <= 0L) return reminder
        val newHistory = reminder.riwayatPembayaran + PaymentRecord(
            id = paymentId,
            dateIso = paymentDateIso,
            amount = cleanAmount,
            note = note.trim(),
            sourceLabel = sourceLabel.trim()
        )
        val updated = reminder.copy(riwayatPembayaran = newHistory)
        return if (updated.sisa <= 0L) {
            updated.copy(status = ReminderStatus.SELESAI)
        } else {
            updated
        }
    }

    /**
     * Menyarankan opsi integrasi kas bawaan saat membuka dialog pembayaran hutang/piutang:
     * - Piutang: default "Bagi seperti pendapatan harian".
     * - Hutang Saya: cari sumber dana aman (Penyangga -> Jajan -> Pos non-kewajiban -> Pos kewajiban)
     *   yang cukup menutup sisa tagihan, atau minimal bersaldo > 0; jika semua kosong, pilih Hanya Catat Cicilan.
     */
    fun suggestDefaultDebtPaymentOption(
        reminder: ReminderItem,
        positions: List<com.example.domain.model.BudgetPosition>,
        bufferBalance: Long,
        jajanBalance: Long
    ): com.example.domain.model.DebtPaymentCashOption {
        if (reminder.jenis == ReminderType.PIUTANG) {
            return com.example.domain.model.DebtPaymentCashOption(
                mode = com.example.domain.model.DebtPaymentCashMode.ALLOCATE_INCOME,
                targetPosId = null
            )
        }
        val sortedPos = positions.sortedBy { it.priority }
        val nonObligationPos = sortedPos.filter { !AllocationEngine.isObligationPriorityPos(it.id, it.priority) }
        val obligationPos = sortedPos.filter { AllocationEngine.isObligationPriorityPos(it.id, it.priority) }

        val candidates = buildList {
            add(AllocationEngine.BUFFER_POS_ID to bufferBalance)
            add(AllocationEngine.JAJAN_POS_ID to jajanBalance)
            nonObligationPos.forEach { add(it.id to it.balance) }
            obligationPos.forEach { add(it.id to it.balance) }
        }

        val enough = if (reminder.sisa > 0L) {
            candidates.firstOrNull { it.second >= reminder.sisa }
        } else {
            null
        }
        val anyPositive = candidates.firstOrNull { it.second > 0L }
        val picked = enough ?: anyPositive
        return if (picked != null) {
            com.example.domain.model.DebtPaymentCashOption(
                mode = com.example.domain.model.DebtPaymentCashMode.DEDUCT_POS,
                targetPosId = picked.first
            )
        } else {
            com.example.domain.model.DebtPaymentCashOption(
                mode = com.example.domain.model.DebtPaymentCashMode.RECORD_ONLY,
                targetPosId = AllocationEngine.BUFFER_POS_ID
            )
        }
    }

    fun groupReminders(
        reminders: List<ReminderItem>,
        filterType: ReminderType?,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<ReminderGroup, List<ReminderItem>> {
        val filtered = if (filterType == null) {
            reminders
        } else {
            reminders.filter { it.jenis == filterType }
        }

        val sorted = filtered.sortedWith(
            compareBy<ReminderItem>(
                { parseDueDateTimeMillis(it.tanggalJatuhTempo, it.jam) ?: Long.MAX_VALUE },
                { -it.prioritas.ordinal }
            )
        )

        val grouped = linkedMapOf<ReminderGroup, MutableList<ReminderItem>>()
        ReminderGroup.entries.forEach { grouped[it] = mutableListOf() }

        for (item in sorted) {
            val group = classifyItemGroup(item, nowMillis)
            grouped[group]?.add(item)
        }
        return grouped
    }

    fun classifyItemGroup(
        item: ReminderItem,
        nowMillis: Long = System.currentTimeMillis()
    ): ReminderGroup {
        if (item.status == ReminderStatus.SELESAI) return ReminderGroup.SELESAI

        val dueMillis = parseDueDateTimeMillis(item.tanggalJatuhTempo, item.jam)
        if (dueMillis != null && dueMillis < nowMillis) {
            return ReminderGroup.TERLAMBAT
        }

        val todayIso = dateIsoFromMillis(nowMillis)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val tomorrowIso = dateIsoFromMillis(cal.timeInMillis)

        cal.timeInMillis = nowMillis
        cal.add(Calendar.DAY_OF_MONTH, 7)
        val weekEndIso = dateIsoFromMillis(cal.timeInMillis)

        return when {
            item.tanggalJatuhTempo < todayIso -> ReminderGroup.TERLAMBAT
            item.tanggalJatuhTempo == todayIso -> ReminderGroup.HARI_INI
            item.tanggalJatuhTempo == tomorrowIso -> ReminderGroup.BESOK
            item.tanggalJatuhTempo <= weekEndIso -> ReminderGroup.MINGGU_INI
            else -> ReminderGroup.MENDATANG
        }
    }

    fun getNearestUpcoming(
        reminders: List<ReminderItem>,
        limit: Int = 3
    ): List<ReminderItem> {
        return reminders
            .filter { it.status == ReminderStatus.BELUM }
            .sortedBy { parseDueDateTimeMillis(it.tanggalJatuhTempo, it.jam) ?: Long.MAX_VALUE }
            .take(limit)
    }

    fun totalHutangSaya(reminders: List<ReminderItem>): Long =
        reminders
            .filter { it.jenis == ReminderType.HUTANG_SAYA && it.status == ReminderStatus.BELUM }
            .sumOf { it.sisa }

    fun totalPiutang(reminders: List<ReminderItem>): Long =
        reminders
            .filter { it.jenis == ReminderType.PIUTANG && it.status == ReminderStatus.BELUM }
            .sumOf { it.sisa }

    fun countUrgentReminders(
        reminders: List<ReminderItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        return reminders.count { item ->
            if (item.status != ReminderStatus.BELUM) return@count false
            val group = classifyItemGroup(item, nowMillis)
            group == ReminderGroup.TERLAMBAT || group == ReminderGroup.HARI_INI
        }
    }

    fun filterTasksAndDeadlines(reminders: List<ReminderItem>): List<ReminderItem> =
        reminders.filter { !it.jenis.isDebtOrReceivable }

    fun filterDebtsAndReceivables(reminders: List<ReminderItem>): List<ReminderItem> =
        reminders.filter { it.jenis.isDebtOrReceivable }

    fun countUrgentTasks(
        reminders: List<ReminderItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int = countUrgentReminders(filterTasksAndDeadlines(reminders), nowMillis)

    fun countUrgentDebtsAndReceivables(
        reminders: List<ReminderItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int = countUrgentReminders(filterDebtsAndReceivables(reminders), nowMillis)

    fun groupTasks(
        reminders: List<ReminderItem>,
        filterType: ReminderType?,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<ReminderGroup, List<ReminderItem>> {
        val taskItems = filterTasksAndDeadlines(reminders)
        val safeFilter = filterType?.takeIf { !it.isDebtOrReceivable }
        return groupReminders(taskItems, safeFilter, nowMillis)
    }

    fun extractPersonSummaries(
        reminders: List<ReminderItem>,
        type: ReminderType
    ): List<DebtPersonSummary> {
        val typed = reminders.filter { it.jenis == type && it.namaOrang.trim().isNotEmpty() }
        if (typed.isEmpty()) return emptyList()
        return typed
            .groupBy { it.namaOrang.trim().lowercase(Locale.getDefault()) }
            .values
            .map { group ->
                val displayName = group.first().namaOrang.trim()
                val activeItems = group.filter { it.status == ReminderStatus.BELUM && it.sisa > 0L }
                DebtPersonSummary(
                    personName = displayName,
                    itemCount = group.size,
                    activeCount = activeItems.size,
                    remainingTotal = activeItems.sumOf { it.sisa }
                )
            }
            .sortedWith(
                compareByDescending<DebtPersonSummary> { it.remainingTotal }
                    .thenByDescending { it.activeCount }
                    .thenBy { it.personName.lowercase(Locale.getDefault()) }
            )
    }

    fun extractNetPersonSummaries(
        reminders: List<ReminderItem>
    ): List<com.example.domain.model.PersonNetDebtSummary> {
        val activeDebtItems = reminders.filter {
            it.jenis.isDebtOrReceivable &&
                it.status == ReminderStatus.BELUM &&
                it.sisa > 0L &&
                it.namaOrang.trim().isNotEmpty()
        }
        if (activeDebtItems.isEmpty()) return emptyList()

        return activeDebtItems
            .groupBy { it.namaOrang.trim().lowercase(Locale.getDefault()) }
            .values
            .map { group ->
                val displayName = group.first().namaOrang.trim()
                val receivables = group.filter { it.jenis == ReminderType.PIUTANG }
                val debts = group.filter { it.jenis == ReminderType.HUTANG_SAYA }
                val nearestDue = group
                    .mapNotNull { it.tanggalJatuhTempo.takeIf(String::isNotBlank) }
                    .minOrNull()
                com.example.domain.model.PersonNetDebtSummary(
                    personName = displayName,
                    totalReceivableRemaining = receivables.sumOf { it.sisa },
                    totalDebtRemaining = debts.sumOf { it.sisa },
                    activeReceivableCount = receivables.size,
                    activeDebtCount = debts.size,
                    nearestDueDateIso = nearestDue
                )
            }
            .sortedWith(
                compareByDescending<com.example.domain.model.PersonNetDebtSummary> {
                    kotlin.math.abs(it.netReceivableAmount)
                }.thenBy { it.personName.lowercase(Locale.getDefault()) }
            )
    }

    fun normalizeWhatsAppPhoneNumber(rawPhone: String): String? {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.length < 8) return null
        return when {
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
    }

    fun buildWhatsAppDebtMessage(item: ReminderItem): String {
        val name = item.namaOrang.trim().ifEmpty { "Kak" }
        val totalFmt = AllocationEngine.formatRupiah(item.nominalTotal)
        val paidFmt = AllocationEngine.formatRupiah(item.totalTerbayar)
        val remainingFmt = AllocationEngine.formatRupiah(item.sisa)
        val dueFmt = AllocationEngine.formatIndonesianDate(item.tanggalJatuhTempo)

        return buildString {
            if (item.jenis == ReminderType.PIUTANG) {
                append("Halo $name, sekadar mengingatkan catatan piutang *${item.judul}*.\n")
                append("• Total awal: $totalFmt\n")
                if (item.totalTerbayar > 0L) {
                    append("• Sudah dibayar: $paidFmt\n")
                }
                append("• Sisa tagihan: *$remainingFmt*\n")
                append("• Jatuh tempo: $dueFmt\n\n")
                append("Jika sudah transfer atau siap melunasi, kabari ya. Terima kasih 🙏")
            } else {
                append("Halo $name, konfirmasi catatan hutang saya untuk *${item.judul}*.\n")
                append("• Total awal: $totalFmt\n")
                if (item.totalTerbayar > 0L) {
                    append("• Sudah dicicil: $paidFmt\n")
                }
                append("• Sisa yang perlu saya bayar: *$remainingFmt*\n")
                append("• Jatuh tempo: $dueFmt\n\n")
                append("Terima kasih atas pengertiannya 🙏")
            }
        }
    }

    fun buildPersonNetWhatsAppMessage(summary: com.example.domain.model.PersonNetDebtSummary): String {
        val receivableFmt = AllocationEngine.formatRupiah(summary.totalReceivableRemaining)
        val debtFmt = AllocationEngine.formatRupiah(summary.totalDebtRemaining)
        val netAbsFmt = AllocationEngine.formatRupiah(kotlin.math.abs(summary.netReceivableAmount))
        return buildString {
            append("Halo ${summary.personName}, berikut rekap catatan hutang-piutang kita:\n")
            if (summary.totalReceivableRemaining > 0L) {
                append("• Piutang ke ${summary.personName}: $receivableFmt\n")
            }
            if (summary.totalDebtRemaining > 0L) {
                append("• Hutang saya ke ${summary.personName}: $debtFmt\n")
            }
            when {
                summary.netReceivableAmount > 0L -> {
                    append("• Sisa tagihan bersih ke saya: *$netAbsFmt*\n")
                    summary.nearestDueDateIso?.let {
                        append("• Jatuh tempo terdekat: ${AllocationEngine.formatIndonesianDate(it)}\n")
                    }
                    append("\nMohon kabari jika sudah ada pembayaran ya. Terima kasih 🙏")
                }
                summary.netReceivableAmount < 0L -> {
                    append("• Sisa hutang bersih saya: *$netAbsFmt*\n")
                    append("\nSegera saya selesaikan sesuai jadwal. Terima kasih 🙏")
                }
                else -> {
                    append("• Posisi bersih saat ini sudah *Imbang (Rp 0)*.\n")
                }
            }
        }
    }

    fun groupDebtsAndReceivables(
        reminders: List<ReminderItem>,
        type: ReminderType,
        nowMillis: Long = System.currentTimeMillis(),
        searchQuery: String = "",
        selectedPersonName: String? = null
    ): Map<DebtGroup, List<ReminderItem>> {
        val cleanQuery = searchQuery.trim()
        val cleanPerson = selectedPersonName?.trim()?.takeIf { it.isNotEmpty() }
        val sorted = reminders
            .filter { item ->
                if (item.jenis != type) return@filter false
                val matchPerson = cleanPerson == null ||
                    item.namaOrang.trim().equals(cleanPerson, ignoreCase = true)
                if (!matchPerson) return@filter false
                if (cleanQuery.isEmpty()) return@filter true
                item.namaOrang.contains(cleanQuery, ignoreCase = true) ||
                    item.judul.contains(cleanQuery, ignoreCase = true) ||
                    item.catatan.contains(cleanQuery, ignoreCase = true)
            }
            .sortedWith(
                compareBy<ReminderItem>(
                    { parseDueDateTimeMillis(it.tanggalJatuhTempo, it.jam) ?: Long.MAX_VALUE },
                    { -it.prioritas.ordinal }
                )
            )
        val grouped = linkedMapOf<DebtGroup, MutableList<ReminderItem>>()
        DebtGroup.entries.forEach { grouped[it] = mutableListOf() }

        for (item in sorted) {
            val debtGroup = when (classifyItemGroup(item, nowMillis)) {
                ReminderGroup.TERLAMBAT -> DebtGroup.TERLAMBAT
                ReminderGroup.SELESAI -> DebtGroup.LUNAS
                else -> DebtGroup.MENDATANG
            }
            grouped[debtGroup]?.add(item)
        }
        return grouped
    }

    /**
     * Evaluates which reminder offsets fall in the window (windowStartMillis, windowEndMillis].
     * Used both for missed-while-closed checks on startup and periodic 30-second checks while open.
     */
    fun findTriggeredAlerts(
        reminders: List<ReminderItem>,
        windowStartMillis: Long,
        windowEndMillis: Long,
        alreadyFiredKeys: Set<String> = emptySet()
    ): List<FiredReminderAlert> {
        if (windowEndMillis <= windowStartMillis) return emptyList()
        val alerts = mutableListOf<FiredReminderAlert>()

        for (item in reminders) {
            if (item.status != ReminderStatus.BELUM) continue
            val dueMillis = parseDueDateTimeMillis(item.tanggalJatuhTempo, item.jam) ?: continue
            val offsets = item.daftarPengingat.ifEmpty { listOf(ReminderOffset.PADA_WAKTUNYA) }

            for (offset in offsets) {
                val triggerMillis = dueMillis - offset.offsetMillis
                val triggerKey = "${item.id}|${item.tanggalJatuhTempo}|${item.jam}|${offset.key}"
                if (triggerMillis > windowStartMillis &&
                    triggerMillis <= windowEndMillis &&
                    triggerKey !in alreadyFiredKeys
                ) {
                    alerts.add(
                        FiredReminderAlert(
                            triggerKey = triggerKey,
                            reminder = item,
                            offset = offset,
                            triggerMillis = triggerMillis
                        )
                    )
                }
            }
        }
        return alerts.sortedBy { it.triggerMillis }
    }

    fun reminderOffsetsToJson(offsets: List<ReminderOffset>): String {
        val arr = JSONArray()
        offsets.forEach { arr.put(it.key) }
        return arr.toString()
    }

    fun reminderOffsetsFromJson(jsonStr: String): List<ReminderOffset> {
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<ReminderOffset>()
            for (i in 0 until arr.length()) {
                ReminderOffset.fromKey(arr.optString(i))?.let { list.add(it) }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun paymentsToJson(payments: List<PaymentRecord>): String {
        val arr = JSONArray()
        for (p in payments) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("date", p.dateIso)
            obj.put("amount", p.amount)
            if (p.note.isNotBlank()) obj.put("note", p.note)
            if (p.sourceLabel.isNotBlank()) obj.put("sourceLabel", p.sourceLabel)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun paymentsFromJson(jsonStr: String): List<PaymentRecord> {
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<PaymentRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    PaymentRecord(
                        id = obj.optString("id", "").ifBlank { "pay-$i" },
                        dateIso = obj.optString("date", ""),
                        amount = obj.optLong("amount", 0L).coerceAtLeast(0L),
                        note = obj.optString("note", obj.optString("catatan", "")).trim(),
                        sourceLabel = obj.optString("sourceLabel", obj.optString("sumber", "")).trim()
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun reminderToJsonObject(item: ReminderItem): JSONObject {
        val obj = JSONObject()
        obj.put("id", item.id)
        obj.put("jenis", item.jenis.key)
        obj.put("judul", item.judul)
        obj.put("catatan", item.catatan)
        obj.put("tanggal_jatuh_tempo", item.tanggalJatuhTempo)
        obj.put("jam", item.jam)
        obj.put("prioritas", item.prioritas.key)
        obj.put("status", item.status.key)
        obj.put("pengulangan", item.pengulangan.key)

        val offsetArr = JSONArray()
        item.daftarPengingat.forEach { offsetArr.put(it.key) }
        obj.put("daftar_pengingat", offsetArr)

        obj.put("nama_orang", item.namaOrang)
        obj.put("nominal_total", item.nominalTotal)

        val payArr = JSONArray()
        item.riwayatPembayaran.forEach { p ->
            val pObj = JSONObject()
            pObj.put("id", p.id)
            pObj.put("tanggal", p.dateIso)
            pObj.put("nominal", p.amount)
            if (p.note.isNotBlank()) pObj.put("catatan", p.note)
            if (p.sourceLabel.isNotBlank()) pObj.put("sumber", p.sourceLabel)
            payArr.put(pObj)
        }
        obj.put("riwayat_pembayaran", payArr)
        obj.put("createdAtMillis", item.createdAtMillis)
        return obj
    }

    fun reminderFromJsonObject(obj: JSONObject): ReminderItem {
        val jenis = ReminderType.fromKey(obj.optString("jenis", "tugas"))
        val offsetsArr = obj.optJSONArray("daftar_pengingat")
        val offsets = if (offsetsArr != null) {
            val list = mutableListOf<ReminderOffset>()
            for (i in 0 until offsetsArr.length()) {
                ReminderOffset.fromKey(offsetsArr.optString(i))?.let { list.add(it) }
            }
            list.ifEmpty { ReminderOffset.defaultForType(jenis) }
        } else {
            ReminderOffset.defaultForType(jenis)
        }

        val payArr = obj.optJSONArray("riwayat_pembayaran")
        val payments = mutableListOf<PaymentRecord>()
        if (payArr != null) {
            for (i in 0 until payArr.length()) {
                val pObj = payArr.optJSONObject(i) ?: continue
                val amount = pObj.optLong("nominal", pObj.optLong("amount", 0L)).coerceAtLeast(0L)
                payments.add(
                    PaymentRecord(
                        id = pObj.optString("id", "").ifBlank { "pay-$i" },
                        dateIso = pObj.optString("tanggal", pObj.optString("date", "")),
                        amount = amount,
                        note = pObj.optString("catatan", pObj.optString("note", "")).trim(),
                        sourceLabel = pObj.optString("sumber", pObj.optString("sourceLabel", "")).trim()
                    )
                )
            }
        }

        val rawDate = obj.optString("tanggal_jatuh_tempo", "").trim()
        val safeDate = if (Regex("""\d{4}-\d{2}-\d{2}""").matches(rawDate) &&
            parseDueDateTimeMillis(rawDate, "09:00") != null
        ) {
            rawDate
        } else {
            AllocationEngine.todayIso()
        }
        val rawTime = obj.optString("jam", "").trim()
        val safeTime = if (isValidTimeHm(rawTime)) rawTime else "09:00"

        return ReminderItem(
            id = obj.optString("id", "").ifBlank { "rem-${System.currentTimeMillis()}" },
            jenis = jenis,
            judul = obj.optString("judul", "").trim(),
            catatan = obj.optString("catatan", ""),
            tanggalJatuhTempo = safeDate,
            jam = safeTime,
            prioritas = ReminderPriority.fromKey(obj.optString("prioritas", "sedang")),
            status = ReminderStatus.fromKey(obj.optString("status", "belum")),
            pengulangan = ReminderRecurrence.fromKey(obj.optString("pengulangan", "sekali")),
            daftarPengingat = offsets,
            namaOrang = obj.optString("nama_orang", ""),
            nominalTotal = obj.optLong("nominal_total", 0L).coerceAtLeast(0L),
            riwayatPembayaran = payments,
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()).coerceAtLeast(0L)
        )
    }

    fun fromStorage(
        id: String,
        jenisKey: String,
        judul: String,
        catatan: String,
        tanggalJatuhTempo: String,
        jam: String,
        prioritasKey: String,
        statusKey: String,
        pengulanganKey: String,
        daftarPengingatJson: String,
        namaOrang: String,
        nominalTotal: Long,
        riwayatPembayaranJson: String,
        createdAtMillis: Long
    ): ReminderItem {
        val type = ReminderType.fromKey(jenisKey)
        return ReminderItem(
            id = id,
            jenis = type,
            judul = judul,
            catatan = catatan,
            tanggalJatuhTempo = tanggalJatuhTempo,
            jam = jam,
            prioritas = ReminderPriority.fromKey(prioritasKey),
            status = ReminderStatus.fromKey(statusKey),
            pengulangan = ReminderRecurrence.fromKey(pengulanganKey),
            daftarPengingat = reminderOffsetsFromJson(daftarPengingatJson),
            namaOrang = namaOrang,
            nominalTotal = nominalTotal,
            riwayatPembayaran = paymentsFromJson(riwayatPembayaranJson),
            createdAtMillis = createdAtMillis
        )
    }
}
