package family.english.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

/** 2026-12-21(월) ~ 2026-12-26(토), 12-27(일) 기준 시나리오 테스트 */
class EngineTest {

    private val book = Wordbook(
        id = "test-book", level = 1, title = "테스트",
        words = (1..10).map { WordItem("l1-w-%03d".format(it), "w$it", "뜻$it", listOf("오$it-a", "오$it-b", "오$it-c"), example = "w$it") },
        phrases = (1..5).map { WordItem("l1-p-%03d".format(it), "p$it", "표현$it", listOf("틀$it-a", "틀$it-b", "틀$it-c"), example = "p$it") },
    )
    private val engine = Engine(mapOf(book.id to book))
    private val auth = ParentLock.create("1234", "AAAAA-BBBBB", iterations = 1000)

    private fun at(s: String): Instant = LocalDateTime.parse(s).atZone(SEOUL).toInstant()

    private fun setupOn(time: String): AppState = engine.refresh(engine.setup(AppState(), at(time), book, auth), at(time))

    /** 오늘 문제를 정답(또는 오답)으로 n개 풀고 [다음]까지 누름 */
    private fun solve(s0: AppState, time: String, n: Int = 3, correct: (Int) -> Boolean = { true }): AppState {
        val now = at(time)
        var s = engine.refresh(s0, now)
        val date = now.seoulDate().toString()
        repeat(n) {
            val v = engine.view(s, now).today
            assertIs<TodayView.Question>(v, "문제 화면이어야 함: $v")
            val right = v.options.indexOf(v.item.ko)
            val pick = if (correct(v.index)) right else (right + 1) % 4
            s = engine.answer(s, now, date, v.index, pick)
            s = engine.acknowledge(s, now, date, v.index)
        }
        return s
    }

    private fun todayItems(s: AppState, date: String) = s.days.getValue(date).itemIds

    @Test
    fun `만점 개근 주는 5000원`() {
        var s = setupOn("2026-12-21T07:00")
        for (d in 21..26) s = solve(s, "2026-12-${d}T18:00")
        val set = assertNotNull(s.settlements["2026-12-21"], "토요일 완료 즉시 정산")
        assertEquals(18, set.correct)
        assertTrue(set.attendance && set.perfect)
        assertEquals(3600, set.correctAmount)
        assertEquals(5000, s.balance)
        // 일요일에 다시 열어도 중복 정산 없음
        s = engine.refresh(s, at("2026-12-27T10:00"))
        assertEquals(5000, s.balance)
        val v = engine.view(s, at("2026-12-27T10:00"))
        assertEquals(TodayView.Rest, v.today)
        assertEquals(LocalDate.parse("2026-12-21"), v.week!!.monday)
    }

    @Test
    fun `놓친 날은 블라인드, 진도는 다음 날로 밀림`() {
        var s = setupOn("2026-12-21T07:00")
        s = solve(s, "2026-12-21T18:00")
        s = solve(s, "2026-12-22T18:00")
        // 수요일(23일)은 앱을 아예 열지 않음
        s = engine.refresh(s, at("2026-12-24T08:00"))
        assertEquals(listOf("l1-w-005", "l1-w-006", "l1-p-003"), todayItems(s, "2026-12-24"))
        s = solve(s, "2026-12-24T18:00")
        s = solve(s, "2026-12-25T18:00")
        s = solve(s, "2026-12-26T18:00")
        val week = engine.weekSummary(s, LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-27"))
        assertEquals(DayState.BLIND, week.days[2].state)
        assertEquals(15, week.maxScore)
        assertEquals(15, week.correct)
        val set = s.settlements.getValue("2026-12-21")
        assertFalse(set.attendance)
        assertFalse(set.perfect)
        assertEquals(15 * 200, s.balance)
    }

    @Test
    fun `일부만 푼 날은 미완료, 안 푼 문항은 다음 날 앞쪽으로`() {
        var s = setupOn("2026-12-21T07:00")
        s = solve(s, "2026-12-21T18:00", n = 1)
        s = engine.refresh(s, at("2026-12-22T08:00"))
        // 월: w1,w2,p1 중 w1만 풀었음 → 화: w2,w3,p1
        assertEquals(listOf("l1-w-002", "l1-w-003", "l1-p-001"), todayItems(s, "2026-12-22"))
        val st = engine.dayStatus(s, LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-22"))
        assertEquals(DayState.PARTIAL, st.state)
        val week = engine.weekSummary(s, LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-22"))
        assertEquals(18, week.maxScore, "미완료는 블라인드가 아니라 최대 점수는 그대로")
    }

    @Test
    fun `토요일을 놓치면 일요일 0시 이후 정산`() {
        var s = setupOn("2026-12-21T07:00")
        for (d in 21..25) s = solve(s, "2026-12-${d}T18:00")
        s = engine.refresh(s, at("2026-12-26T23:59"))
        assertNull(s.settlements["2026-12-21"], "토요일 밤에는 아직 정산 전")
        s = engine.refresh(s, at("2026-12-27T00:00:30"))
        val set = assertNotNull(s.settlements["2026-12-21"])
        assertEquals(15, set.correct)
        assertEquals(1, set.blindDays)
        assertFalse(set.attendance)
    }

    @Test
    fun `주 중간 설치는 첫 주 보너스 없음`() {
        var s = setupOn("2026-12-23T07:00") // 수요일 설치
        for (d in 23..26) s = solve(s, "2026-12-${d}T18:00")
        val set = s.settlements.getValue("2026-12-21")
        assertEquals(2, set.notStartedDays)
        assertEquals(12, set.maxScore)
        assertFalse(set.attendance)
        assertEquals(12 * 200, s.balance)
    }

    @Test
    fun `월요일 설치는 첫 주도 보너스 인정`() {
        var s = setupOn("2026-12-21T20:00") // 월요일 저녁 설치
        for (d in 21..26) s = solve(s, "2026-12-${d}T21:00")
        assertTrue(s.settlements.getValue("2026-12-21").perfect)
        assertEquals(5000, s.balance)
    }

    @Test
    fun `일요일 설치는 다음 주부터, 지난 주는 정산 대상 아님`() {
        var s = setupOn("2026-12-20T15:00") // 일요일
        assertTrue(s.settlements.isEmpty())
        assertEquals(TodayView.Rest, engine.view(s, at("2026-12-20T15:00")).today)
        for (d in 21..26) s = solve(s, "2026-12-${d}T18:00")
        assertNull(s.settlements["2026-12-14"])
        assertTrue(s.settlements.getValue("2026-12-21").attendance)
    }

    @Test
    fun `폰을 오래 안 켜도 밀린 주를 모두 정산`() {
        var s = setupOn("2026-12-21T07:00")
        s = solve(s, "2026-12-21T18:00")
        s = engine.refresh(s, at("2027-01-13T09:00")) // 3주 뒤 수요일
        assertEquals(setOf("2026-12-21", "2026-12-28", "2027-01-04"), s.settlements.keys)
        assertEquals(0, s.settlements.getValue("2027-01-04").correct)
        assertEquals(0, s.settlements.getValue("2027-01-04").maxScore)
        // 진도는 그대로 이어짐
        assertEquals(listOf("l1-w-003", "l1-w-004", "l1-p-002"), todayItems(s, "2027-01-13"))
    }

    @Test
    fun `중복 탭, 지난 날짜, 확인 전 다음 문제는 무시`() {
        var s = setupOn("2026-12-21T07:00")
        val now = at("2026-12-21T18:00")
        val v = engine.view(s, now).today as TodayView.Question
        val right = v.options.indexOf(v.item.ko)
        s = engine.answer(s, now, "2026-12-21", 0, right)
        val once = s
        s = engine.answer(s, now, "2026-12-21", 0, right) // 같은 문제 다시
        s = engine.answer(s, now, "2026-12-21", 1, right) // [다음] 안 누르고 다음 문제
        assertEquals(once, s)
        assertEquals(200, s.balance)
        // 자정 지난 뒤 어제 화면에서 탭
        val next = at("2026-12-22T00:10")
        val s2 = engine.answer(engine.acknowledge(s, now, "2026-12-21", 0), next, "2026-12-21", 1, 0)
        assertEquals(1, s2.days.getValue("2026-12-21").answers.size)
    }

    @Test
    fun `오답이면 적립 없음, 결과 화면에 정답 표시`() {
        var s = setupOn("2026-12-21T07:00")
        val now = at("2026-12-21T18:00")
        val q = engine.view(s, now).today as TodayView.Question
        val wrong = (q.options.indexOf(q.item.ko) + 1) % 4
        s = engine.answer(s, now, q.date, 0, wrong)
        val f = engine.view(s, now).today as TodayView.Feedback
        assertFalse(f.correct)
        assertEquals(q.options[wrong], f.chosen)
        assertEquals(0, s.balance)
    }

    @Test
    fun `보기는 정답 포함 4개, 날짜별로 고정`() {
        val item = book.words[0]
        val a = engine.options(item, "2026-12-21")
        assertEquals(4, a.size)
        assertTrue(item.ko in a)
        assertEquals(a, engine.options(item, "2026-12-21"))
        val positions = (1..28).map { engine.options(item, "2027-02-%02d".format(it)).indexOf(item.ko) }.toSet()
        assertTrue(positions.size >= 3, "정답 위치가 고르게 섞여야 함: $positions")
    }

    @Test
    fun `시계를 되돌리면 잠기고 부모가 해제`() {
        var s = setupOn("2026-12-21T07:00")
        s = engine.refresh(s, at("2026-12-22T09:00"))
        val back = at("2026-12-21T09:00")
        s = engine.refresh(s, back)
        assertEquals(TodayView.ClockLocked, engine.view(s, back).today)
        s = engine.resetClock(s, back)
        s = engine.refresh(s, back)
        assertIs<TodayView.Question>(engine.view(s, back).today)
    }

    @Test
    fun `단어장을 다 돌면 처음부터 반복하고 안내`() {
        var s = setupOn("2026-12-21T07:00")
        var day = LocalDate.parse("2026-12-21")
        var solvedDays = 0
        while (solvedDays < 5) { // 5일 = 단어 10개, 표현 5개
            if (day.isQuizDay()) { s = solve(s, "${day}T18:00"); solvedDays++ }
            day = day.plusDays(1)
        }
        while (!day.isQuizDay()) day = day.plusDays(1)
        s = engine.refresh(s, at("${day}T08:00"))
        assertEquals(listOf("l1-w-001", "l1-w-002", "l1-p-001"), todayItems(s, day.toString()))
        val v = engine.view(s, at("${day}T08:00"))
        assertTrue(v.wordbookFinished)
        assertEquals(2, v.round)
    }

    @Test
    fun `적립금 사용과 잔액 부족`() {
        var s = setupOn("2026-12-21T07:00")
        s = solve(s, "2026-12-21T18:00")
        assertEquals(600, s.balance)
        assertFailsWith<IllegalArgumentException> { engine.spend(s, at("2026-12-21T19:00"), 700, "게임") }
        s = engine.spend(s, at("2026-12-21T19:00"), 500, "게임 30분")
        assertEquals(100, s.balance)
        assertEquals(LedgerType.SPEND, s.ledger.last().type)
        assertEquals(-500, s.ledger.last().amount)
    }

    @Test
    fun `금액 변경은 이후 적립분부터`() {
        var s = setupOn("2026-12-21T07:00")
        s = solve(s, "2026-12-21T18:00")
        s = engine.setRewards(s, RewardConfig(perCorrect = 300, attendanceBonus = 1000, perfectBonus = 1000))
        for (d in 22..26) s = solve(s, "2026-12-${d}T18:00")
        val set = s.settlements.getValue("2026-12-21")
        assertEquals(3 * 200 + 15 * 300, set.correctAmount)
        assertEquals(3 * 200 + 15 * 300 + 2000, s.balance)
    }

    @Test
    fun `단어장 교체 시 진도는 단어장별로 따로`() {
        val book2 = book.copy(id = "next-book", title = "다음 단어장")
        val eng = Engine(mapOf(book.id to book, book2.id to book2))
        var s = eng.refresh(eng.setup(AppState(), at("2026-12-21T07:00"), book, auth), at("2026-12-21T07:00"))
        s = eng.changeWordbook(s, book2)
        s = eng.refresh(s, at("2026-12-22T07:00"))
        assertEquals("next-book", s.days.getValue("2026-12-22").wordbookId)
        assertEquals("다음 단어장", s.profile!!.levelTitle)
    }
}
