package com.mennoxos.stash.ui.components

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Fmt {
    fun duration(seconds: Double?): String {
        val s = (seconds ?: 0.0).roundToInt().coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    fun durationMs(ms: Long) = duration(ms / 1000.0)

    /** "3h 20m", "45m", "12s": for totals. */
    fun longDuration(seconds: Double?): String {
        val s = (seconds ?: 0.0).roundToInt().coerceAtLeast(0)
        val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m"
            else -> "${s}s"
        }
    }

    fun resolution(width: Int, height: Int): String {
        val p = minOf(width, height).takeIf { it > 0 } ?: return ""
        return when {
            p >= 4000 -> "8K"
            p >= 2000 -> "4K"
            p >= 1400 -> "1440P"
            p >= 1000 -> "1080P"
            p >= 700 -> "720P"
            p >= 470 -> "480P"
            p >= 350 -> "360P"
            else -> "${p}P"
        }
    }

    fun size(bytes: Double?): String {
        var b = bytes ?: return ""
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var i = 0
        while (b >= 1024 && i < units.size - 1) { b /= 1024; i++ }
        return if (i <= 1) "%.0f %s".format(b, units[i]) else "%.1f %s".format(b, units[i])
    }

    fun count(n: Int): String = when {
        n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
        n >= 10_000 -> "%.0fK".format(n / 1000.0)
        n >= 1_000 -> "%.1fK".format(n / 1000.0)
        else -> n.toString()
    }

    fun stars(rating100: Int?): String = rating100?.let { r ->
        val v = r / 20.0
        if (v == v.toInt().toDouble()) v.toInt().toString() else "%.1f".format(v)
    } ?: ""

    private val dateOut = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

    fun date(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return runCatching { LocalDate.parse(iso.take(10)).format(dateOut) }.getOrDefault(iso)
    }

    fun age(birthdate: String?, at: String? = null): Int? = runCatching {
        val b = LocalDate.parse(birthdate!!.take(10))
        val t = at?.let { LocalDate.parse(it.take(10)) } ?: LocalDate.now()
        java.time.Period.between(b, t).years
    }.getOrNull()

    fun ago(epochMs: Long): String {
        val d = Duration.between(Instant.ofEpochMilli(epochMs), Instant.now())
        val s = abs(d.seconds)
        return when {
            s < 60 -> "now"
            s < 3600 -> "${s / 60}m"
            s < 86400 -> "${s / 3600}h"
            s < 7 * 86400 -> "${s / 86400}d"
            s < 365 * 86400 -> "${s / (7 * 86400)}w"
            else -> "${s / (365 * 86400)}y"
        }
    }

    fun agoIso(iso: String?): String = runCatching { ago(OffsetDateTime.parse(iso).toInstant().toEpochMilli()) }.getOrDefault("")

    fun heightImperial(cm: Int): String {
        val inches = (cm / 2.54).roundToInt()
        return "${inches / 12}'${inches % 12}\""
    }
}
