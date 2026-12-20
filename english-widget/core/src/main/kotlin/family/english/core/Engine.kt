package family.english.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

/** 기준 시간대: 기기 설정과 관계없이 항상 한국 시간 */
val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

const val QUESTIONS_PER_DAY = 3
const val QUIZ_DAYS_PER_WEEK = 6
const val WEEK_FULL_SCORE = QUESTIONS_PER_DAY * QUIZ_DAYS_PER_WEEK

/** 시계를 이만큼 넘게 되돌리면 풀기를 잠금 (네트워크 시간 보정 오차 허용) */
const val CLOCK_TOLERANCE_MS = 10 * 60 * 1000L

const val PIN_MAX_FAILURES = 5
const val PIN_LOCK_MS = 5 * 60 * 1000L

fun Instant.seoulDate(): LocalDate = atZone(SEOUL).toLocalDate()
fun Instant.seoulIso(): String = atZone(SEOUL).truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
fun LocalDate.weekMonday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
fun LocalDate.isQuizDay(): Boolean = dayOfWeek != DayOfWeek.SUNDAY

/** 다음 한국 자정(위젯 갱신 예약용) */
fun nextSeoulMidnight(now: Instant): Instant =
    ZonedDateTime.ofInstant(now, SEOUL).toLocalDate().plusDays(1).atStartOfDay(SEOUL).toInstant()

/** 요일 칸 상태 */
enum class DayState {
    /** 앱을 설정하기 전 날짜 (블라인드 아님, 점수 계산에서 제외) */
    NOT_STARTED,
    /** 아직 오지 않은 날 */
    FUTURE,
    /** 오늘, 아직 다 풀지 않음 */
    TODAY,
    /** 3문제 모두 풀었음 */
    DONE,
    /** 지난 날, 일부만 풀었음 (안 푼 문항 0점) */
    PARTIAL,
    /** 지난 날, 하나도 안 풀었음 → 블라인드 */
    BLIND,
}

data class DayStatus(
    val date: LocalDate,
    val state: DayState,
    val answered: Int,
    val correct: Int,
)

data class WeekSummary(
    val monday: LocalDate,
    val days: List<DayStatus>,
    val correct: Int,
    val maxScore: Int,
    val settlement: WeekSettlement?,
)

/** 화면(앱·위젯)에 보여줄 오늘 상태 */
sealed interface TodayView {
    /** 처음 설정 전 */
    data object NeedSetup : TodayView

    /** 단어장 파일을 찾을 수 없음 */
    data class MissingWordbook(val wordbookId: String) : TodayView

    /** 기기 시간이 되돌려져 잠김 */
    data object ClockLocked : TodayView

    /** 오늘 문제를 아직 배정하지 못함 (refresh 전) */
    data object Loading : TodayView

    /** 일요일: 쉬는 날 + 이번 주 결과 */
    data object Rest : TodayView

    data class Question(
        val date: String,
        val index: Int,
        val item: WordItem,
        val isPhrase: Boolean,
        val options: List<String>,
    ) : TodayView

    data class Feedback(
        val date: String,
        val index: Int,
        val item: WordItem,
        val isPhrase: Boolean,
        val chosen: String,
        val correct: Boolean,
        val earned: Int,
        val isLast: Boolean,
    ) : TodayView

    data class Done(val correct: Int) : TodayView
}

data class HomeView(
    val today: TodayView,
    val todayDate: LocalDate,
    val answeredToday: Int,
    val correctToday: Int,
    /** 오늘이 일요일이면 방금 끝난 주, 아니면 이번 주 */
    val week: WeekSummary?,
    val balance: Int,
    val levelTitle: String?,
    /** 단어장을 한 바퀴 다 돌았으면 true (부모에게 교체 안내) */
    val wordbookFinished: Boolean,
    val round: Int,
)

/**
 * 출제·채점·정산 규칙. 상태를 바꾸지 않고 새 상태를 돌려주는 순수 함수만 있다.
 * @param books 단어장 id → 단어장
 */
class Engine(private val books: Map<String, Wordbook>) {

    fun book(id: String): Wordbook? = books[id]

    // ───────────────────────── 시간 잠금 ─────────────────────────

    fun isClockLocked(s: AppState, now: Instant): Boolean =
        now.toEpochMilli() < s.clock.lastSeenEpochMs - CLOCK_TOLERANCE_MS

    /** 부모가 시간 잠금을 해제 (비밀번호 확인 후 호출) */
    fun resetClock(s: AppState, now: Instant): AppState =
        s.copy(clock = ClockGuard(now.toEpochMilli()))

    // ───────────────────────── 설정 ─────────────────────────

    fun setup(s: AppState, now: Instant, wordbook: Wordbook, auth: ParentAuth): AppState =
        s.copy(
            profile = Profile(
                wordbookId = wordbook.id,
                level = wordbook.level,
                levelTitle = wordbook.title,
                startDate = now.seoulDate().toString(),
            ),
            auth = auth,
            clock = ClockGuard(maxOf(s.clock.lastSeenEpochMs, now.toEpochMilli())),
        )

    /** 단어장 교체 (예: 3월 새 학기). 진도는 단어장별로 따로 보관. 시작일은 유지. */
    fun changeWordbook(s: AppState, wordbook: Wordbook): AppState {
        val p = s.profile ?: return s
        return s.copy(profile = p.copy(wordbookId = wordbook.id, level = wordbook.level, levelTitle = wordbook.title))
    }

    fun setRewards(s: AppState, cfg: RewardConfig): AppState {
        require(cfg.perCorrect >= 0 && cfg.attendanceBonus >= 0 && cfg.perfectBonus >= 0) { "금액은 0 이상이어야 합니다" }
        return s.copy(rewards = cfg)
    }

    fun setExchange(s: AppState, items: List<ExchangeItem>): AppState {
        require(items.all { it.name.isNotBlank() && it.cost > 0 }) { "이름과 금액(1원 이상)을 입력해 주세요" }
        return s.copy(exchange = items)
    }

    // ───────────────────────── 매번 호출: 정산 + 오늘 문제 배정 ─────────────────────────

    /**
     * 앱 열기, 위젯 그리기, 자정 알람, 모든 동작 전에 호출.
     * - 시계 잠금이면 아무것도 바꾸지 않음
     * - 정산할 주가 있으면 정산
     * - 오늘이 문제 날이면 오늘 3문제를 배정
     */
    fun refresh(s: AppState, now: Instant): AppState {
        if (isClockLocked(s, now)) return s
        var st = s.copy(clock = ClockGuard(maxOf(s.clock.lastSeenEpochMs, now.toEpochMilli())))
        val profile = st.profile ?: return st
        st = settleDue(st, now)
        val today = now.seoulDate()
        val key = today.toString()
        if (today.isQuizDay() && st.days[key] == null && key >= profile.startDate) {
            st = assignDay(st, today, profile.wordbookId)
        }
        return st
    }

    private fun assignDay(s: AppState, date: LocalDate, wordbookId: String): AppState {
        val book = books[wordbookId] ?: return s
        val pr = s.progress[wordbookId] ?: QueueProgress()
        val w = book.words
        val p = book.phrases
        val ids = listOf(
            w[pr.wordsDone % w.size].id,
            w[(pr.wordsDone + 1) % w.size].id,
            p[pr.phrasesDone % p.size].id,
        )
        val rec = DayRecord(date = date.toString(), wordbookId = wordbookId, itemIds = ids)
        return s.copy(days = s.days + (rec.date to rec))
    }

    // ───────────────────────── 문제 풀기 ─────────────────────────

    /** 보기 4개. 날짜+문항으로 고정해서 섞으므로 다시 그려도 순서가 같다. */
    fun options(item: WordItem, date: String): List<String> {
        val list = (listOf(item.ko) + item.wrong).toMutableList()
        list.shuffle(Random(("$date|${item.id}").hashCode()))
        return list
    }

    /**
     * 답 고르기. 오늘 문제이고, 순서가 맞고, 이전 결과를 확인한 경우에만 받는다.
     * (위젯 두 번 탭, 자정 넘긴 화면에서 탭 등은 무시)
     */
    fun answer(s: AppState, now: Instant, date: String, index: Int, optionIndex: Int): AppState {
        val st = refresh(s, now)
        if (isClockLocked(st, now)) return st
        val today = now.seoulDate().toString()
        if (date != today) return st
        val rec = st.days[today] ?: return st
        if (index !in 0 until QUESTIONS_PER_DAY) return st
        if (rec.answers.size != index || rec.acknowledged != index) return st
        val book = books[rec.wordbookId] ?: return st
        val item = book.item(rec.itemIds[index]) ?: return st
        val opts = options(item, today)
        if (optionIndex !in opts.indices) return st
        val chosen = opts[optionIndex]
        val correct = chosen == item.ko

        val ans = Answer(item.id, item.en, item.ko, chosen, correct, now.seoulIso())
        val newRec = rec.copy(answers = rec.answers + ans)
        val pr = st.progress[rec.wordbookId] ?: QueueProgress()
        val newPr = if (index < 2) pr.copy(wordsDone = pr.wordsDone + 1) else pr.copy(phrasesDone = pr.phrasesDone + 1)

        var out = st.copy(
            days = st.days + (today to newRec),
            progress = st.progress + (rec.wordbookId to newPr),
        )
        if (correct && st.rewards.perCorrect > 0) {
            out = addLedger(out, now, today, LedgerType.CORRECT, st.rewards.perCorrect, "정답: ${item.en}")
        }
        // 토요일 마지막 문제면 여기서 바로 주간 정산
        return settleDue(out, now)
    }

    /** 결과 화면에서 [다음] */
    fun acknowledge(s: AppState, now: Instant, date: String, index: Int): AppState {
        val st = refresh(s, now)
        val today = now.seoulDate().toString()
        if (date != today) return st
        val rec = st.days[today] ?: return st
        if (rec.acknowledged != index || rec.answers.size != index + 1) return st
        return st.copy(days = st.days + (today to rec.copy(acknowledged = index + 1)))
    }

    // ───────────────────────── 주간 현황·정산 ─────────────────────────

    fun dayStatus(s: AppState, date: LocalDate, today: LocalDate): DayStatus {
        val start = s.profile?.startDate?.let(LocalDate::parse) ?: today
        val rec = s.days[date.toString()]
        val answered = rec?.answers?.size ?: 0
        val correct = rec?.answers?.count { it.correct } ?: 0
        val state = when {
            date < start -> DayState.NOT_STARTED
            date > today -> DayState.FUTURE
            answered >= QUESTIONS_PER_DAY -> DayState.DONE
            date == today -> DayState.TODAY
            answered == 0 -> DayState.BLIND
            else -> DayState.PARTIAL
        }
        return DayStatus(date, state, answered, correct)
    }

    fun weekSummary(s: AppState, monday: LocalDate, today: LocalDate): WeekSummary {
        val days = (0 until QUIZ_DAYS_PER_WEEK).map { dayStatus(s, monday.plusDays(it.toLong()), today) }
        val excluded = days.count { it.state == DayState.BLIND || it.state == DayState.NOT_STARTED }
        return WeekSummary(
            monday = monday,
            days = days,
            correct = days.sumOf { it.correct },
            maxScore = WEEK_FULL_SCORE - excluded * QUESTIONS_PER_DAY,
            settlement = s.settlements[monday.toString()],
        )
    }

    /**
     * 정산할 주를 모두 정산 (폰이 꺼져 있던 주까지 따라잡음).
     * 정산 시점: 토요일 3문제를 마쳤을 때 또는 일요일 0시 이후 중 빠른 때.
     */
    fun settleDue(s: AppState, now: Instant): AppState {
        val profile = s.profile ?: return s
        val today = now.seoulDate()
        val start = LocalDate.parse(profile.startDate)
        var st = s
        var monday = start.weekMonday()
        val lastMonday = today.weekMonday()
        while (monday <= lastMonday) {
            val key = monday.toString()
            val saturday = monday.plusDays(5)
            val entirelyBeforeStart = saturday < start // 일요일에 설치한 경우 그 주는 대상 아님
            if (!entirelyBeforeStart && key !in st.settlements) {
                val satDone = (st.days[saturday.toString()]?.answers?.size ?: 0) >= QUESTIONS_PER_DAY
                if (today > saturday || satDone) {
                    st = settleWeek(st, now, monday, today)
                }
            }
            monday = monday.plusWeeks(1)
        }
        return st
    }

    private fun settleWeek(s: AppState, now: Instant, monday: LocalDate, today: LocalDate): AppState {
        val week = weekSummary(s, monday, today)
        val attended = week.days.count { it.state == DayState.DONE }
        val notStarted = week.days.count { it.state == DayState.NOT_STARTED }
        val blind = week.days.count { it.state == DayState.BLIND }
        // 첫 주라도 월요일 전에 설치했으면(시작 전 요일 없음) 보너스 인정
        val attendance = notStarted == 0 && attended == QUIZ_DAYS_PER_WEEK
        val perfect = attendance && week.correct == WEEK_FULL_SCORE
        val first = monday.toString()
        val last = monday.plusDays(5).toString()
        val correctAmount = s.ledger
            .filter { it.type == LedgerType.CORRECT && it.date >= first && it.date <= last }
            .sumOf { it.amount }
        val attBonus = if (attendance) s.rewards.attendanceBonus else 0
        val perfBonus = if (perfect) s.rewards.perfectBonus else 0
        val settlement = WeekSettlement(
            monday = first,
            correct = week.correct,
            maxScore = week.maxScore,
            attendedDays = attended,
            blindDays = blind,
            notStartedDays = notStarted,
            attendance = attendance,
            perfect = perfect,
            correctAmount = correctAmount,
            attendanceBonus = attBonus,
            perfectBonus = perfBonus,
            settledAt = now.seoulIso(),
        )
        var st = s.copy(settlements = s.settlements + (first to settlement))
        val label = "${monday.monthValue}/${monday.dayOfMonth} 주"
        if (attBonus > 0) st = addLedger(st, now, first, LedgerType.ATTENDANCE_BONUS, attBonus, "$label 6일 개근")
        if (perfBonus > 0) st = addLedger(st, now, first, LedgerType.PERFECT_BONUS, perfBonus, "$label 18/18 만점")
        return st
    }

    // ───────────────────────── 적립금 ─────────────────────────

    private fun addLedger(s: AppState, now: Instant, date: String, type: LedgerType, amount: Int, memo: String): AppState {
        val e = LedgerEntry(s.nextLedgerId, now.seoulIso(), date, type, amount, memo)
        return s.copy(ledger = s.ledger + e, nextLedgerId = s.nextLedgerId + 1)
    }

    /** 적립금 사용 (부모 비밀번호 확인 후 호출). 잔액보다 많이 쓸 수 없음. */
    fun spend(s: AppState, now: Instant, amount: Int, memo: String): AppState {
        require(amount > 0) { "사용 금액은 1원 이상이어야 합니다" }
        require(amount <= s.balance) { "잔액이 부족합니다 (잔액 ${s.balance}원)" }
        return addLedger(s, now, now.seoulDate().toString(), LedgerType.SPEND, -amount, memo.ifBlank { "사용" })
    }

    // ───────────────────────── 화면용 요약 ─────────────────────────

    fun view(s: AppState, now: Instant): HomeView {
        val today = now.seoulDate()
        val profile = s.profile
        val rec = s.days[today.toString()]
        val answered = rec?.answers?.size ?: 0
        val correct = rec?.answers?.count { it.correct } ?: 0
        val book = profile?.let { books[it.wordbookId] }
        val pr = profile?.let { s.progress[it.wordbookId] } ?: QueueProgress()
        val finished = book != null && (pr.wordsDone >= book.words.size || pr.phrasesDone >= book.phrases.size)
        val round = if (book == null) 1 else minOf(pr.wordsDone / book.words.size, pr.phrasesDone / book.phrases.size) + 1

        val week = when {
            profile == null -> null
            today.isQuizDay() -> weekSummary(s, today.weekMonday(), today)
            else -> weekSummary(s, today.minusDays(6), today)
        }

        val todayView: TodayView = when {
            profile == null -> TodayView.NeedSetup
            isClockLocked(s, now) -> TodayView.ClockLocked
            !today.isQuizDay() -> TodayView.Rest
            rec == null -> if (book == null) TodayView.MissingWordbook(profile.wordbookId) else TodayView.Loading
            else -> dayView(rec, today.toString(), s.rewards.perCorrect)
        }
        return HomeView(
            today = todayView,
            todayDate = today,
            answeredToday = answered,
            correctToday = correct,
            week = week,
            balance = s.balance,
            levelTitle = profile?.levelTitle,
            wordbookFinished = finished,
            round = round,
        )
    }

    private fun dayView(rec: DayRecord, date: String, perCorrect: Int): TodayView {
        val book = books[rec.wordbookId] ?: return TodayView.MissingWordbook(rec.wordbookId)
        if (rec.acknowledged >= QUESTIONS_PER_DAY) {
            return TodayView.Done(rec.answers.count { it.correct })
        }
        val idx = rec.acknowledged
        val item = book.item(rec.itemIds[idx]) ?: return TodayView.MissingWordbook(rec.wordbookId)
        val isPhrase = idx == 2
        return if (rec.answers.size > idx) {
            val a = rec.answers[idx]
            TodayView.Feedback(
                date = date,
                index = idx,
                item = item,
                isPhrase = isPhrase,
                chosen = a.chosen,
                correct = a.correct,
                earned = if (a.correct) perCorrect else 0,
                isLast = idx == QUESTIONS_PER_DAY - 1,
            )
        } else {
            TodayView.Question(date, idx, item, isPhrase, options(item, date))
        }
    }
}
