package com.example.domain

import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BalanceTransferBucket
import com.example.domain.model.BalanceTransferOutcome
import com.example.domain.model.BalanceTransferRecord
import java.util.UUID
import kotlin.math.min

/**
 * Mesin murni untuk memindahkan saldo antar Pos Prioritas, Dana Penyangga, dan Jajan,
 * serta membatalkan mutasi transfer secara atomik.
 */
object BalanceTransferEngine {

    fun listBuckets(snapshot: AppDataSnapshot): List<BalanceTransferBucket> {
        val systemBuckets = listOf(
            BalanceTransferBucket(
                id = AllocationEngine.BUFFER_POS_ID,
                name = "Dana Penyangga",
                priority = -2,
                balance = snapshot.bufferBalance,
                shortfall = 0L,
                isSystemBucket = true
            ),
            BalanceTransferBucket(
                id = AllocationEngine.JAJAN_POS_ID,
                name = "Jajan",
                priority = -1,
                balance = snapshot.jajanBalance,
                shortfall = 0L,
                isSystemBucket = true
            )
        )
        val posBuckets = snapshot.positions
            .sortedBy { it.priority }
            .map { pos ->
                BalanceTransferBucket(
                    id = pos.id,
                    name = pos.name,
                    priority = pos.priority,
                    balance = pos.balance,
                    shortfall = pos.shortfall,
                    isSystemBucket = false
                )
            }
        return systemBuckets + posBuckets
    }

    fun executeTransfer(
        snapshot: AppDataSnapshot,
        fromId: String,
        toId: String,
        amount: Long,
        dateIso: String = AllocationEngine.todayIso(),
        note: String = "",
        coverTargetShortfall: Boolean = true,
        transferId: String = "trf-${UUID.randomUUID()}",
        createdAtMillis: Long = System.currentTimeMillis()
    ): Result<BalanceTransferOutcome> {
        if (amount <= 0L) {
            return Result.failure(IllegalArgumentException("Nominal transfer harus lebih dari Rp 0."))
        }
        val cleanFrom = fromId.trim()
        val cleanTo = toId.trim()
        if (cleanFrom.isEmpty() || cleanTo.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pilih sumber dan tujuan saldo terlebih dahulu."))
        }
        if (cleanFrom == cleanTo) {
            return Result.failure(IllegalArgumentException("Sumber dan tujuan transfer tidak boleh sama."))
        }

        val buckets = listBuckets(snapshot)
        val fromBucket = buckets.find { it.id == cleanFrom }
            ?: return Result.failure(IllegalArgumentException("Sumber saldo tidak ditemukan."))
        val toBucket = buckets.find { it.id == cleanTo }
            ?: return Result.failure(IllegalArgumentException("Tujuan saldo tidak ditemukan."))

        if (fromBucket.balance < amount) {
            return Result.failure(
                IllegalStateException(
                    "Saldo ${fromBucket.name} hanya ${AllocationEngine.formatRupiah(fromBucket.balance)}, kurang untuk transfer ${AllocationEngine.formatRupiah(amount)}."
                )
            )
        }

        var newBuffer = snapshot.bufferBalance
        var newJajan = snapshot.jajanBalance
        var shortfallCovered = 0L

        val updatedPositions = snapshot.positions.map { pos ->
            var nextBalance = pos.balance
            var nextShortfall = pos.shortfall

            if (pos.id == cleanFrom) {
                nextBalance -= amount
            }
            if (pos.id == cleanTo) {
                nextBalance += amount
                if (coverTargetShortfall && nextShortfall > 0L) {
                    shortfallCovered = min(nextShortfall, amount)
                    nextShortfall -= shortfallCovered
                }
            }
            pos.copy(balance = nextBalance, shortfall = nextShortfall)
        }

        if (cleanFrom == AllocationEngine.BUFFER_POS_ID) newBuffer -= amount
        if (cleanFrom == AllocationEngine.JAJAN_POS_ID) newJajan -= amount
        if (cleanTo == AllocationEngine.BUFFER_POS_ID) newBuffer += amount
        if (cleanTo == AllocationEngine.JAJAN_POS_ID) newJajan += amount

        val safeDate = if (Regex("""\d{4}-\d{2}-\d{2}""").matches(dateIso.trim())) {
            dateIso.trim()
        } else {
            AllocationEngine.todayIso()
        }

        val record = BalanceTransferRecord(
            id = transferId,
            dateIso = safeDate,
            fromId = fromBucket.id,
            fromName = fromBucket.name,
            toId = toBucket.id,
            toName = toBucket.name,
            amount = amount,
            shortfallCovered = shortfallCovered,
            note = note.trim(),
            createdAtMillis = createdAtMillis
        )

        val nextSnapshot = snapshot.copy(
            bufferBalance = newBuffer,
            jajanBalance = newJajan,
            positions = updatedPositions
        )

        val msg = buildString {
            append("Berhasil memindahkan ")
            append(AllocationEngine.formatRupiah(amount))
            append(" dari ")
            append(fromBucket.name)
            append(" ke ")
            append(toBucket.name)
            if (shortfallCovered > 0L) {
                append(" (kurang pos tertutup ")
                append(AllocationEngine.formatRupiah(shortfallCovered))
                append(")")
            }
            append(".")
        }

        return Result.success(
            BalanceTransferOutcome(
                updatedSnapshot = nextSnapshot,
                record = record,
                message = msg
            )
        )
    }

    fun revertTransfer(
        snapshot: AppDataSnapshot,
        record: BalanceTransferRecord
    ): Result<AppDataSnapshot> {
        val buckets = listBuckets(snapshot)
        val currentTo = buckets.find { it.id == record.toId }
            ?: return Result.failure(
                IllegalStateException("Tujuan ${record.toName} sudah tidak tersedia untuk membatalkan transfer.")
            )

        if (currentTo.balance < record.amount) {
            return Result.failure(
                IllegalStateException(
                    "Saldo ${record.toName} saat ini (${AllocationEngine.formatRupiah(currentTo.balance)}) tidak cukup untuk membatalkan transfer ${AllocationEngine.formatRupiah(record.amount)}."
                )
            )
        }

        var newBuffer = snapshot.bufferBalance
        var newJajan = snapshot.jajanBalance

        if (record.toId == AllocationEngine.BUFFER_POS_ID) newBuffer -= record.amount
        if (record.toId == AllocationEngine.JAJAN_POS_ID) newJajan -= record.amount
        if (record.fromId == AllocationEngine.BUFFER_POS_ID) newBuffer += record.amount
        if (record.fromId == AllocationEngine.JAJAN_POS_ID) newJajan += record.amount

        val updatedPositions = snapshot.positions.map { pos ->
            var nextBalance = pos.balance
            var nextShortfall = pos.shortfall
            if (pos.id == record.toId) {
                nextBalance -= record.amount
                nextShortfall += record.shortfallCovered
            }
            if (pos.id == record.fromId) {
                nextBalance += record.amount
            }
            pos.copy(balance = nextBalance, shortfall = nextShortfall)
        }

        return Result.success(
            snapshot.copy(
                bufferBalance = newBuffer,
                jajanBalance = newJajan,
                positions = updatedPositions
            )
        )
    }
}
