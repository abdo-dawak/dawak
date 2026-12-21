package com.abdo.dawak.data

import android.content.Context

/** Small user settings. Nothing here is clinical data. */
object Prefs {
    private const val FILE = "dawak"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun themeMode(c: Context): Int = p(c).getInt("theme", 0)
    fun setThemeMode(c: Context, mode: Int) = p(c).edit().putInt("theme", mode).apply()

    /** Committed: a later launch trusts this instead of checking the file. */
    fun dbVersion(c: Context): Int = p(c).getInt("db_version", 0)
    fun setDbVersion(c: Context, v: Int) { p(c).edit().putInt("db_version", v).commit() }

    /** Off by default: the US label is not this Egyptian product's own uses. */
    fun showUsLabel(c: Context): Boolean = p(c).getBoolean("us_label", false)
    fun setShowUsLabel(c: Context, on: Boolean) = p(c).edit().putBoolean("us_label", on).apply()
}
