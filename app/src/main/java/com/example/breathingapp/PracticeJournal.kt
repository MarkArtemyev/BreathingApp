package com.example.breathingapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class PracticeJournal(context: Context) {
    private val prefs = context.getSharedPreferences("breathing_settings", Context.MODE_PRIVATE)

    var selected: String
        get() = prefs.getString("mode", null) ?: when (prefs.getString("selected_pattern", null)) {
            "Квадрат (Focus)" -> "box"
            "Дыхание дракона" -> "dragon"
            "Свой режим" -> "own"
            "Релакс (4-7-8)" -> "relax"
            else -> "wave"
        }
        set(value) { prefs.edit().putString("mode", value).apply() }
    var cycles: Int
        get() = prefs.getInt("cycles", 6).coerceIn(1,30)
        set(value) { prefs.edit().putInt("cycles",value.coerceIn(1,30)).apply() }
    var custom: List<Int>
        get() = CUSTOM.mapIndexed { i, key ->
            val default = if (i % 2 == 0) 4 else 0
            (prefs.getLong(key,default*1000L)/1000L).coerceIn(if (i%2 == 0) 1L else 0L,60L).toInt()
        }
        set(value) {
            require(value.size == 4)
            prefs.edit().apply {
                CUSTOM.forEachIndexed { i,key -> putLong(key,value[i]*1000L) }
            }.apply()
        }

    private fun flag(key: String) = prefs.getBoolean(key, false)
    private fun setFlag(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    var vibration: Boolean
        get() = flag("vibration_enabled")
        set(value) = setFlag("vibration_enabled",value)
    var music: Boolean
        get() = flag("music_enabled")
        set(value) = setFlag("music_enabled",value)
    var quietMotion: Boolean
        get() = flag("quiet_motion")
        set(value) = setFlag("quiet_motion",value)
    var reminder: Boolean
        get() = flag("daily_reminder")
        set(value) = setFlag("daily_reminder",value)
    var minute: Int
        get() = prefs.getInt("minute", 21*60).coerceIn(0,1439)
        set(value) { prefs.edit().putInt("minute",value.coerceIn(0,1439)).apply() }

    private val date = SimpleDateFormat("yyyyMMdd",Locale.ROOT)
    private fun day(offset: Int = 0): String = date.format(Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR,offset)
    }.time)

    fun restore(): Practice? {
        val elapsed = prefs.getLong("elapsed", -1L)
        if (elapsed < 0 || prefs.getString("active_mode",null) != selected) return null
        val mode = rhythms(custom).firstOrNull { it.key == selected } ?: return null
        if (elapsed >= mode.cycle * cycles) return null
        return Practice(mode,cycles,elapsed)
    }
    fun checkpoint(practice: Practice?, now: Long) {
        prefs.edit().putLong("elapsed", practice?.elapsed(now) ?: -1L)
            .putString("active_mode",practice?.rhythm?.key).apply()
    }

    val count get() = prefs.getInt("count",0)
    val totalSeconds get() = prefs.getLong("seconds",0L)
    val totalCycles get() = prefs.getInt("all_cycles",0)
    val streak get() = if (prefs.getString("last_day","") in listOf(day(),day(-1))) prefs.getInt("series",0) else 0

    fun week(): List<Int> = (-6..0).map { prefs.getInt("time_"+day(it),0) }

    data class Entry(val at: Long, val name: String, val cycles: Int, val seconds: Int)
    fun recent(): List<Entry> = runCatching {
        val list = JSONArray(prefs.getString("history","[]"))
        List(list.length()) { i ->
            val item = list.getJSONArray(i)
            Entry(item.getLong(0),item.getString(1),item.getInt(2),item.getInt(3))
        }
    }.getOrDefault(emptyList())

    fun complete(practice: Practice) {
        val today = day()
        val seconds = (practice.total/1000L).toInt()
        val next = when (prefs.getString("last_day", "")) {
            today -> streak
            day(-1) -> streak + 1
            else -> 1
        }
        val log = JSONArray()
        val entry = Entry(System.currentTimeMillis(),practice.rhythm.title,practice.cycles,seconds)
        for (item in listOf(entry) + recent().take(29)) {
            log.put(JSONArray().put(item.at).put(item.name).put(item.cycles).put(item.seconds))
        }
        val edit = prefs.edit().putString("history",log.toString()).putLong("elapsed",-1L)
            .remove("active_mode").putInt("count",count+1).putLong("seconds",totalSeconds+seconds)
            .putInt("all_cycles",totalCycles+practice.cycles).putInt("series",next)
            .putString("last_day",today).putInt("time_"+today,prefs.getInt("time_"+today,0)+seconds)
        val keep = (-6..0).map { "time_"+day(it) }.toSet()
        prefs.all.keys.filter { it.startsWith("time_") && it !in keep }.forEach { edit.remove(it) }
        edit.apply()
    }

    fun clearHistory() {
        val edit: SharedPreferences.Editor = prefs.edit()
        listOf("history","count","seconds","all_cycles","series","last_day").forEach { edit.remove(it) }
        prefs.all.keys.filter { it.startsWith("time_") }.forEach { edit.remove(it) }
        edit.apply()
    }

    private companion object {
        val CUSTOM = listOf("custom_inhale","custom_hold_1","custom_exhale","custom_hold_2")
    }
}
