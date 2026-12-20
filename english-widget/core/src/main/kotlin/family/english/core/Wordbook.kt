package family.english.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** 단어장의 한 항목 (단어 또는 숙어·생활 표현). */
@Serializable
data class WordItem(
    val id: String,
    val en: String,
    /** 정답 뜻 */
    val ko: String,
    /** 오답 보기 3개 (단어장에 직접 작성) */
    val wrong: List<String>,
    /** 오답 보기의 원래 영어 (검토·학습용, 선택) */
    val wrongEn: List<String> = emptyList(),
    val example: String,
    val exampleKo: String = "",
)

/**
 * 단어장 파일 (assets/wordbooks 폴더의 JSON).
 * 3월 새 학기 등에 파일만 추가/교체하면 되도록 id로 구분한다.
 */
@Serializable
data class Wordbook(
    val schema: Int = 1,
    val id: String,
    val level: Int,
    val title: String,
    val description: String = "",
    val words: List<WordItem>,
    val phrases: List<WordItem>,
) {
    @Transient
    private val index: Map<String, WordItem> = (words + phrases).associateBy { it.id }

    fun item(id: String): WordItem? = index[id]

    /** 형식 검사. 문제가 없으면 빈 목록. */
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (words.size < 2) errors += "단어가 2개 미만입니다"
        if (phrases.isEmpty()) errors += "숙어·표현이 없습니다"
        val ids = HashSet<String>()
        for (it in words + phrases) {
            if (!ids.add(it.id)) errors += "${it.id}: id 중복"
            if (it.wrong.size != 3) errors += "${it.id}: 오답은 3개여야 합니다"
            val opts = (listOf(it.ko) + it.wrong).map { o -> o.trim() }
            if (opts.toSet().size != opts.size) errors += "${it.id}: 보기 중 같은 문구가 있습니다"
            if (opts.any { o -> o.isEmpty() } || it.en.isBlank()) errors += "${it.id}: 빈 값이 있습니다"
        }
        return errors
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): Wordbook = json.decodeFromString(serializer(), text)
    }
}
