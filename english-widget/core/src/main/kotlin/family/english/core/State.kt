package family.english.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 앱 전체 저장 상태. 파일 하나(JSON)로 저장하며, 백업 파일도 같은 형식을 쓴다.
 * 모든 변경은 [Engine]의 순수 함수로만 일어난다(테스트 가능하게).
 */
@Serializable
data class AppState(
    val schemaVersion: Int = 1,
    val profile: Profile? = null,
    val auth: ParentAuth? = null,
    val rewards: RewardConfig = RewardConfig(),
    val exchange: List<ExchangeItem> = DEFAULT_EXCHANGE,
    /** 단어장 id → 진도 */
    val progress: Map<String, QueueProgress> = emptyMap(),
    /** 날짜(yyyy-MM-dd) → 그날 기록 */
    val days: Map<String, DayRecord> = emptyMap(),
    /** 주의 월요일 날짜 → 주간 정산 결과 */
    val settlements: Map<String, WeekSettlement> = emptyMap(),
    val ledger: List<LedgerEntry> = emptyList(),
    val nextLedgerId: Long = 1,
    val clock: ClockGuard = ClockGuard(),
    val pinGuard: PinGuard = PinGuard(),
) {
    val balance: Int get() = ledger.sumOf { it.amount }
}

@Serializable
data class Profile(
    val wordbookId: String,
    val level: Int,
    val levelTitle: String,
    /** 처음 설정한 날(한국 날짜). 이전 요일은 '시작 전'으로 처리 */
    val startDate: String,
)

/** 단어/표현 큐에서 지금까지 푼 개수. 단어장 크기로 나눈 나머지가 다음 위치. */
@Serializable
data class QueueProgress(
    val wordsDone: Int = 0,
    val phrasesDone: Int = 0,
)

@Serializable
data class DayRecord(
    val date: String,
    val wordbookId: String,
    /** [단어, 단어, 표현] 순서 */
    val itemIds: List<String>,
    val answers: List<Answer> = emptyList(),
    /** 결과 화면에서 [다음]을 누른 개수 */
    val acknowledged: Int = 0,
)

@Serializable
data class Answer(
    val itemId: String,
    /** 단어장이 바뀌어도 기록이 남도록 당시 문구를 같이 저장 */
    val en: String,
    val ko: String,
    val chosen: String,
    val correct: Boolean,
    val at: String,
)

@Serializable
data class WeekSettlement(
    val monday: String,
    val correct: Int,
    val maxScore: Int,
    val attendedDays: Int,
    val blindDays: Int,
    val notStartedDays: Int,
    val attendance: Boolean,
    val perfect: Boolean,
    val correctAmount: Int,
    val attendanceBonus: Int,
    val perfectBonus: Int,
    val settledAt: String,
) {
    val total: Int get() = correctAmount + attendanceBonus + perfectBonus
}

@Serializable
enum class LedgerType(val label: String) {
    CORRECT("정답 적립"),
    ATTENDANCE_BONUS("개근 보너스"),
    PERFECT_BONUS("만점 보너스"),
    SPEND("사용"),
    ADJUST("조정"),
}

@Serializable
data class LedgerEntry(
    val id: Long,
    /** 기록 시각 (한국 시간 ISO) */
    val at: String,
    /** 관련 날짜(정답일 또는 주 월요일) */
    val date: String,
    val type: LedgerType,
    /** 적립은 +, 사용은 - (원) */
    val amount: Int,
    val memo: String,
)

@Serializable
data class RewardConfig(
    val perCorrect: Int = 200,
    val attendanceBonus: Int = 600,
    val perfectBonus: Int = 800,
)

@Serializable
data class ExchangeItem(
    val id: String,
    val name: String,
    val cost: Int,
)

val DEFAULT_EXCHANGE = listOf(
    ExchangeItem("ex-1", "게임 30분", 2000),
    ExchangeItem("ex-2", "간식 1개", 1000),
    ExchangeItem("ex-3", "용돈 1,000원", 1000),
)

/** 시간 되돌리기 감지용: 지금까지 본 가장 늦은 시각 */
@Serializable
data class ClockGuard(val lastSeenEpochMs: Long = 0)

/** 비밀번호 연속 실패 제한 */
@Serializable
data class PinGuard(val failures: Int = 0, val lockedUntilEpochMs: Long = 0)

@Serializable
data class ParentAuth(
    val salt: String,
    val hash: String,
    val iterations: Int,
    val recoverySalt: String,
    val recoveryHash: String,
)

/** 저장·백업 공통 JSON 설정 */
val StateJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
