package com.example.breathingapp

import android.app.TimePickerDialog
import android.graphics.Color
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun MainActivity.sheet(title: String, body: LinearLayout.(BottomSheetDialog) -> Unit) {
    val dialog = BottomSheetDialog(this)
    val scroll = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        background = tile(0xff102431.toInt(),28)
    }
    val box = column().apply { setPadding(dp(21),dp(12),dp(21),dp(30)) }
    box.put(View(this).apply { background = tile(0x50bed3da,2,0) },38,4)
    (box.getChildAt(0).layoutParams as LinearLayout.LayoutParams).gravity = Gravity.CENTER_HORIZONTAL
    box.put(copyText(title,24f,PAPER,true,Gravity.START),top=19)
    box.body(dialog)
    scroll.addView(box)
    dialog.setContentView(scroll)
    dialog.setOnShowListener {
        (scroll.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)
        dialog.behavior.apply {
            skipCollapsed=true
            state=BottomSheetBehavior.STATE_EXPANDED
        }
    }
    dialog.show()
}

private fun MainActivity.option(label: String, desc: String, checked: Boolean = false, run: () -> Unit) =
    line().apply {
        minimumHeight = dp(59)
        setPadding(dp(14),dp(11),dp(14),dp(11))
        background = surface(if (checked) tile(0x3323b8a3,18,0x8098f2d9.toInt()) else tile(GLASS,18))
        val texts = column()
        texts.put(copyText(label,16f,if (checked) SEA else PAPER,true,Gravity.START))
        if (desc.isNotEmpty()) texts.put(copyText(desc,13f,QUIET,false,Gravity.START),top=4)
        put(texts,0,WRAP,weight=1f)
        put(Glyph(this@option,if (checked) Mark.TICK else Mark.DOWN,if (checked) SEA else QUIET)
            .apply { if (!checked) rotation=-90f },21,21,gap=10)
        click(label,run)
    }

internal fun MainActivity.showRhythms() = sheet("Выбрать ритм") { dialog ->
    put(copyText("Выберите комфортный темп. Можно дышать без задержек.",14f,QUIET,false,Gravity.START),top=9)
    for (rhythm in catalog) {
        put(option(rhythm.title,rhythm.signature + "   /   " + rhythm.description,
            rhythm.key == journal.selected) {
            dialog.dismiss()
            if (rhythm.key == "own") editCustom() else { journal.selected = rhythm.key; idle() }
        },top=8)
    }
}

private fun MainActivity.counterRow(label: String, initial: Int, min: Int, max: Int,
                                    suffix: String, change: (Int) -> Unit): LinearLayout {
    var n = initial
    val value = copyText("$n$suffix",17f,SEA,true)
    val row = line()
    row.put(copyText(label,15f,PAPER,true,Gravity.START),0,WRAP,weight=1f)
    fun control(delta: Int, description: String) = copyText(if(delta<0) "−" else "+",24f,PAPER).apply {
        background=surface(tile(GLASS,24))
        click("$description · $label") {
            n = (n+delta).coerceIn(min,max)
            value.text = "$n$suffix"
            change(n)
        }
    }
    row.put(control(-1,"Уменьшить"),48,48)
    row.put(value,58,48)
    row.put(control(1,"Увеличить"),48,48)
    return row
}

private fun MainActivity.editCustom() = sheet("Свой ритм") { dialog ->
    val counts = journal.custom.toMutableList()
    val summary = copyText("",16f,SEA,true)
    fun update() { summary.text = "Один цикл  ·  ${counts.sum()} с" }
    put(copyText("Время в секундах. Ноль убирает паузу.",14f,QUIET,false,Gravity.START),top=10)
    for ((i,title) in listOf("Вдох","После вдоха","Выдох","После выдоха").withIndex()) {
        put(counterRow(title,counts[i],if(i%2==0) 1 else 0,60,"") {
            counts[i]=it
            update()
        },top=13)
    }
    update()
    put(summary,top=19)
    put(action("Сохранить",true) {
        journal.custom=counts
        journal.selected="own"
        dialog.dismiss()
        idle()
    },top=22)
}

internal fun MainActivity.showDuration() = sheet("Длительность") { dialog ->
    var chosen = journal.cycles
    val total = copyText("",37f,SEA,true)
    val opts = line()
    val wrap=column()
    fun set(n: Int) {
        chosen=n
        total.text = clockText(n*selected.cycle)
        for (i in 0 until opts.childCount) {
            val child=opts.getChildAt(i) as TextView
            child.background=surface(if (child.tag == n) tile(0x3323b8a3,16,SEA) else tile(GLASS,16))
            child.setTextColor(if (child.tag==n) SEA else PAPER)
        }
    }
    fun row(n: Int) {
        wrap.removeAllViews()
        wrap.put(counterRow("Циклы",n,1,30,"",::set))
        set(n)
    }
    put(total,top=20)
    put(copyText("${selected.title}  ·  ${selected.cycle / 1000L} с за цикл",14f,QUIET),top=6)
    for (n in listOf(1,3,6,10)) {
        opts.put(copyText(n.toString(),18f,PAPER,true).apply {
            tag=n
            click(cyclesText(n)) { row(n) }
        },0,50,weight=1f,gap=if(n==1) 0 else 9)
    }
    put(opts,top=24)
    put(wrap,top=18)
    row(chosen)
    put(action("Готово",true) {
        journal.cycles=chosen
        idle()
        dialog.dismiss()
    },top=24)
}

internal fun MainActivity.showSettings(): Unit = sheet("Настройки") { dialog ->
    fun setting(title: String, sub: String, enabled: Boolean, change: (Boolean) -> Unit) {
        val row = line().apply { minimumHeight = dp(66) }
        val texts=column()
        texts.put(copyText(title,16f,PAPER,true,Gravity.START))
        texts.put(copyText(sub,13f,QUIET,false,Gravity.START),top=4)
        val control = androidx.appcompat.widget.SwitchCompat(this@showSettings).apply {
            isChecked=enabled
            contentDescription=title
            setOnCheckedChangeListener { _,checked -> change(checked) }
        }
        row.put(texts,0,WRAP,weight=1f)
        row.put(control,WRAP,48,gap=10)
        row.click { control.toggle() }
        put(row,top=10)
    }
    setting("Музыка","Только во время практики",journal.music) { setMusic(it) }
    setting("Вибрация","При смене фазы",journal.vibration) { journal.vibration=it }
    setting("Меньше движения","Неподвижный цветок",journal.quietMotion) { journal.quietMotion=it;idle() }
    setting("Напоминание","Раз в день, время приблизительное",journal.reminder && DailyReminder.permitted(this@showSettings)) {
        dialog.dismiss()
        if (it) allowReminder() else {
            journal.reminder=false
            DailyReminder.schedule(this@showSettings)
            showSettings()
        }
    }
    if (journal.reminder && DailyReminder.permitted(this@showSettings)) {
        put(option("Время напоминания",String.format(Locale.ROOT,"%02d:%02d",journal.minute/60,journal.minute%60)) {
            dialog.dismiss()
            val picker=TimePickerDialog(this@showSettings, { _,h,m ->
                journal.minute=60*h+m
                DailyReminder.schedule(this@showSettings)
                showSettings()
            },journal.minute/60,journal.minute%60,true)
            picker.setOnCancelListener { showSettings() }
            picker.show()
        },top=10)
    }
    put(copyText("Подберите удобный ритм без усилия. Если стало некомфортно, остановитесь и дышите как обычно.",14f,QUIET,false,Gravity.START),top=20)
    put(action("Готово",true) { dialog.dismiss() },top=20)
}

internal fun MainActivity.showFinished(p: Practice) = sheet("Практика завершена") { dialog ->
    put(copyText(p.rhythm.title,18f,QUIET),top=28)
    put(copyText(clockText(p.total),43f,SEA,true),top=10)
    put(copyText(cyclesText(p.cycles),16f,PAPER),top=4)
    put(action("Готово",true) { dialog.dismiss() },top=28)
}

internal fun MainActivity.confirm(title: String, body: String, button: String, yes: () -> Unit) {
    AlertDialog.Builder(this).setTitle(title).setMessage(body)
        .setNegativeButton("Отмена",null).setPositiveButton(button) { _,_ -> yes() }.show()
}

internal fun MainActivity.showHistory() = sheet("Моя практика") { dialog ->
    val history=journal.recent()
    if (history.isEmpty()) {
        put(copyText("Здесь появятся ваши занятия за неделю и история завершённых практик.",16f,QUIET,false,Gravity.START),top=20)
        put(action("К практике",true) { dialog.dismiss() },top=20)
    } else {
        val week=journal.week()
        val high=(week.maxOrNull() ?: 0).coerceAtLeast(1)
        put(copyText("За 7 дней   ·   ${clockText(week.sum()*1000L)}",17f,SEA,true,Gravity.START),top=21)
        val chart=line()
        for ((i,seconds) in week.withIndex()) {
            val cal=Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR,i-6) }
            val dow=SimpleDateFormat("EE",Locale.forLanguageTag("ru")).format(cal.time)
            val bar=column().apply { gravity=Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM }
            bar.contentDescription="$dow, ${clockText(seconds*1000L)}"
            bar.put(View(this@showHistory).apply {
                background=tile(if(seconds==0) 0xff425462.toInt() else if(i==6) GOLD else SEA,8,0)
            },16,4+70*seconds/high)
            bar.put(copyText(dow,12f,QUIET),top=8)
            chart.put(bar,0,108,weight=1f)
        }
        put(chart)
        put(copyText("Всего занятий  ·  ${journal.count}     Время  ·  ${clockText(journal.totalSeconds*1000L)}",15f,PAPER,true,Gravity.START),top=20)
        put(copyText("${cyclesText(journal.totalCycles)}   ·   Дней подряд  ${journal.streak}",14f,QUIET,false,Gravity.START),top=6)
        put(copyText("Последние занятия",18f,PAPER,true,Gravity.START),top=25)
        val stamp=SimpleDateFormat("d MMMM, HH:mm",Locale.forLanguageTag("ru"))
        for (entry in history) {
            val row=line()
            val meta=column()
            meta.put(copyText(entry.name,16f,PAPER,true,Gravity.START))
            meta.put(copyText(stamp.format(Date(entry.at))+"   ·   "+cyclesText(entry.cycles),13f,QUIET,false,Gravity.START),top=4)
            row.put(meta,0,WRAP,weight=1f)
            row.put(copyText(clockText(entry.seconds*1000L),17f,SEA,true),WRAP)
            put(row,top=18)
        }
        put(action("Очистить историю") {
            confirm("Удалить историю?","Удалятся все записи и итоги. Ритмы и настройки сохранятся.","Удалить") {
                journal.clearHistory()
                dialog.dismiss()
            }
        },top=25)
    }
}
