package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AppGuideCatalog
import com.example.domain.GuideActionRoute
import com.example.domain.GuideCategory
import com.example.domain.GuideTopic
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors

@Composable
fun AppGuideScreen(
    onExecuteAction: (GuideActionRoute) -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(GuideCategory.ALL) }
    var expandedTopicIds by remember {
        mutableStateOf(setOf(AppGuideCatalog.topics.first().id))
    }

    val filteredTopics = remember(searchQuery, selectedCategory) {
        AppGuideCatalog.filterTopics(searchQuery, selectedCategory)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_guide_screen_list"),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Pengantar + Tombol Putar Ulang Tur Awal
        item(key = "guide_hero_card") {
            SectionCard(modifier = Modifier.testTag("guide_hero_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cara Menggunakan Aplikasi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Langkah praktis tiap fitur dari bagi pendapatan, pengeluaran Penyangga/Jajan, hingga AI & update aplikasi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onReplayOnboarding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("guide_replay_onboarding_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Putar Ulang Tur Awal (4 Langkah)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // 2. Pencarian & Filter Kategori
        item(key = "guide_search_and_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Cari panduan fitur") },
                    placeholder = { Text("Contoh: api key, penyangga, cicilan, tutup kas...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("guide_clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian panduan"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guide_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GuideCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("guide_category_chip_${category.key}")
                        )
                    }
                }
            }
        }

        // 3. Alur Harian Cepat (Pagi - Siang - Malam)
        if (searchQuery.isBlank() && selectedCategory == GuideCategory.ALL) {
            item(key = "guide_quick_routine_card") {
                SectionCard(modifier = Modifier.testTag("guide_quick_routine_card")) {
                    Text(
                        text = "Alur Harian yang Disarankan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ikuti pola singkat ini setiap hari agar catatan kas, pos, dan laporan selalu rapi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppGuideCatalog.quickStartRoutine.forEachIndexed { idx, routine ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = routine.timeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = routine.actionTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = routine.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.mutedText
                                    )
                                }
                            }
                            if (idx < AppGuideCatalog.quickStartRoutine.lastIndex) {
                                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }

        // 4. Kartu Panduan Per Fitur
        if (filteredTopics.isEmpty()) {
            item(key = "guide_empty_search") {
                SectionCard(modifier = Modifier.testTag("guide_empty_state")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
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
                            text = "Panduan tidak ditemukan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Coba kata kunci lain seperti pos, penyangga, hutang, api key, atau tutup kas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                searchQuery = ""
                                selectedCategory = GuideCategory.ALL
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("guide_reset_filter_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("Tampilkan Semua Panduan")
                        }
                    }
                }
            }
        } else {
            items(
                items = filteredTopics,
                key = { it.id }
            ) { topic ->
                val isExpanded = if (searchQuery.isNotBlank()) {
                    true
                } else {
                    topic.id in expandedTopicIds
                }
                GuideTopicCard(
                    topic = topic,
                    expanded = isExpanded,
                    isReducedMotion = isReducedMotion,
                    onToggleExpand = {
                        expandedTopicIds = if (topic.id in expandedTopicIds) {
                            expandedTopicIds - topic.id
                        } else {
                            expandedTopicIds + topic.id
                        }
                    },
                    onExecuteAction = { onExecuteAction(topic.actionRoute) }
                )
            }
        }
    }
}

@Composable
private fun GuideTopicCard(
    topic: GuideTopic,
    expanded: Boolean,
    isReducedMotion: Boolean,
    onToggleExpand: () -> Unit,
    onExecuteAction: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val icon = remember(topic.actionRoute) { iconForRoute(topic.actionRoute) }

    SectionCard(modifier = Modifier.testTag("guide_topic_card_${topic.id}")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = onToggleExpand)
                .padding(vertical = 4.dp)
                .testTag("guide_topic_toggle_${topic.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (expanded) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (expanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        sem.mutedText
                    },
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = topic.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = topic.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = topic.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText,
                    maxLines = if (expanded) 4 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Tutup langkah panduan" else "Buka langkah panduan",
                tint = sem.mutedText
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (isReducedMotion) fadeIn() else fadeIn() + expandVertically(),
            exit = if (isReducedMotion) fadeOut() else fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topic.steps.forEach { step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${step.number}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                    }
                }

                topic.exampleText?.let { example ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, sem.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = example,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMono
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = sem.info.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, sem.info.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = sem.info,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = topic.tip,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Button(
                    onClick = onExecuteAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("guide_action_button_${topic.id}"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = topic.actionRoute.buttonLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun iconForRoute(route: GuideActionRoute): ImageVector {
    return when (route) {
        GuideActionRoute.HOME -> Icons.Rounded.Home
        GuideActionRoute.POSITIONS -> Icons.Rounded.AccountBalanceWallet
        GuideActionRoute.EXPENSES -> Icons.Rounded.Savings
        GuideActionRoute.CASH_CLOSE -> Icons.Rounded.PointOfSale
        GuideActionRoute.DEBTS_RECEIVABLES -> Icons.AutoMirrored.Rounded.ReceiptLong
        GuideActionRoute.TASKS -> Icons.Rounded.NotificationsActive
        GuideActionRoute.AI_CONFIG -> Icons.Rounded.AutoAwesome
        GuideActionRoute.QUICK_AI -> Icons.Rounded.DocumentScanner
        GuideActionRoute.REPORTS -> Icons.Rounded.BarChart
        GuideActionRoute.BACKUP -> Icons.Rounded.Backup
        GuideActionRoute.APP_UPDATE -> Icons.Rounded.SystemUpdate
        GuideActionRoute.SECURITY -> Icons.Rounded.Lock
        GuideActionRoute.WIDGETS -> Icons.Rounded.Widgets
    }
}
