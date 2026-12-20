package com.prayerwidget

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val info = TextView(this).apply {
            text = "أضف الويدجت من قائمة الويدجتات في الشاشة الرئيسية.\n" +
                "اضغط الزر بالأسفل لتحديث موقعك وحساب المواقيت بدقة (الافتراضي: القاهرة)."
            textSize = 16f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply { textSize = 14f; gravity = Gravity.CENTER }
        val btn = Button(this).apply {
            text = "تحديث الموقع"
            setOnClickListener { requestLocation() }
        }
        root.addView(info)
        root.addView(btn)
        root.addView(status)
        setContentView(root)
        PrayerWidgetProvider.updateAll(this)
    }

    private fun hasPermission() =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocation() {
        if (!hasPermission()) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 1
            )
            return
        }
        fetchLocation()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (hasPermission()) fetchLocation() else status.text = "لم يتم السماح بالموقع، سيتم استخدام القاهرة."
    }

    @Suppress("DEPRECATION", "MissingPermission")
    private fun fetchLocation() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        try {
            var best: Location? = null
            for (p in lm.getProviders(true)) {
                val l = lm.getLastKnownLocation(p) ?: continue
                if (best == null || l.time > best.time) best = l
            }
            if (best != null) {
                saveLoc(best)
            } else {
                val provider = when {
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                    lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                    else -> null
                }
                if (provider == null) {
                    status.text = "فعّل خدمة الموقع في الهاتف ثم أعد المحاولة."
                    return
                }
                status.text = "جاري تحديد الموقع…"
                lm.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) = saveLoc(location)
                    override fun onProviderEnabled(p: String) {}
                    override fun onProviderDisabled(p: String) {}
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                }, mainLooper)
            }
        } catch (e: SecurityException) {
            status.text = "تعذر الوصول للموقع."
        }
    }

    private fun saveLoc(l: Location) {
        Prefs.save(this, l.latitude, l.longitude)
        PrayerWidgetProvider.updateAll(this)
        status.text = "تم تحديث الموقع ✓"
    }
}
