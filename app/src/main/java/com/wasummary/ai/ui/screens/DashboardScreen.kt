package com.wasummary.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wasummary.ai.data.db.SummaryHistoryEntity
import com.wasummary.ai.ui.components.SystemHealthCard
import com.wasummary.ai.util.MessageFormatter
import com.wasummary.ai.util.SystemHealthStatus

@Composable
fun DashboardScreen(
    healthStatus: SystemHealthStatus,
    pendingCount: Int,
    summaries: List<SummaryHistoryEntity>,
    isSummarizing: Boolean,
    highlightedSummaryId: Long?,
    onSummarizeNow: () -> Unit,
    onCopyAllPending: () -> Unit,
    onCopySummary: (String) -> Unit,
    onDeleteSummary: (Long) -> Unit,
    onRefreshHealth: () -> Unit
) {
    val expandedStates = remember { mutableStateMapOf<Long, Boolean>() }

    LaunchedEffect(highlightedSummaryId, summaries) {
        if (highlightedSummaryId != null) {
            expandedStates[highlightedSummaryId] = true
        } else if (summaries.isNotEmpty() && expandedStates.isEmpty()) {
            expandedStates[summaries.first().id] = true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ListenerStatusBanner(
                isListenerActive = healthStatus.isNotificationListenerEnabled,
                pendingCount = pendingCount
            )
        }

        if (!healthStatus.isAllHealthy) {
            item {
                SystemHealthCard(
                    status = healthStatus,
                    onRefreshStatus = onRefreshHealth
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSummarizeNow,
                    enabled = !isSummarizing && pendingCount > 0,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp)
                ) {
                    if (isSummarizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("جاري التلخيص...")
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("لخص الآن ($pendingCount)")
                    }
                }

                FilledTonalButton(
                    onClick = onCopyAllPending,
                    enabled = pendingCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("نسخ الكل")
                }
            }
        }

        item {
            Text(
                text = "سجل الملخصات الذكية (${summaries.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (summaries.isEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "لا توجد ملخصات بعد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "يتم التقاط رسائل واتساب أوفلاين وتلخيصها تلقائياً عند توفر الإنترنت أو عند الضغط على (لخص الآن).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(summaries, key = { it.id }) { summary ->
                val isExpanded = expandedStates[summary.id] ?: false
                SummaryCard(
                    summary = summary,
                    isExpanded = isExpanded,
                    onToggleExpand = { expandedStates[summary.id] = !isExpanded },
                    onCopy = { onCopySummary(summary.summaryText) },
                    onDelete = { onDeleteSummary(summary.id) }
                )
            }
        }
    }
}

@Composable
private fun ListenerStatusBanner(
    isListenerActive: Boolean,
    pendingCount: Int
) {
    val containerColor = if (isListenerActive) {
        Color(0xFF064E3B)
    } else {
        Color(0xFF7F1D1D)
    }
    val contentColor = if (isListenerActive) {
        Color(0xFFA7F3D0)
    } else {
        Color(0xFFFECACA)
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isListenerActive) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.NotificationsOff
                    },
                    contentDescription = null,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (isListenerActive) {
                            "الالتقاط الأوفلاين نشط"
                        } else {
                            "التقاط الإشعارات متوقف"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isListenerActive) {
                            "يتم حفظ رسائل واتساب محلياً بدون إنترنت"
                        } else {
                            "يرجى تفعيل صلاحية الإشعارات من البطاقة أدناه"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Surface(
                color = contentColor.copy(alpha = 0.16f),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = pendingCount.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "قيد الانتظار",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    summary: SummaryHistoryEntity,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    ElevatedCard(
        onClick = onToggleExpand,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${summary.messageCount} رسالة • ${summary.modelUsed}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = MessageFormatter.formatTimestamp(summary.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "نسخ الملخص"
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "حذف الملخص",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = null
                    )
                }
            }

            if (!isExpanded) {
                Text(
                    text = summary.summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    Text(
                        text = summary.summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
