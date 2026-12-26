package com.example.ps_inspection.data.models

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Comment(
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val author: String? = null,  // ← nullable
    val id: String? = null,
    val updatedAt: Long? = null,
    /** Время успешной синхронизации этой версии с Google Sheets. */
    val syncedAt: Long? = null
) {
    fun effectiveUpdatedAt(): Long = updatedAt ?: timestamp

    fun getFormattedDate(): String {
        val format = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        return format.format(Date(timestamp))
    }

    fun getFormattedTimeOfDay(): String {
        val format = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return format.format(Date(timestamp))
    }

    fun getFormattedTime(): String {
        return "${getFormattedDate()} ${getFormattedTimeOfDay()}"
    }

    fun getFormattedTimeShort(): String {
        val format = SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault())
        return format.format(Date(timestamp))
    }
}
