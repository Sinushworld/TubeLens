package com.tubelens.app.data

import android.content.Context
import java.util.Locale

/** Settings saved on the device only. */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("tubelens", Context.MODE_PRIVATE)

    fun apiKey(c: Context): String = sp(c).getString("api_key", "").orEmpty().trim()
    fun setApiKey(c: Context, value: String) = sp(c).edit().putString("api_key", value.trim()).apply()

    fun region(c: Context): String {
        val saved = sp(c).getString("region", null)
        if (!saved.isNullOrBlank()) return saved
        val country = Locale.getDefault().country
        return if (country.length == 2) country.uppercase() else "US"
    }
    fun setRegion(c: Context, value: String) = sp(c).edit().putString("region", value.trim().uppercase()).apply()

    fun rpmLow(c: Context): Double = sp(c).getFloat("rpm_low", 0.5f).toDouble()
    fun rpmHigh(c: Context): Double = sp(c).getFloat("rpm_high", 3.0f).toDouble()
    fun setRpm(c: Context, low: Double, high: Double) =
        sp(c).edit().putFloat("rpm_low", low.toFloat()).putFloat("rpm_high", high.toFloat()).apply()

    /** Look up video IDs on youtube.com's search page instead of the 100-unit API search. Off by default. */
    fun freeLookups(c: Context): Boolean = sp(c).getBoolean("free_lookups", false)
    fun setFreeLookups(c: Context, on: Boolean) = sp(c).edit().putBoolean("free_lookups", on).apply()

    /** Lets the user pause the bubble without going into Accessibility settings. */
    fun bubbleOn(c: Context): Boolean = sp(c).getBoolean("bubble_on", true)
    fun setBubbleOn(c: Context, on: Boolean) = sp(c).edit().putBoolean("bubble_on", on).apply()

    fun bubbleX(c: Context, default: Int): Int = sp(c).getInt("bubble_x", default)
    fun bubbleY(c: Context, default: Int): Int = sp(c).getInt("bubble_y", default)
    fun setBubblePosition(c: Context, x: Int, y: Int) = sp(c).edit().putInt("bubble_x", x).putInt("bubble_y", y).apply()
}
