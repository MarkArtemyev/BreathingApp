package com.example.breathingapp

import kotlin.math.PI
import kotlin.math.cos

/** A zero-length rest is omitted. All times and animation samples come from this same timeline. */
enum class Breath(val title: String, val from: Float, val to: Float) {
    IN("Вдох", 0f, 1f),
    HOLD("Задержка", 1f, 1f),
    OUT("Выдох", 1f, 0f),
    REST("Пауза", 0f, 0f)
}

data class Phase(val breath: Breath, val seconds: Int) {
    val duration get() = 1000L * seconds
}

data class Rhythm(
    val key: String,
    val title: String,
    val description: String,
    val counts: List<Int>
) {
    init {
        require(counts.size == 4)
        require(counts[0] in 1..60 && counts[2] in 1..60 && counts.all { it in 0..60 })
    }

    val phases = Breath.entries.mapIndexedNotNull { i, breath ->
        counts[i].takeIf { it > 0 }?.let { Phase(breath, it) }
    }
    val cycle = phases.sumOf { it.duration }
    val signature = phases.joinToString(" · ") { it.seconds.toString() }
}

fun rhythms(custom: List<Int>) = listOf(
    Rhythm("wave", "Волна", "Плавный ритм без задержек", listOf(4, 0, 6, 0)),
    Rhythm("relax", "Вечер", "Вдох, задержка и длинный выдох", listOf(4, 7, 8, 0)),
    Rhythm("box", "Квадрат", "Четыре равные фазы", listOf(4, 4, 4, 4)),
    Rhythm("dragon", "Дыхание дракона", "Вдох носом, пауза и выдох ртом", listOf(3, 1, 6, 0)),
    Rhythm("flow", "Поток", "Короткая пауза перед выдохом", listOf(5, 2, 7, 0)),
    Rhythm("calm", "Тишина", "Спокойный темп с паузой в секунду", listOf(4, 1, 6, 0)),
    Rhythm("power", "Импульс", "Удлинённый вдох и короткий выдох", listOf(6, 2, 4, 0)),
    Rhythm("own", "Свой ритм", "Длительность каждой фазы", custom)
)

data class PracticeFrame(
    val cycle: Int,
    val index: Int,
    val phase: Phase,
    val phaseLeft: Long,
    val remaining: Long,
    val fraction: Float,
    val expansion: Float
) {
    val finished get() = remaining == 0L
}

class Practice(val rhythm: Rhythm, val cycles: Int, restored: Long = 0L) {
    init { require(cycles in 1..30) }
    val total = rhythm.cycle * cycles
    private var spent = restored.coerceIn(0L, total)
    private var start: Long? = null
    val playing get() = start != null

    fun elapsed(now: Long): Long =
        (spent + (start?.let { (now - it).coerceAtLeast(0L) } ?: 0L)).coerceAtMost(total)

    fun resume(now: Long) {
        if (!playing && spent < total) start = now
    }

    fun pause(now: Long) {
        spent = elapsed(now)
        start = null
    }

    fun frame(now: Long): PracticeFrame {
        val time = elapsed(now)
        val cycle = (time / rhythm.cycle).toInt().coerceAtMost(cycles - 1)
        var offset = time - cycle * rhythm.cycle
        for ((index, phase) in rhythm.phases.withIndex()) {
            if (offset < phase.duration || index == rhythm.phases.lastIndex) {
                val part = offset.toFloat() / phase.duration
                val ease = ((1.0 - cos(part * PI)) / 2.0).toFloat()
                val size = phase.breath.from + (phase.breath.to - phase.breath.from) * ease
                return PracticeFrame(cycle, index, phase, phase.duration - offset, total - time, part, size)
            }
            offset -= phase.duration
        }
        error("Empty rhythm")
    }
}

fun clockText(ms: Long): String {
    val secs = (ms.coerceAtLeast(0L) + 999L) / 1000L
    return "${secs / 60}:${(secs % 60).toString().padStart(2, '0')}"
}

fun cyclesText(n: Int): String = "$n " + when {
    n in 11..14 -> "циклов"
    n % 10 == 1 -> "цикл"
    n % 10 in 2..4 -> "цикла"
    else -> "циклов"
}
