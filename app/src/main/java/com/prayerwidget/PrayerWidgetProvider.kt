package com.prayerwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Locale

class PrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        updateAll(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            ACTION_TICK,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(ctx)
        }
    }

    override fun onEnabled(ctx: Context) = updateAll(ctx)

    override fun onDisabled(ctx: Context) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(tickIntent(ctx))
    }

    companion object {
        const val ACTION_TICK = "com.prayerwidget.TICK"

        // false = 0123456789 everywhere (same digits as the live countdown)
        private const val ARABIC_INDIC_DIGITS = false

        private val PRAYER_NAMES = arrayOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
        private val TUBES = intArrayOf(
            R.id.tube_fajr, R.id.tube_dhuhr, R.id.tube_asr, R.id.tube_maghrib, R.id.tube_isha
        )
        private val NAMES = intArrayOf(
            R.id.name_fajr, R.id.name_dhuhr, R.id.name_asr, R.id.name_maghrib, R.id.name_isha
        )
        private val TIMES = intArrayOf(
            R.id.time_fajr, R.id.time_dhuhr, R.id.time_asr, R.id.time_maghrib, R.id.time_isha
        )
        private val DAYS_AR = mapOf(
            java.time.DayOfWeek.MONDAY to "الاثنين",
            java.time.DayOfWeek.TUESDAY to "الثلاثاء",
            java.time.DayOfWeek.WEDNESDAY to "الأربعاء",
            java.time.DayOfWeek.THURSDAY to "الخميس",
            java.time.DayOfWeek.FRIDAY to "الجمعة",
            java.time.DayOfWeek.SATURDAY to "السبت",
            java.time.DayOfWeek.SUNDAY to "الأحد"
        )
        private val HIJRI_MONTHS = arrayOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
        )
        private val GREG_MONTHS = arrayOf(
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
        )

        private fun digits(s: String): String {
            if (!ARABIC_INDIC_DIGITS) return s
            val sb = StringBuilder()
            for (c in s) sb.append(if (c in '0'..'9') ('\u0660' + (c - '0')) else c)
            return sb.toString()
        }

        private fun clock12(minutes: Int): String {
            val h = (minutes / 60) % 24
            val m = minutes % 60
            val h12 = if (h % 12 == 0) 12 else h % 12
            return digits("%d:%02d".format(h12, m))
        }

        private fun daysWord(n: Long) = when {
            n == 1L -> "باقي يوم واحد على"
            n == 2L -> "باقي يومان على"
            n in 3..10 -> "باقي ${digits(n.toString())} أيام على"
            else -> "باقي ${digits(n.toString())} يوم على"
        }

        private fun tickIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, PrayerWidgetProvider::class.java).setAction(ACTION_TICK)
            return PendingIntent.getBroadcast(
                ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PrayerWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val zone = ZoneId.systemDefault()
            val now = ZonedDateTime.now(zone)
            val today = now.toLocalDate()
            val lat = Prefs.lat(ctx)
            val lng = Prefs.lng(ctx)

            // Prayer instants for yesterday, today, tomorrow
            fun dayMinutes(d: LocalDate) = PrayerCalc.minutesOfDay(d, lat, lng, zone)
            fun instant(d: LocalDate, minutes: Int) =
                d.atStartOfDay().plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli()

            val todayMin = dayMinutes(today)
            val seqIdx = ArrayList<Int>()
            val seqTime = ArrayList<Long>()
            for (off in -1..1) {
                val d = today.plusDays(off.toLong())
                val mins = if (off == 0) todayMin else dayMinutes(d)
                for (p in 0..4) {
                    seqIdx.add(p)
                    seqTime.add(instant(d, mins[p]))
                }
            }
            val nowMs = now.toInstant().toEpochMilli()
            var nextPos = seqTime.indexOfFirst { it > nowMs }
            if (nextPos < 1) nextPos = 1
            val nextIdx = seqIdx[nextPos]
            val nextMs = seqTime[nextPos]
            val prevMs = seqTime[nextPos - 1]
            val remaining = nextMs - nowMs
            val remainFrac = (remaining.toDouble() / (nextMs - prevMs).toDouble()).coerceIn(0.0, 1.0)

            // Dates
            val hij = HijrahDate.from(today)
            val hY = hij.get(ChronoField.YEAR)
            val hM = hij.get(ChronoField.MONTH_OF_YEAR)
            val hD = hij.get(ChronoField.DAY_OF_MONTH)
            val hijriText = digits("$hD ${HIJRI_MONTHS[hM - 1]} $hY هـ")
            val gregText = digits("${today.dayOfMonth} ${GREG_MONTHS[today.monthValue - 1]} ${today.year} م")

            // Ramadan / Eid
            val ramText: String
            val ramFrac: Double
            if (hM == 9) {
                val ramStart = LocalDate.from(HijrahDate.of(hY, 9, 1))
                val eid = LocalDate.from(HijrahDate.of(hY, 10, 1))
                val left = ChronoUnit.DAYS.between(today, eid)
                val total = ChronoUnit.DAYS.between(ramStart, eid).coerceAtLeast(1)
                ramText = daysWord(left) + " العيد"
                ramFrac = left.toDouble() / total
            } else {
                val ty = if (hM < 9) hY else hY + 1
                val ram = LocalDate.from(HijrahDate.of(ty, 9, 1))
                val prevEid = LocalDate.from(HijrahDate.of(ty - 1, 10, 1))
                val left = ChronoUnit.DAYS.between(today, ram)
                val total = ChronoUnit.DAYS.between(prevEid, ram).coerceAtLeast(1)
                ramText = daysWord(left) + " رمضان"
                ramFrac = left.toDouble() / total
            }

            val open = PendingIntent.getActivity(
                ctx, 1, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val rv = RemoteViews(ctx.packageName, R.layout.widget_layout)
            rv.setOnClickPendingIntent(R.id.root, open)

            rv.setTextViewText(R.id.day_ar, DAYS_AR[today.dayOfWeek])
            rv.setTextViewText(
                R.id.day_en, today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            )
            rv.setTextViewText(R.id.date_hijri, hijriText)
            rv.setTextViewText(R.id.date_greg, gregText)

            for (p in 0..4) {
                rv.setTextViewText(NAMES[p], PRAYER_NAMES[p])
                rv.setTextViewText(TIMES[p], clock12(todayMin[p]))
                if (p == nextIdx) {
                    rv.setViewVisibility(TUBES[p], View.VISIBLE)
                    rv.setProgressBar(TUBES[p], 1000, (remainFrac * 1000).toInt(), false)
                } else {
                    rv.setViewVisibility(TUBES[p], View.GONE)
                }
            }

            rv.setChronometerCountDown(R.id.countdown, true)
            rv.setChronometer(
                R.id.countdown,
                SystemClock.elapsedRealtime() + remaining,
                PRAYER_NAMES[nextIdx] + " بعد %s",
                true
            )

            rv.setTextViewText(R.id.ramadan_text, ramText)
            rv.setProgressBar(R.id.tube_ramadan, 1000, (ramFrac.coerceIn(0.0, 1.0) * 1000).toInt(), false)

            mgr.updateAppWidget(ids, rv)

            // Next refresh: top of the next minute, or just after the next prayer, whichever is first
            val nextMinute = (nowMs / 60000 + 1) * 60000
            val trigger = minOf(nextMinute, nextMs + 1000)
            val alarm = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.setAndAllowWhileIdle(AlarmManager.RTC, trigger, tickIntent(ctx))
        }
    }
}
