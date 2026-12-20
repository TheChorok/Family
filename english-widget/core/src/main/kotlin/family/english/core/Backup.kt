package family.english.core

import kotlinx.serialization.Serializable
import java.time.Instant

/** 백업 파일 형식 (앱 상태 전체 + 머리말) */
@Serializable
data class BackupFile(
    val app: String = APP_TAG,
    val format: Int = 1,
    val exportedAt: String,
    val state: AppState,
) {
    companion object {
        const val APP_TAG = "family-english-widget"
    }
}

object Backup {
    fun encode(state: AppState, now: Instant): String =
        StateJson.encodeToString(BackupFile.serializer(), BackupFile(exportedAt = now.seoulIso(), state = state))

    /** 잘못된 파일이면 IllegalArgumentException */
    fun decode(text: String): AppState {
        val file = try {
            StateJson.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            throw IllegalArgumentException("백업 파일 형식이 아닙니다", e)
        }
        require(file.app == BackupFile.APP_TAG) { "이 앱의 백업 파일이 아닙니다" }
        require(file.format == 1) { "지원하지 않는 백업 버전입니다 (${file.format})" }
        return file.state
    }

    /** 내부 저장용 (백업과 같은 JSON 직렬화) */
    fun encodeState(state: AppState): String = StateJson.encodeToString(AppState.serializer(), state)
    fun decodeState(text: String): AppState = StateJson.decodeFromString(AppState.serializer(), text)
}
