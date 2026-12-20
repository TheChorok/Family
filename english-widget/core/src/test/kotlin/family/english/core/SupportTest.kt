package family.english.core

import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SupportTest {

    @Test
    fun `비밀번호와 복구 코드 확인`() {
        val code = ParentLock.newRecoveryCode()
        val auth = ParentLock.create("0427", code, iterations = 1000)
        assertTrue(ParentLock.checkPin(auth, "0427"))
        assertFalse(ParentLock.checkPin(auth, "0428"))
        assertTrue(ParentLock.checkRecovery(auth, code.lowercase().replace("-", "")))
        assertFalse(auth.hash.contains("0427"))
        assertFailsWith<IllegalArgumentException> { ParentLock.create("12a4", code) }
    }

    @Test
    fun `비밀번호 5번 틀리면 5분 잠금`() {
        val now = Instant.parse("2026-12-21T00:00:00Z")
        var s = AppState(auth = ParentLock.create("1111", "AAAAA-BBBBB", iterations = 1000))
        repeat(5) { s = ParentLock.verify(s, now, "9999").second }
        assertTrue(ParentLock.lockRemainingMs(s, now) > 0)
        assertFalse(ParentLock.verify(s, now, "1111").first, "잠금 중에는 맞아도 거부")
        val later = now.plusMillis(PIN_LOCK_MS + 1)
        val (ok, s2) = ParentLock.verify(s, later, "1111")
        assertTrue(ok)
        assertEquals(PinGuard(), s2.pinGuard)
    }

    @Test
    fun `백업 왕복`() {
        val s = AppState(
            rewards = RewardConfig(100, 200, 300),
            ledger = listOf(LedgerEntry(1, "2026-12-21T18:00:00+09:00", "2026-12-21", LedgerType.CORRECT, 200, "정답: cat")),
            nextLedgerId = 2,
        )
        val text = Backup.encode(s, Instant.parse("2026-12-21T10:00:00Z"))
        assertEquals(s, Backup.decode(text))
        assertFailsWith<IllegalArgumentException> { Backup.decode("{\"hello\":1}") }
        assertEquals(s, Backup.decodeState(Backup.encodeState(s)))
    }

    @Test
    fun `자정 계산은 한국 시간 기준`() {
        val now = Instant.parse("2026-12-21T14:59:00Z") // 한국 23:59
        assertEquals(Instant.parse("2026-12-21T15:00:00Z"), nextSeoulMidnight(now))
    }

    /** 실제 앱 단어장 파일 검사 (assets/wordbooks) */
    @Test
    fun `앱 단어장 파일 형식 검사`() {
        val dir = File(System.getProperty("wordbookDir") ?: "../app/src/main/assets/wordbooks")
        val files = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue(files.isNotEmpty(), "단어장 파일이 없음: $dir")
        val ids = HashSet<String>()
        for (f in files) {
            val book = Wordbook.parse(f.readText())
            assertEquals(emptyList(), book.validate(), "${f.name} 오류")
            assertTrue(ids.add(book.id), "단어장 id 중복: ${book.id}")
            val engine = Engine(mapOf(book.id to book))
            // 모든 항목의 보기가 정답 1개 + 오답 3개로 구성되는지
            for (it in book.words + book.phrases) {
                val opts = engine.options(it, "2026-12-21")
                assertEquals(1, opts.count { o -> o == it.ko }, "${it.id} 정답이 1개가 아님")
            }
        }
    }
}
