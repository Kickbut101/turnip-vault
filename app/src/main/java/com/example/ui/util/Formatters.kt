package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatRelativeTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "Never"
        val diff = System.currentTimeMillis() - timestampMillis
        val mins = diff / 60_000L
        val hours = mins / 60L
        val days = hours / 24L
        return when {
            diff < 60_000L -> "Just now"
            mins < 60L -> "${mins}m ago"
            hours < 24L -> "${hours}h ago"
            days < 14L -> "${days}d ago"
            else -> SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(timestampMillis))
        }
    }

    fun formatShortDate(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "—"
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(timestampMillis))
    }
}
