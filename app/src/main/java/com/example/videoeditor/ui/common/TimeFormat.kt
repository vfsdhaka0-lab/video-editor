package com.example.videoeditor.ui.common

import java.util.Locale

/** 83_000 -> "1:23", 3_723_000 -> "1:02:03". */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%d:%02d", m, s)
}

fun formatSpeed(speed: Float): String = String.format(Locale.ROOT, "%.2fx", speed)
