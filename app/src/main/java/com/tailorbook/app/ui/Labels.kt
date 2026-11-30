package com.tailorbook.app.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.tailorbook.app.R
import com.tailorbook.app.domain.OrderStatus

@StringRes
fun measurementLabelRes(key: String): Int? = when (key) {
    "bust" -> R.string.m_bust
    "under_bust" -> R.string.m_under_bust
    "waist" -> R.string.m_waist
    "hip" -> R.string.m_hip
    "shoulder" -> R.string.m_shoulder
    "blouse_length" -> R.string.m_blouse_length
    "sleeve_length" -> R.string.m_sleeve_length
    "round_sleeve" -> R.string.m_round_sleeve
    "armhole" -> R.string.m_armhole
    "neck" -> R.string.m_neck
    "nipple_to_nipple" -> R.string.m_nipple_to_nipple
    "shoulder_to_nipple" -> R.string.m_shoulder_to_nipple
    "shoulder_to_under_bust" -> R.string.m_shoulder_to_under_bust
    "gown_length" -> R.string.m_gown_length
    "skirt_length" -> R.string.m_skirt_length
    "thigh" -> R.string.m_thigh
    "knee" -> R.string.m_knee
    "trouser_length" -> R.string.m_trouser_length
    "ankle" -> R.string.m_ankle
    "chest" -> R.string.m_chest
    "top_length" -> R.string.m_top_length
    "bottom" -> R.string.m_bottom
    "cap_size" -> R.string.m_cap_size
    else -> null
}

fun measurementLabel(context: Context, key: String, customLabel: String): String =
    measurementLabelRes(key)?.let { context.getString(it) } ?: customLabel.ifBlank { key.removePrefix("custom:") }

@StringRes
fun statusLabelRes(s: OrderStatus): Int = when (s) {
    OrderStatus.PENDING -> R.string.status_pending
    OrderStatus.IN_PROGRESS -> R.string.status_in_progress
    OrderStatus.READY -> R.string.status_ready
    OrderStatus.DELIVERED -> R.string.status_delivered
}

fun statusLabel(context: Context, s: OrderStatus): String = context.getString(statusLabelRes(s))

@Composable
fun statusColor(s: OrderStatus): Color = when (s) {
    OrderStatus.PENDING -> MaterialTheme.colorScheme.outline
    OrderStatus.IN_PROGRESS -> Color(0xFF1565C0)
    OrderStatus.READY -> Color(0xFFB26A00)
    OrderStatus.DELIVERED -> MaterialTheme.colorScheme.primary
}
