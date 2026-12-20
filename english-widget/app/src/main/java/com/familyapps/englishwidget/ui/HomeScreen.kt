package com.familyapps.englishwidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyapps.englishwidget.store
import family.english.core.HomeView
import family.english.core.TodayView
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun HomeScreen(view: HomeView, onHistory: () -> Unit, onSpend: () -> Unit, onParent: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(view.levelTitle ?: "", fontSize = 15.sp, color = MaterialTheme.colorScheme.secondary)
                Text(
                    "${Fmt.monthDay(view.todayDate)} (${Fmt.weekday(view.todayDate)})",
                    fontSize = 22.sp, fontWeight = FontWeight.Bold,
                )
            }
            Column {
                Text("모은 용돈", fontSize = 14.sp)
                Text("💰 " + Fmt.won(view.balance), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(12.dp))

        QuizCard(view)

        view.week?.let { w ->
            Spacer(Modifier.height(16.dp))
            Text(
                (if (view.today is TodayView.Rest) "지난주" else "이번 주") + " ${w.correct}/${w.maxScore}점",
                fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            WeekRow(w)
            Text("✓ 완료  ·  1/3 일부만  ·  🔒 놓친 날(블라인드)  ·  - 시작 전", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }

        if (view.wordbookFinished) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0x33FFB24D))) {
                Text(
                    "단어장을 한 바퀴 다 풀었어요! 지금은 ${view.round}회차 복습 중이에요. 부모님께 새 단어장을 부탁해 보세요.",
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BigButton("📒 기록 보기", Modifier.weight(1f), onHistory)
            BigButton("🎁 용돈 쓰기", Modifier.weight(1f), onSpend)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BigButton("🔒 부모 설정", Modifier.weight(1f), onParent)
            BigButton("➕ 위젯 추가", Modifier.weight(1f)) { requestPinWidget(context) }
        }
    }
}

@Composable
private fun BigButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 56.dp)) {
        Text(text, fontSize = 17.sp)
    }
}

/** 오늘 문제 카드 (위젯과 같은 흐름) */
@Composable
fun QuizCard(view: HomeView) {
    val store = LocalContext.current.store
    val scope = rememberCoroutineScope()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            when (val t = view.today) {
                is TodayView.Question -> {
                    Text(Fmt.questionLabel(t.index, t.isPhrase), fontSize = 15.sp)
                    Text(
                        t.item.en, fontSize = 38.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    )
                    for (row in 0..1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            for (col in 0..1) {
                                val opt = row * 2 + col
                                Button(
                                    onClick = {
                                        scope.launch { store.update { store.engine.answer(it, Instant.now(), t.date, t.index, opt) } }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 72.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDCEBFF), contentColor = Color(0xFF14325C)),
                                ) {
                                    Text(t.options[opt], fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                is TodayView.Feedback -> {
                    val bg = if (t.correct) Color(0xFFCFF0D2) else Color(0xFFFFD9D6)
                    Card(colors = CardDefaults.cardColors(containerColor = bg, contentColor = Color(0xFF2B2B2B)), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(if (t.correct) "⭕ 정답! +${Fmt.won(t.earned)}" else "❌ 아쉬워요!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            if (!t.correct) Text("고른 답: ${t.chosen}", fontSize = 16.sp)
                            Text("${t.item.en} = ${t.item.ko}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(t.item.example, fontSize = 18.sp)
                    if (t.item.exampleKo.isNotBlank()) Text(t.item.exampleKo, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)
                    if (t.item.wrongEn.size == t.item.wrong.size && t.item.wrongEn.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "헷갈리는 말: " + t.item.wrong.zip(t.item.wrongEn).joinToString(" · ") { (ko, en) -> "$ko=$en" },
                            fontSize = 13.sp,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { scope.launch { store.update { store.engine.acknowledge(it, Instant.now(), t.date, t.index) } } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    ) { Text(if (t.isLast) "결과 보기 ▶" else "다음 문제 ▶", fontSize = 20.sp) }
                }
                is TodayView.Done -> {
                    Text("🎉 오늘 완료! ${t.correct}/3", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("내일 또 만나요. 월~토 매일 3문제!", fontSize = 16.sp)
                }
                TodayView.Rest -> {
                    Text("😴 일요일은 쉬는 날", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    val s = view.week?.settlement
                    if (s != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("정답 ${s.correct}개: ${Fmt.won(s.correctAmount)}", fontSize = 17.sp)
                        Text("6일 개근: " + if (s.attendance) "+${Fmt.won(s.attendanceBonus)}" else "✗", fontSize = 17.sp)
                        Text("18/18 만점: " + if (s.perfect) "+${Fmt.won(s.perfectBonus)}" else "✗", fontSize = 17.sp)
                        Text("지난주 합계 +${Fmt.won(s.total)}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text("정산할 기록이 없어요.", fontSize = 16.sp)
                    }
                }
                TodayView.ClockLocked -> {
                    Text("⏰ 기기 시간이 뒤로 바뀌었어요", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("부모님이 [부모 설정 → 시간 잠금 해제]를 눌러야 다시 풀 수 있어요.", fontSize = 16.sp)
                }
                TodayView.Loading, TodayView.NeedSetup -> Text("문제를 준비하고 있어요…", fontSize = 18.sp)
                is TodayView.MissingWordbook -> Text("단어장(${t.wordbookId})을 찾을 수 없어요. 부모 설정에서 레벨을 다시 골라 주세요.", fontSize = 16.sp)
            }
        }
    }
}
