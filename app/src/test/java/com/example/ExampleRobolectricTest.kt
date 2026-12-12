package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.domain.model.RecurringFlowType
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringTemplate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Atur Duit", appName)
  }

  @Test
  fun `full backup JSON round-trips renamed and custom expenseTypes across expenses and templates`() {
    val snapshot = AllocationEngine.createDefaultSnapshot()
    val customTypes = listOf(
      ExpenseTypeOption(DailyExpenseEngine.TYPE_PRIBADI_KEY, "Keperluan Pribadi", ExpenseTypeRole.PERSONAL, isDefault = true, sortOrder = 0),
      ExpenseTypeOption(DailyExpenseEngine.TYPE_JUALAN_KEY, "Modal Dagang", ExpenseTypeRole.BUSINESS, isDefault = true, sortOrder = 1),
      ExpenseTypeOption("type_operasional", "Operasional Toko", ExpenseTypeRole.BUSINESS, isDefault = false, sortOrder = 2),
      ExpenseTypeOption(DailyExpenseEngine.TYPE_POS_KEY, "Dari Pos", ExpenseTypeRole.SYSTEM_POS, isDefault = true, isSystemPos = true, sortOrder = 99)
    )
    val dailyExpenses = listOf(
      DailyExpenseRecord(
        id = "d1",
        tanggal = "2026-12-03",
        waktuDicatat = 1_000L,
        nama = "Listrik Toko",
        nominal = 75_000L,
        kategoriId = DailyExpenseEngine.CAT_RUMAH_ID,
        jenis = DailyExpenseType.JUALAN,
        jenisKey = "type_operasional"
      )
    )
    val templates = listOf(
      RecurringTemplate(
        id = "tpl-1",
        name = "Token Toko",
        defaultAmount = 50_000L,
        flowType = RecurringFlowType.EXPENSE,
        expenseType = DailyExpenseType.JUALAN,
        kategoriId = DailyExpenseEngine.CAT_RUMAH_ID,
        frequency = RecurringFrequency.MONTHLY,
        expenseTypeKey = "type_operasional"
      )
    )

    val json = AllocationEngine.fullBackupToJson(
      snapshot = snapshot,
      reminders = emptyList(),
      lastReminderCheckMillis = 0L,
      dailyExpenses = dailyExpenses,
      expenseCategories = DailyExpenseEngine.defaultCategories(),
      recurringTemplates = templates,
      expenseTypes = customTypes
    )
    val restored = AllocationEngine.fullBackupFromJson(json)

    val restoredTypesByKey = restored.expenseTypes.associateBy { it.key }
    assertEquals("Keperluan Pribadi", restoredTypesByKey[DailyExpenseEngine.TYPE_PRIBADI_KEY]?.label)
    assertEquals("Modal Dagang", restoredTypesByKey[DailyExpenseEngine.TYPE_JUALAN_KEY]?.label)
    assertEquals("Operasional Toko", restoredTypesByKey["type_operasional"]?.label)
    assertEquals(ExpenseTypeRole.BUSINESS, restoredTypesByKey["type_operasional"]?.role)

    assertEquals(1, restored.dailyExpenses.size)
    assertEquals("type_operasional", restored.dailyExpenses.first().effectiveTypeKey)
    assertEquals(DailyExpenseType.JUALAN, restored.dailyExpenses.first().jenis)

    assertEquals(1, restored.recurringTemplates.size)
    assertEquals("type_operasional", restored.recurringTemplates.first().effectiveExpenseTypeKey)
    assertEquals(DailyExpenseType.JUALAN, restored.recurringTemplates.first().expenseType)
  }
}
