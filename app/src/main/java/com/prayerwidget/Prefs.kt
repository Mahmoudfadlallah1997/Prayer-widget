package com.prayerwidget

import android.content.Context

object Prefs {
    // Default: Cairo
    private const val DEF_LAT = 30.0444
    private const val DEF_LNG = 31.2357

    fun lat(ctx: Context) = ctx.getSharedPreferences("loc", Context.MODE_PRIVATE)
        .getFloat("lat", DEF_LAT.toFloat()).toDouble()

    fun lng(ctx: Context) = ctx.getSharedPreferences("loc", Context.MODE_PRIVATE)
        .getFloat("lng", DEF_LNG.toFloat()).toDouble()

    fun save(ctx: Context, lat: Double, lng: Double) {
        ctx.getSharedPreferences("loc", Context.MODE_PRIVATE).edit()
            .putFloat("lat", lat.toFloat()).putFloat("lng", lng.toFloat()).apply()
    }
}
