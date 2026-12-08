package com.example

import com.example.domain.AppGuideCatalog
import com.example.domain.GuideCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGuideCatalogTest {

    @Test
    fun `every non-all category has at least one guide topic`() {
        val nonAllCategories = GuideCategory.entries.filter { it != GuideCategory.ALL }
        assertTrue(nonAllCategories.isNotEmpty())

        nonAllCategories.forEach { category ->
            val topicsInCategory = AppGuideCatalog.filterTopics(query = "", category = category)
            assertTrue(
                "Expected at least one topic in category ${category.name}",
                topicsInCategory.isNotEmpty()
            )
        }
    }

    @Test
    fun `all topics have unique ids, sequential 1-2-3 steps, summary, and tip`() {
        val topics = AppGuideCatalog.topics
        assertTrue(topics.size >= 8)

        val uniqueIds = topics.map { it.id }.toSet()
        assertEquals(topics.size, uniqueIds.size)

        topics.forEach { topic ->
            assertTrue(topic.title.isNotBlank())
            assertTrue(topic.summary.isNotBlank())
            assertTrue(topic.tip.isNotBlank())
            assertTrue(topic.badge.isNotBlank())
            assertTrue(topic.actionRoute.buttonLabel.isNotBlank())
            assertTrue(
                "Topic ${topic.id} should have at least 3 steps",
                topic.steps.size >= 3
            )

            topic.steps.forEachIndexed { index, step ->
                assertEquals(index + 1, step.number)
                assertTrue(step.title.isNotBlank())
                assertTrue(step.detail.isNotBlank())
            }
        }
    }

    @Test
    fun `daily quick start routine includes morning, afternoon, and evening steps`() {
        val routine = AppGuideCatalog.quickStartRoutine
        assertEquals(3, routine.size)
        routine.forEach { item ->
            assertTrue(item.timeLabel.isNotBlank())
            assertTrue(item.actionTitle.isNotBlank())
            assertTrue(item.detail.isNotBlank())
        }
    }

    @Test
    fun `catalog covers core workflow, expense funding, cash close, debts, ai setup, reports, and github update`() {
        val topicIds = AppGuideCatalog.topics.map { it.id }.toSet()

        assertTrue(topicIds.contains("home_allocation"))
        assertTrue(topicIds.contains("positions_budget"))
        assertTrue(topicIds.contains("balance_transfer"))
        assertTrue(topicIds.contains("daily_expense_funding"))
        assertTrue(topicIds.contains("template_cash_close"))
        assertTrue(topicIds.contains("debts_receivables"))
        assertTrue(topicIds.contains("ai_api_setup"))
        assertTrue(topicIds.contains("ai_quick_and_advice"))
        assertTrue(topicIds.contains("reports_backup"))
        assertTrue(topicIds.contains("cashflow_calendar"))
        assertTrue(topicIds.contains("home_widget"))
        assertTrue(topicIds.contains("security_and_update"))
    }

    @Test
    fun `filterTopics filters accurately by category and case-insensitive search query`() {
        val aiApiResults = AppGuideCatalog.filterTopics(
            query = "API Key",
            category = GuideCategory.ALL
        )
        assertTrue(aiApiResults.any { it.id == "ai_api_setup" })

        val penyanggaResults = AppGuideCatalog.filterTopics(
            query = "penyangga",
            category = GuideCategory.EXPENSE_DEBT
        )
        assertTrue(penyanggaResults.any { it.id == "daily_expense_funding" })
        assertTrue(penyanggaResults.all { it.category == GuideCategory.EXPENSE_DEBT })

        val cicilanResults = AppGuideCatalog.filterTopics(
            query = "CICILAN",
            category = GuideCategory.ALL
        )
        assertTrue(cicilanResults.any { it.id == "debts_receivables" })

        val githubResults = AppGuideCatalog.filterTopics(
            query = "github",
            category = GuideCategory.REPORT_SYSTEM
        )
        assertTrue(githubResults.any { it.id == "security_and_update" })

        val emptyResults = AppGuideCatalog.filterTopics(
            query = "kata_kunci_tidak_ada_xyz_123",
            category = GuideCategory.ALL
        )
        assertTrue(emptyResults.isEmpty())
    }
}
