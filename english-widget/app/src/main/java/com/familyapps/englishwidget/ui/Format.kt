package com.familyapps.englishwidget.ui

import family.english.core.DayState
import family.english.core.DayStatus
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/** 화면·위젯 공통 표시 문구 */
object Fmt {
    private val number = NumberFormat.getNumberInstance(Locale.KOREA)

    fun won(amount: Int): String = number.format(amount) + "원"

    fun signedWon(amount: Int): String = (if (amount > 0) "+" else "") + won(amount)

    val WEEKDAYS = listOf("월", "화", "수", "목", "금", "토")

    fun weekday(date: LocalDate): String = "월화수목금토일"[date.dayOfWeek.value - 1].toString()

    fun monthDay(date: LocalDate): String = "${date.monthValue}/${date.dayOfMonth}"

    /** 요일 칸 아래 표시: ✓3, 1/3, 🔒, - 등 */
    fun dayMark(d: DayStatus): String = when (d.state) {
        DayState.DONE -> "✓${d.correct}"
        DayState.PARTIAL -> "${d.correct}/3"
        DayState.BLIND -> "🔒"
        DayState.TODAY -> if (d.answered > 0) "${d.answered}/3" else "오늘"
        DayState.FUTURE -> "·"
        DayState.NOT_STARTED -> "-"
    }

    fun questionLabel(index: Int, isPhrase: Boolean): String =
        "${index + 1}/3 · " + if (isPhrase) "표현" else "단어"
}
