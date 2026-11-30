package com.example.domain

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
        paymentId: String = "pay-${UUID.randomUUID()}"
    ): ReminderItem {
        val cleanAmount = paymentAmount.coerceAtLeast(0L)
        if (cleanAmount <= 0L) return reminder
        val newHistory = reminder.riwayatPembayaran + PaymentRecord(
            id = paymentId,
            dateIso = paymentDateIso,
            amount = cleanAmount
        )
        val updated = reminder.copy(riwayatPembayaran = newHistory)
        return if (updated.sisa <= 0L) {
            updated.copy(status = ReminderStatus.SELESAI)
        } else {
            updated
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
            arr.put(obj)
        }
        return arr.toString()
    }

    fun paymentsFromJson(jsonStr: String): List<PaymentRecord> {
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<PaymentRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    PaymentRecord(
                        id = obj.optString("id", "pay-$i"),
                        dateIso = obj.optString("date", ""),
                        amount = obj.optLong("amount", 0L)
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
                val pObj = payArr.getJSONObject(i)
                payments.add(
                    PaymentRecord(
                        id = pObj.optString("id", "pay-$i"),
                        dateIso = pObj.optString("tanggal", pObj.optString("date", "")),
                        amount = pObj.optLong("nominal", pObj.optLong("amount", 0L))
                    )
                )
            }
        }

        return ReminderItem(
            id = obj.optString("id", "rem-${System.currentTimeMillis()}"),
            jenis = jenis,
            judul = obj.optString("judul", ""),
            catatan = obj.optString("catatan", ""),
            tanggalJatuhTempo = obj.optString("tanggal_jatuh_tempo", AllocationEngine.todayIso()),
            jam = obj.optString("jam", "09:00"),
            prioritas = ReminderPriority.fromKey(obj.optString("prioritas", "sedang")),
            status = ReminderStatus.fromKey(obj.optString("status", "belum")),
            pengulangan = ReminderRecurrence.fromKey(obj.optString("pengulangan", "sekali")),
            daftarPengingat = offsets,
            namaOrang = obj.optString("nama_orang", ""),
            nominalTotal = obj.optLong("nominal_total", 0L).coerceAtLeast(0L),
            riwayatPembayaran = payments,
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
        )
    }
}
