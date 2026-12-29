package com.example.breathingapp

import android.Manifest
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.*
import android.view.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {
    internal lateinit var journal: PracticeJournal
    private var practice: Practice? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastCue = -1
    private var lastCheckpoint = -1L
    private var lastSecond = -1L
    private var foreground = false
    private var player: MediaPlayer? = null
    private var request: AudioFocusRequest? = null
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val audioListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change < 0) runOnUiThread { if (practice?.playing == true) freeze() }
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { enabled ->
        journal.reminder = enabled
        DailyReminder.schedule(this)
        if (!enabled) toast("Для напоминаний разрешите уведомления в настройках телефона.")
        if (!isFinishing) showSettings()
    }
    internal fun allowReminder() {
        if (Build.VERSION.SDK_INT >= 33 && !DailyReminder.permitted(this))
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else {
            journal.reminder = true
            DailyReminder.schedule(this)
            showSettings()
        }
    }
    internal fun toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_SHORT).show()

    private lateinit var halo: BreathHaloView
    private lateinit var strip: PhaseStrip
    private lateinit var heading: TextView
    private lateinit var caption: TextView
    private lateinit var numeral: TextView
    private lateinit var prompt: TextView
    private lateinit var details: TextView
    private lateinit var stage: FrameLayout
    private lateinit var start: TextView
    private lateinit var end: TextView
    private lateinit var sound: Glyph
    private lateinit var settings: Glyph
    private lateinit var history: Glyph
    private lateinit var duration: LinearLayout
    private lateinit var mode: LinearLayout
    private lateinit var arrow: Glyph
    private lateinit var length: TextView
    private lateinit var cycles: TextView
    private lateinit var content: LinearLayout
    private lateinit var shell: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var center: LinearLayout
    private lateinit var hint: TextView
    internal val catalog get() = rhythms(journal.custom)
    internal val selected get() = catalog.firstOrNull { it.key == journal.selected } ?: catalog.first()

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { confirmEnd() }
    }
    private val tick = object : Runnable {
        override fun run() {
            val p = practice ?: return
            if (!foreground || !p.playing) return
            val now = SystemClock.elapsedRealtime()
            if (p.elapsed(now) >= p.total) { finishPractice(p); return }
            drawPractice(p,now)
            val cp = p.elapsed(now) / 5000L
            if (cp != lastCheckpoint) { journal.checkpoint(p,now); lastCheckpoint = cp }
            handler.postDelayed(this,if (journal.quietMotion) 90L else 32L)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        journal = PracticeJournal(this)
        practice = journal.restore()
        onBackPressedDispatcher.addCallback(this,back)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        shell = FrameLayout(this).apply { setBackgroundColor(NIGHT) }
        shell.addView(ImageView(this).apply {
            setImageResource(R.drawable.lagoon)
            scaleType = ImageView.ScaleType.CENTER_CROP
        },FrameLayout.LayoutParams(MATCH,MATCH))
        shell.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x33030f19,0x0d051422,0x8803121c.toInt(),0xfc06121c.toInt()))
        },FrameLayout.LayoutParams(MATCH,MATCH))
        scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        shell.addView(scroll, FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER_HORIZONTAL))
        content = column().apply { gravity = Gravity.CENTER_HORIZONTAL }
        scroll.addView(content,FrameLayout.LayoutParams(MATCH,WRAP))
        buildScreen()
        setContentView(shell)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v,insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(i.left,i.top,i.right,i.bottom)
            fitStage()
            insets
        }
        scroll.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> fitStage() }
        if (practice == null) idle() else updateSession()
        if (journal.reminder) DailyReminder.schedule(this)
    }

    private fun fitStage() {
        val density = resources.displayMetrics.density
        val heightDp = (scroll.height - scroll.paddingTop - scroll.paddingBottom) / density
        val widthDp = (scroll.width - scroll.paddingLeft - scroll.paddingRight) / density
        if (heightDp <= 0 || widthDp <= 0) return
        val inset = maxOf(dp(21), ((widthDp - 496) * density / 2).roundToInt())
        val compact = heightDp < 665
        val side = (heightDp - (if (compact) 367 else 414)).coerceIn(192f, minOf(390f,widthDp).coerceAtLeast(192f))
        content.setPadding(inset,dp(if(compact) 6 else 16),inset,dp(if(compact) 12 else 22))
        fitHeading()
        stage.layoutParams = (stage.layoutParams as LinearLayout.LayoutParams).apply {
            width = (side*density).roundToInt()
            height = width
            marginStart = -inset
            marginEnd = -inset
        }
        numeral.textSize = (side*.124f).coerceIn(25f,45f)
        prompt.textSize = (side*.05f).coerceIn(12f,16f)
        center.minimumHeight = (side*density*.32f).roundToInt()
        center.minimumWidth = (side*density*.38f).roundToInt()
        center.layoutParams = (center.layoutParams as FrameLayout.LayoutParams).apply {
            width = (side*density*.40f).roundToInt()
        }
    }

    private fun buildScreen() {
        val bar = line()
        bar.put(Glyph(this,Mark.LEAF,SEA),30,30)
        bar.put(copyText("Дыхание",20f,PAPER,true,Gravity.START),0,WRAP,weight=1f,gap=9)
        history = icon(Mark.STATS,"Моя практика") { showHistory() }
        sound = icon(Mark.SILENT,"Музыка") { setMusic(!journal.music) }
        settings = icon(Mark.SETTINGS,"Настройки") { showSettings() }
        bar.put(history,48,48)
        bar.put(sound,48,48,gap=6)
        bar.put(settings,48,48,gap=6)
        content.put(bar)
        content.put(Space(this),h=5,weight=0.6f)
        hint = copyText("",12f,SEA,true).apply { letterSpacing=.12f }
        content.put(hint,top=12)
        mode = line().apply { gravity = Gravity.CENTER; minimumHeight = dp(48) }
        heading = copyText("",31f,PAPER,true).apply { maxLines = 1 }
        arrow = Glyph(this,Mark.DOWN,SEA)
        mode.put(heading,WRAP,WRAP)
        mode.put(arrow,22,22,gap=6)
        mode.click("Выбрать ритм") { showRhythms() }
        content.put(mode,MATCH,WRAP,top=3)
        caption = copyText("",15f,QUIET)
        content.put(caption,top=2)
        content.put(Space(this),h=3,weight=.4f)
        stage = FrameLayout(this)
        halo = BreathHaloView(this)
        stage.addView(halo, FrameLayout.LayoutParams(MATCH,MATCH))
        center = column().apply { gravity = Gravity.CENTER }
        numeral = copyText("",36f,PAPER).apply {
            typeface = Typeface.create("sans-serif-light",Typeface.NORMAL)
            maxLines = 1
            setAutoSize(10,44)
        }
        prompt = copyText("",14f,SEA,true).apply {
            maxLines = 1
            setAutoSize(10,16)
        }
        center.put(numeral)
        center.put(prompt,top=3)
        stage.addView(center,FrameLayout.LayoutParams(WRAP,WRAP,Gravity.CENTER))
        content.put(stage,260,260)
        content.put(Space(this),h=4,weight=.6f)
        strip = PhaseStrip(this)
        content.put(strip,h=5)
        details = copyText("",14f,QUIET,true)
        content.put(details,top=12)
        content.put(Space(this),h=12,weight=.8f)
        duration = line().apply {
            minimumHeight=dp(56)
            background = surface(tile(0xb2122a34.toInt(),18))
            setPadding(dp(17),dp(9),dp(15),dp(9))
        }
        cycles = copyText("",16f,PAPER,true,Gravity.START)
        duration.put(cycles,0,WRAP,weight=1f)
        length = copyText("",16f,SEA,true)
        duration.put(length,WRAP)
        duration.put(Glyph(this,Mark.DOWN,QUIET),18,18,gap=9)
        duration.click("Длительность") { showDuration() }
        content.put(duration)
        val buttons = line()
        start = action("Начать",true) { toggle() }
        end = action("Завершить") { confirmEnd() }
        buttons.put(start,0,WRAP,weight=1f)
        buttons.put(end,0,WRAP,weight=1f,gap=10)
        content.put(buttons,top=14)
    }

    private fun TextView.setAutoSize(min: Int, max: Int) {
        if (Build.VERSION.SDK_INT>=26) setAutoSizeTextTypeUniformWithConfiguration(min,max,1,android.util.TypedValue.COMPLEX_UNIT_SP)
    }

    // Measure the new title independently of the previous rhythm's layout.
    private fun fitHeading() {
        val available = scroll.width - scroll.paddingLeft - scroll.paddingRight -
            content.paddingLeft - content.paddingRight - (if (arrow.visibility == View.VISIBLE) dp(28) else 0) - dp(4)
        if (available <= 0 || heading.text.isEmpty()) return
        val unit = android.util.TypedValue
            .applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 31f, resources.displayMetrics)
        val metrics = android.text.TextPaint(heading.paint).apply { textSize = unit }
        val width = metrics.measureText(heading.text.toString()).coerceAtLeast(1f)
        heading.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, unit * minOf(1f, available / width))
    }

    private fun active(on: Boolean) {
        back.isEnabled = on
        duration.visibility = if (on) View.GONE else View.VISIBLE
        end.visibility = if (on) View.VISIBLE else View.GONE
        for (v in listOf(arrow,settings,history)) v.visibility = if (on) View.GONE else View.VISIBLE
        mode.isClickable = !on
        mode.isFocusable = !on
        mode.contentDescription = if (on) null else "Выбрать ритм"
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    internal fun idle() {
        active(false)
        val pattern=selected
        val total = pattern.cycle*journal.cycles
        hint.text = "РИТМ"
        heading.text = pattern.title
        fitHeading()
        caption.text = pattern.description
        strip.display(pattern,-1,0f)
        details.text = pattern.phases.joinToString("   ·   ") { "${it.breath.title} ${it.seconds}" }
        cycles.text = cyclesText(journal.cycles)
        length.text = clockText(total)
        numeral.text = pattern.signature.replace(" · ","·")
        prompt.text = "секунды"
        halo.show(.76f,0f,false,true,journal.quietMotion)
        start.text = "Начать"
        soundIcon()
    }
    private fun toggle() {
        if (practice?.playing == true) { freeze(); return }
        val p = practice ?: Practice(selected,journal.cycles).also {
            practice=it
            lastCue=-1
        }
        p.resume(SystemClock.elapsedRealtime())
        lastCheckpoint = -1
        lastSecond = -1
        updateSession()
        handler.removeCallbacks(tick)
        tick.run()
        playMusic()
    }
    private fun updateSession() {
        val p = practice ?: return
        active(true)
        if (!p.playing) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        start.text = if (p.playing) "Пауза" else "Дальше"
        heading.text = if (p.playing) p.rhythm.title else "На паузе"
        fitHeading()
        caption.text = if (p.playing) p.rhythm.signature else p.rhythm.title
        soundIcon()
        lastSecond=-1
        drawPractice(p,SystemClock.elapsedRealtime())
    }
    private fun drawPractice(p: Practice, now: Long) {
        val frame = p.frame(now)
        val cue = frame.cycle*10+frame.index
        if (p.playing && lastCue != cue) {
            if (journal.vibration) {
                @Suppress("DEPRECATION")
                val motor = getSystemService(Vibrator::class.java)
                if (Build.VERSION.SDK_INT >= 26) motor.vibrate(VibrationEffect.createOneShot(36,105))
                else @Suppress("DEPRECATION") motor.vibrate(36L)
            }
            lastCue = cue
        }
        val sec = (frame.remaining+999L)/1000L
        if (lastSecond != sec) {
            lastSecond=sec
            hint.text = "ЦИКЛ ${frame.cycle+1} ИЗ ${p.cycles}"
            numeral.text = ((frame.phaseLeft+999L)/1000L).toString()
            prompt.text = frame.phase.breath.title
            details.text = "${frame.phase.breath.title}  ·  ${frame.phase.seconds} с      Осталось  ${clockText(frame.remaining)}"
        }
        strip.display(p.rhythm,frame.index,frame.fraction)
        halo.show(frame.expansion,frame.fraction,p.playing,false,journal.quietMotion)
    }
    private fun freeze() {
        val p = practice ?: return
        if (!p.playing) return
        handler.removeCallbacks(tick)
        val now = SystemClock.elapsedRealtime()
        p.pause(now)
        stopMusic()
        if (p.elapsed(now) >= p.total) { finishPractice(p); return }
        journal.checkpoint(p,now)
        updateSession()
    }
    private fun confirmEnd() {
        freeze()
        if (practice == null) return
        confirm("Закончить раньше?","Этот сеанс не попадёт в статистику.","Завершить") {
            practice=null
            journal.checkpoint(null,0L)
            idle()
        }
    }
    private fun finishPractice(p: Practice) {
        if (practice !== p) return
        handler.removeCallbacks(tick)
        stopMusic()
        practice = null
        journal.complete(p)
        idle()
        if (foreground && !isFinishing) showFinished(p)
    }
    internal fun setMusic(enabled: Boolean) {
        journal.music = enabled
        soundIcon()
        if (enabled) {
            if (practice?.playing == true) playMusic() else toast("Музыка включится с началом практики")
        } else stopMusic()
    }
    private fun soundIcon() {
        sound.mark = if (journal.music) Mark.SOUND else Mark.SILENT
        sound.contentDescription = if (journal.music) "Выключить музыку" else "Включить музыку"
        sound.tint = if (journal.music) SEA else PAPER
        sound.invalidate()
    }
    @Suppress("DEPRECATION")
    private fun playMusic() {
        if (!journal.music || player != null || practice?.playing != true || !foreground) return
        val result = if (Build.VERSION.SDK_INT >= 26) {
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setOnAudioFocusChangeListener(audioListener).build()
            request=focus
            audio.requestAudioFocus(focus)
        } else audio.requestAudioFocus(audioListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            request = null
            toast("Звук занят другим приложением")
            return
        }
        try {
            player = checkNotNull(MediaPlayer.create(this,R.raw.background_music))
            player?.apply { isLooping=true; setVolume(.32f,.32f); start() }
        } catch (_: Exception) { stopMusic(); toast("Не удалось включить музыку") }
    }
    @Suppress("DEPRECATION")
    private fun stopMusic() {
        player?.release()
        player = null
        if (Build.VERSION.SDK_INT >= 26) request?.let { audio.abandonAudioFocusRequest(it) }
        else audio.abandonAudioFocus(audioListener)
        request = null
    }
    override fun onResume() { super.onResume(); foreground=true }
    override fun onPause() { foreground=false; freeze(); super.onPause() }
    override fun onDestroy() { handler.removeCallbacks(tick); stopMusic(); super.onDestroy() }
}
