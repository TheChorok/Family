package com.familyapps.englishwidget

import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.familyapps.englishwidget.ui.AppTheme
import com.familyapps.englishwidget.ui.HistoryScreen
import com.familyapps.englishwidget.ui.HomeScreen
import com.familyapps.englishwidget.ui.ParentScreen
import com.familyapps.englishwidget.ui.SpendScreen
import com.familyapps.englishwidget.widget.WidgetBody
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import family.english.core.AppState
import family.english.core.Engine
import family.english.core.HomeView
import family.english.core.ParentLock
import family.english.core.SEOUL
import family.english.core.TodayView
import family.english.core.seoulDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDateTime

/**
 * CI에서 화면 이미지를 만드는 테스트 (검증이 아니라 결과 확인용).
 * 시나리오: 2026-12-21(월) 시작, 월 3/3, 화 2/3, 수 놓침(블라인드), 목 3/3, 금 진행, 토 3/3, 일 정산.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
@OptIn(ExperimentalGlanceRemoteViewsApi::class, ExperimentalRoborazziApi::class)
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as EnglishApp
    private val engine: Engine get() = app.store.engine
    private val out = "build/screenshots"

    private fun at(s: String): Instant = LocalDateTime.parse(s).atZone(SEOUL).toInstant()

    private fun solve(s0: AppState, time: String, n: Int = 3, wrongAt: Set<Int> = emptySet()): AppState {
        val now = at(time)
        var s = engine.refresh(s0, now)
        val date = now.seoulDate().toString()
        repeat(n) {
            val q = engine.view(s, now).today as TodayView.Question
            val right = q.options.indexOf(q.item.ko)
            val pick = if (q.index in wrongAt) (right + 1) % 4 else right
            s = engine.answer(s, now, date, q.index, pick)
            s = engine.acknowledge(s, now, date, q.index)
        }
        return s
    }

    /** 금요일 저녁까지 진행한 상태 (금요일은 아직 안 품) */
    private fun fridayState(): AppState {
        val book = app.store.books.values.first { it.level == 2 }
        val auth = ParentLock.create("1234", "AAAAA-BBBBB", iterations = 1000)
        var s = engine.refresh(engine.setup(AppState(), at("2026-12-21T07:00"), book, auth), at("2026-12-21T07:00"))
        s = solve(s, "2026-12-21T18:00")
        s = solve(s, "2026-12-22T18:00", wrongAt = setOf(1))
        s = solve(s, "2026-12-24T18:00")
        return engine.refresh(s, at("2026-12-25T18:00"))
    }

    private fun answerFirst(s: AppState, correct: Boolean): AppState {
        val now = at("2026-12-25T18:00")
        val q = engine.view(s, now).today as TodayView.Question
        val right = q.options.indexOf(q.item.ko)
        return engine.answer(s, now, "2026-12-25", 0, if (correct) right else (right + 1) % 4)
    }

    private fun sundayState(): AppState {
        var s = solve(fridayState(), "2026-12-25T18:00")
        s = solve(s, "2026-12-26T18:00")
        return engine.refresh(s, at("2026-12-27T10:00"))
    }

    private fun captureWidget(view: HomeView, name: String, size: DpSize = DpSize(320.dp, 250.dp)) {
        val ctx = RuntimeEnvironment.getApplication()
        val rv = runBlocking { GlanceRemoteViews().compose(ctx, size) { WidgetBody(view) }.remoteViews }
        compose.setContent {
            // 홈 화면 배경 위에 올린 모습
            Box(Modifier.background(Color(0xFF4F6D9A)).padding(16.dp)) {
                AndroidView(
                    factory = { c -> FrameLayout(c).also { it.addView(rv.apply(c, it)) } },
                    modifier = Modifier.size(size.width, size.height),
                )
            }
        }
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    private fun setState(s: AppState) = runBlocking { app.store.update(notifyWidgets = false) { s } }

    // ───────── 위젯 ─────────

    @Test fun widget1_question() = captureWidget(engine.view(fridayState(), at("2026-12-25T18:00")), "widget_1_question")

    @Test fun widget2_correct() =
        captureWidget(engine.view(answerFirst(fridayState(), true), at("2026-12-25T18:00")), "widget_2_correct")

    @Test fun widget3_wrong() =
        captureWidget(engine.view(answerFirst(fridayState(), false), at("2026-12-25T18:00")), "widget_3_wrong")

    @Test fun widget4_done() =
        captureWidget(engine.view(solve(fridayState(), "2026-12-25T18:00"), at("2026-12-25T19:00")), "widget_4_done")

    @Test fun widget5_sunday() = captureWidget(engine.view(sundayState(), at("2026-12-27T10:00")), "widget_5_sunday")

    @Test fun widget6_small() =
        captureWidget(engine.view(fridayState(), at("2026-12-25T18:00")), "widget_6_small", DpSize(150.dp, 150.dp))

    // ───────── 앱 ─────────

    @Test fun app1_home_question() {
        val v = engine.view(fridayState(), at("2026-12-25T18:00"))
        compose.setContent { AppTheme { HomeScreen(v, {}, {}, {}) } }
        compose.onRoot().captureRoboImage("$out/app_1_home.png")
    }

    @Test fun app2_home_sunday() {
        val v = engine.view(sundayState(), at("2026-12-27T10:00"))
        compose.setContent { AppTheme { HomeScreen(v, {}, {}, {}) } }
        compose.onRoot().captureRoboImage("$out/app_2_home_sunday.png")
    }

    @Test fun app3_spend() {
        setState(sundayState())
        compose.setContent { AppTheme { SpendScreen(onBack = {}) } }
        compose.onRoot().captureRoboImage("$out/app_3_spend.png")
    }

    @Test fun app4_spend_pin() {
        setState(sundayState())
        compose.setContent { AppTheme { SpendScreen(onBack = {}) } }
        compose.onNodeWithText("간식 1개").performClick()
        // 입력칸 커서 깜박임 때문에 '대기 완료'가 오지 않으므로 시계를 직접 진행
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("🔒 부모님 확인 후 사용하기").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("$out/app_4_spend_pin.png")
    }

    @Test fun app5_history() {
        setState(sundayState())
        compose.setContent { AppTheme { HistoryScreen(onBack = {}) } }
        compose.onRoot().captureRoboImage("$out/app_5_history.png")
    }

    @Test fun app6_parent() {
        setState(sundayState())
        compose.setContent { AppTheme { ParentScreen(onBack = {}) } }
        compose.onRoot().captureRoboImage("$out/app_6_parent.png")
    }
}
