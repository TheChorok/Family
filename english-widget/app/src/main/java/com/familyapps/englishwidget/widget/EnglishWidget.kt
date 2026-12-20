package com.familyapps.englishwidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.familyapps.englishwidget.store
import com.familyapps.englishwidget.ui.Fmt
import com.familyapps.englishwidget.ui.MainActivity
import family.english.core.DayState
import family.english.core.DayStatus
import family.english.core.HomeView
import family.english.core.TodayView
import family.english.core.WeekSummary
import java.time.Instant

/** 위젯 색 (낮/밤) */
private object WColor {
    val bg = DayNight(day = Color(0xFFFFF8EC), night = Color(0xFF22212A))
    val text = DayNight(day = Color(0xFF2B2B2B), night = Color(0xFFF2F2F2))
    val sub = DayNight(day = Color(0xFF6B6B6B), night = Color(0xFFB8B8C0))
    val accent = DayNight(day = Color(0xFFE07A00), night = Color(0xFFFFB24D))
    val option = DayNight(day = Color(0xFFDCEBFF), night = Color(0xFF2F3E5C))
    val optionText = DayNight(day = Color(0xFF14325C), night = Color(0xFFE3EDFF))
    val good = DayNight(day = Color(0xFFCFF0D2), night = Color(0xFF214A2A))
    val bad = DayNight(day = Color(0xFFFFD9D6), night = Color(0xFF5A2626))
    val partial = DayNight(day = Color(0xFFFFEDB8), night = Color(0xFF55471C))
    val blind = DayNight(day = Color(0xFFDADADA), night = Color(0xFF3A3A40))
    val today = DayNight(day = Color(0xFFFFD8A8), night = Color(0xFF5C3F14))
    val empty = DayNight(day = Color(0xFFF1EBDD), night = Color(0xFF2E2D36))
    val next = DayNight(day = Color(0xFFE07A00), night = Color(0xFFCC6E00))
    val white = DayNight(day = Color.White, night = Color.White)
}

val KeyDate = ActionParameters.Key<String>("date")
val KeyIndex = ActionParameters.Key<Int>("index")
val KeyOption = ActionParameters.Key<Int>("option")

class EnglishWidget : GlanceAppWidget() {

    // 작은 크기(요약) / 기본(4×3) 두 가지 레이아웃
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = context.store
        // 그리기 전에 정산·오늘 문제 배정 (여기서 위젯 갱신을 다시 부르면 무한 반복이 되므로 false)
        store.refresh(notifyWidgets = false)
        provideContent {
            val state by store.state.collectAsState()
            val view = store.engine.view(state, Instant.now())
            WidgetBody(view)
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val LARGE = DpSize(250.dp, 180.dp)
    }
}

class EnglishWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EnglishWidget()
}

// ───────────────────────── 버튼 동작 ─────────────────────────

class AnswerAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val date = parameters[KeyDate] ?: return
        val index = parameters[KeyIndex] ?: return
        val option = parameters[KeyOption] ?: return
        val store = context.store
        store.update { store.engine.answer(it, Instant.now(), date, index, option) }
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val date = parameters[KeyDate] ?: return
        val index = parameters[KeyIndex] ?: return
        val store = context.store
        store.update { store.engine.acknowledge(it, Instant.now(), date, index) }
    }
}

// ───────────────────────── 화면 ─────────────────────────

private fun openApp(): Action = actionStartActivity<MainActivity>()

@Composable
fun WidgetBody(view: HomeView) {
    val size = LocalSize.current
    val compact = size.width < 230.dp || size.height < 170.dp
    Column(
        modifier = GlanceModifier.fillMaxSize().background(WColor.bg).cornerRadius(20.dp).padding(10.dp),
    ) {
        Header(view, compact)
        Spacer(GlanceModifier.height(6.dp))
        if (compact) CompactBody(view) else FullBody(view)
    }
}

@Composable
private fun Header(view: HomeView, compact: Boolean) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().clickable(openApp()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (view.today is TodayView.Rest) "일요일 · 쉬는 날" else "오늘 ${view.answeredToday}/3",
            style = TextStyle(color = WColor.text, fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = "💰 " + Fmt.won(view.balance),
            style = TextStyle(color = WColor.accent, fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun CompactBody(view: HomeView) {
    val msg = when (val t = view.today) {
        is TodayView.Question -> "▶ 문제 풀기"
        is TodayView.Feedback -> "▶ 계속하기"
        is TodayView.Done -> "🎉 오늘 완료!"
        TodayView.Rest -> "이번 주 ${view.week?.correct ?: 0}/${view.week?.maxScore ?: 18}"
        else -> "앱을 열어 주세요"
    }
    Box(
        modifier = GlanceModifier.fillMaxSize().background(WColor.option).cornerRadius(14.dp).clickable(openApp()),
        contentAlignment = Alignment.Center,
    ) {
        Text(msg, style = TextStyle(color = WColor.optionText, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
    }
}

@Composable
private fun FullBody(view: HomeView) {
    when (val t = view.today) {
        is TodayView.Question -> QuestionView(t)
        is TodayView.Feedback -> FeedbackView(t)
        is TodayView.Done -> DoneView(view, t)
        TodayView.Rest -> RestView(view)
        TodayView.NeedSetup -> Message("앱을 열어 레벨을 골라 주세요")
        TodayView.ClockLocked -> Message("기기 시간이 바뀌었어요.\n부모님께 확인해 주세요")
        TodayView.Loading -> Message("문제를 준비하고 있어요…")
        is TodayView.MissingWordbook -> Message("단어장을 찾을 수 없어요.\n부모님께 알려 주세요")
    }
}

@Composable
private fun Message(text: String) {
    Box(modifier = GlanceModifier.fillMaxSize().clickable(openApp()), contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = WColor.text, fontSize = 18.sp, textAlign = TextAlign.Center))
    }
}

@Composable
private fun QuestionView(q: TodayView.Question) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Text(
            text = Fmt.questionLabel(q.index, q.isPhrase),
            style = TextStyle(color = WColor.sub, fontSize = 13.sp),
            modifier = GlanceModifier.fillMaxWidth(),
        )
        Text(
            text = q.item.en,
            style = TextStyle(color = WColor.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            maxLines = 1,
            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
        )
        Spacer(GlanceModifier.height(4.dp))
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            OptionRow(q, 0, 1, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.height(6.dp))
            OptionRow(q, 2, 3, GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun OptionRow(q: TodayView.Question, a: Int, b: Int, modifier: GlanceModifier) {
    Row(modifier = modifier.fillMaxWidth()) {
        OptionButton(q, a, GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(6.dp))
        OptionButton(q, b, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun OptionButton(q: TodayView.Question, option: Int, modifier: GlanceModifier) {
    val action = actionRunCallback<AnswerAction>(
        actionParametersOf(KeyDate to q.date, KeyIndex to q.index, KeyOption to option),
    )
    Box(
        modifier = modifier.fillMaxHeight().background(WColor.option).cornerRadius(14.dp).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = q.options[option],
            style = TextStyle(color = WColor.optionText, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            maxLines = 2,
            modifier = GlanceModifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun FeedbackView(f: TodayView.Feedback) {
    val next = actionRunCallback<NextAction>(actionParametersOf(KeyDate to f.date, KeyIndex to f.index))
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Box(
            modifier = GlanceModifier.fillMaxWidth().background(if (f.correct) WColor.good else WColor.bad).cornerRadius(14.dp).padding(8.dp),
        ) {
            Column {
                Text(
                    text = if (f.correct) "⭕ 정답! +${Fmt.won(f.earned)}" else "❌ 아쉬워요!",
                    style = TextStyle(color = WColor.text, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "${f.item.en} = ${f.item.ko}",
                    style = TextStyle(color = WColor.text, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    maxLines = 2,
                )
                if (!f.correct) {
                    Text("고른 답: ${f.chosen}", style = TextStyle(color = WColor.sub, fontSize = 13.sp), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(f.item.example, style = TextStyle(color = WColor.text, fontSize = 14.sp), maxLines = 2)
        if (f.item.exampleKo.isNotBlank()) {
            Text(f.item.exampleKo, style = TextStyle(color = WColor.sub, fontSize = 13.sp), maxLines = 2)
        }
        Spacer(GlanceModifier.defaultWeight())
        Box(
            modifier = GlanceModifier.fillMaxWidth().height(52.dp).background(WColor.next).cornerRadius(14.dp).clickable(next),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (f.isLast) "결과 보기 ▶" else "다음 문제 ▶",
                style = TextStyle(color = WColor.white, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun DoneView(view: HomeView, d: TodayView.Done) {
    Column(modifier = GlanceModifier.fillMaxSize().clickable(openApp())) {
        Text(
            text = "🎉 오늘 완료! ${d.correct}/3",
            style = TextStyle(color = WColor.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            modifier = GlanceModifier.fillMaxWidth(),
        )
        view.week?.let { w ->
            Text(
                text = "이번 주 ${w.correct}/${w.maxScore}",
                style = TextStyle(color = WColor.sub, fontSize = 14.sp, textAlign = TextAlign.Center),
                modifier = GlanceModifier.fillMaxWidth(),
            )
            Spacer(GlanceModifier.defaultWeight())
            WeekStrip(w)
        }
    }
}

@Composable
private fun RestView(view: HomeView) {
    val w = view.week ?: return Message("오늘은 쉬는 날이에요")
    val s = w.settlement
    Column(modifier = GlanceModifier.fillMaxSize().clickable(openApp())) {
        Text(
            text = "이번 주 결과 ${w.correct}/${w.maxScore}",
            style = TextStyle(color = WColor.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            modifier = GlanceModifier.fillMaxWidth(),
        )
        Spacer(GlanceModifier.height(4.dp))
        WeekStrip(w)
        Spacer(GlanceModifier.height(4.dp))
        if (s != null) {
            Text(
                text = "정답 ${s.correct}개 ${Fmt.won(s.correctAmount)}" +
                    (if (s.attendance) " · 개근 +${Fmt.won(s.attendanceBonus)}" else " · 개근 ✗") +
                    (if (s.perfect) " · 만점 +${Fmt.won(s.perfectBonus)}" else ""),
                style = TextStyle(color = WColor.sub, fontSize = 13.sp, textAlign = TextAlign.Center),
                maxLines = 2,
                modifier = GlanceModifier.fillMaxWidth(),
            )
            Text(
                text = "이번 주 +${Fmt.won(s.total)}",
                style = TextStyle(color = WColor.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                modifier = GlanceModifier.fillMaxWidth(),
            )
        } else {
            Text(
                text = "이번 주는 정산할 기록이 없어요",
                style = TextStyle(color = WColor.sub, fontSize = 13.sp, textAlign = TextAlign.Center),
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WeekStrip(w: WeekSummary) {
    // Glance는 한 줄에 최대 10개까지만 그리므로 간격용 Spacer 없이 6칸만 넣음
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        w.days.forEachIndexed { i, d ->
            Box(modifier = GlanceModifier.defaultWeight().padding(horizontal = 1.5.dp)) {
                DayCell(i, d, GlanceModifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DayCell(i: Int, d: DayStatus, modifier: GlanceModifier) {
    val bg: ColorProvider = when (d.state) {
        DayState.DONE -> WColor.good
        DayState.PARTIAL -> WColor.partial
        DayState.BLIND -> WColor.blind
        DayState.TODAY -> WColor.today
        DayState.FUTURE, DayState.NOT_STARTED -> WColor.empty
    }
    Column(
        modifier = modifier.background(bg).cornerRadius(8.dp).padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(Fmt.WEEKDAYS[i], style = TextStyle(color = WColor.sub, fontSize = 12.sp, textAlign = TextAlign.Center))
        Text(Fmt.dayMark(d), style = TextStyle(color = WColor.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
    }
}
