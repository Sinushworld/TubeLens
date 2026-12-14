package com.tubelens.app.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/** Counts API units used and saved today. YouTube's quota day resets at midnight Pacific Time. */
object Quota {
    const val DAILY_LIMIT = 10_000

    private val pacific = ZoneId.of("America/Los_Angeles")
    private fun sp(c: Context) = c.getSharedPreferences("quota", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now(pacific).toString()

    fun used(c: Context, units: Int) = add(c, "used", units)
    fun saved(c: Context, units: Int) = add(c, "saved", units)

    fun usedToday(c: Context): Int = read(c, "used")
    fun savedToday(c: Context): Int = read(c, "saved")

    private fun read(c: Context, field: String): Int {
        val p = sp(c)
        return if (p.getString("day", null) == today()) p.getInt(field, 0) else 0
    }

    @Synchronized
    private fun add(c: Context, field: String, units: Int) {
        val p = sp(c)
        val day = today()
        val reset = p.getString("day", null) != day
        val current = if (reset) 0 else p.getInt(field, 0)
        val edit = p.edit().putString("day", day)
        if (reset) edit.putInt("used", 0).putInt("saved", 0)
        edit.putInt(field, current + units).apply()
    }
}
