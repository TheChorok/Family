package com.familyapps.englishwidget.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.familyapps.englishwidget.widget.EnglishWidget
import family.english.core.AppState
import family.english.core.Backup
import family.english.core.Engine
import family.english.core.ParentLock
import family.english.core.Wordbook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.glance.appwidget.updateAll
import java.io.File
import java.time.Instant

/**
 * 앱 상태 저장소 (앱·위젯·알람이 함께 사용).
 * - 상태는 filesDir/state.json 한 파일에 원자적으로 저장 (쓰다가 꺼져도 이전 파일 유지)
 * - 변경은 반드시 [update]로만 하고, 끝나면 위젯을 다시 그림
 */
class Store(private val context: Context) {

    val books: Map<String, Wordbook> = loadWordbooks(context)
    val engine = Engine(books)

    private val file = AtomicFile(File(context.filesDir, STATE_FILE))
    private val mutex = Mutex()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** 레벨 순으로 정렬한 단어장 목록 */
    val bookList: List<Wordbook> get() = books.values.sortedWith(compareBy({ it.level }, { it.id }))

    private fun load(): AppState {
        if (!file.baseFile.exists()) return AppState()
        return try {
            Backup.decodeState(String(file.readFully(), Charsets.UTF_8))
        } catch (e: Exception) {
            // 파일이 깨졌으면 지우지 않고 따로 보관한 뒤 새로 시작 (부모가 백업으로 복원 가능)
            Log.e(TAG, "상태 파일 읽기 실패", e)
            file.baseFile.copyTo(File(context.filesDir, "state.broken-${System.currentTimeMillis()}.json"), overwrite = true)
            AppState()
        }
    }

    private fun save(s: AppState) {
        val out = file.startWrite()
        try {
            out.write(Backup.encodeState(s).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    /**
     * 상태 변경. [transform]은 순수 함수여야 함.
     * @param notifyWidgets 위젯 그리기 도중 호출할 때는 false (무한 갱신 방지)
     */
    suspend fun update(notifyWidgets: Boolean = true, transform: (AppState) -> AppState): AppState {
        val changed: Boolean
        val result = mutex.withLock {
            val old = _state.value
            val new = transform(old)
            changed = new != old
            if (changed) {
                withContext(Dispatchers.IO) { save(new) }
                _state.value = new
            }
            new
        }
        if (changed && notifyWidgets) refreshWidgets()
        return result
    }

    /** 정산·오늘 문제 배정 (앱 열기, 알람 등) */
    suspend fun refresh(notifyWidgets: Boolean = true): AppState =
        update(notifyWidgets) { engine.refresh(it, Instant.now()) }

    suspend fun refreshWidgets() {
        try {
            EnglishWidget().updateAll(context)
        } catch (e: Exception) {
            Log.w(TAG, "위젯 갱신 실패", e)
        }
    }

    /**
     * 부모 비밀번호 확인 (실패 횟수 기록 포함). PBKDF2 계산은 백그라운드에서.
     */
    suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        var ok = false
        update(notifyWidgets = false) { s ->
            val (result, next) = ParentLock.verify(s, Instant.now(), pin)
            ok = result
            next
        }
        ok
    }

    suspend fun checkRecovery(code: String): Boolean = withContext(Dispatchers.Default) {
        val auth = _state.value.auth ?: return@withContext false
        ParentLock.checkRecovery(auth, code)
    }

    /** 새 비밀번호 설정. 새 복구 코드를 돌려줌 (화면에 한 번만 표시). */
    suspend fun changePin(newPin: String): String = withContext(Dispatchers.Default) {
        val code = ParentLock.newRecoveryCode()
        val auth = ParentLock.create(newPin, code)
        update(notifyWidgets = false) { it.copy(auth = auth, pinGuard = family.english.core.PinGuard()) }
        code
    }

    suspend fun setup(book: Wordbook, pin: String, recoveryCode: String) {
        val auth = withContext(Dispatchers.Default) { ParentLock.create(pin, recoveryCode) }
        update { s ->
            val now = Instant.now()
            engine.refresh(engine.setup(s, now, book, auth), now)
        }
    }

    /** 백업 복원: 전체 상태 교체 */
    suspend fun replaceAll(restored: AppState) {
        update { engine.refresh(restored, Instant.now()) }
    }

    companion object {
        private const val TAG = "Store"
        private const val STATE_FILE = "state.json"
        private const val WORDBOOK_DIR = "wordbooks"

        /** assets/wordbooks 폴더의 모든 JSON 단어장 읽기 (잘못된 파일은 건너뜀) */
        fun loadWordbooks(context: Context): Map<String, Wordbook> {
            val names = context.assets.list(WORDBOOK_DIR).orEmpty().filter { it.endsWith(".json") }
            val map = LinkedHashMap<String, Wordbook>()
            for (name in names) {
                try {
                    val text = context.assets.open("$WORDBOOK_DIR/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val book = Wordbook.parse(text)
                    val errors = book.validate()
                    if (errors.isEmpty()) map[book.id] = book else Log.e(TAG, "$name 오류: $errors")
                } catch (e: Exception) {
                    Log.e(TAG, "$name 읽기 실패", e)
                }
            }
            return map
        }
    }
}
