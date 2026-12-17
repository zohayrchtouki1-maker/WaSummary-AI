package com.wasummary.ai.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wasummary.ai.util.SystemHealthHelper
import com.wasummary.ai.util.SystemHealthStatus

@Composable
fun SystemHealthCard(
    status: SystemHealthStatus,
    onRefreshStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshStatus()
    }

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "صحة النظام والأذونات",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            PermissionRow(
                title = "صلاحية قراءة الإشعارات",
                subtitle = if (status.isNotificationListenerEnabled) {
                    "مفعّلة — الالتقاط يعمل أوفلاين"
                } else {
                    "مطلوبة لالتقاط رسائل واتساب تلقائياً"
                },
                isGranted = status.isNotificationListenerEnabled,
                icon = if (status.isNotificationListenerEnabled) {
                    Icons.Default.NotificationsActive
                } else {
                    Icons.Default.NotificationsPaused
                },
                actionLabel = "تفعيل",
                onAction = { SystemHealthHelper.openNotificationListenerSettings(context) }
            )

            PermissionRow(
                title = "استثناء تحسين البطارية",
                subtitle = if (status.isBatteryOptimizationIgnored) {
                    "محمي من الإغلاق التلقائي في الخلفية"
                } else {
                    "يُنصح بتفعيله لمنع النظام من إيقاف الالتقاط"
                },
                isGranted = status.isBatteryOptimizationIgnored,
                icon = Icons.Default.BatteryAlert,
                actionLabel = "استثناء",
                onAction = { SystemHealthHelper.openBatteryOptimizationSettings(context) }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionRow(
                    title = "إذن إرسال الإشعارات (Android 13+)",
                    subtitle = if (status.isPostNotificationsGranted) {
                        "ممنوح لعرض تنبيهات الملخصات"
                    } else {
                        "مطلوب لإظهار ملخصات الذكاء الاصطناعي"
                    },
                    isGranted = status.isPostNotificationsGranted,
                    icon = Icons.Default.NotificationsActive,
                    actionLabel = "سماح",
                    onAction = {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    icon: ImageVector,
    actionLabel: String,
    onAction: () -> Unit
) {
    val statusColor = if (isGranted) Color(0xFF10B981) else MaterialTheme.colorScheme.error
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!isGranted) {
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(onClick = onAction) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = actionLabel)
            }
        }
    }
}
