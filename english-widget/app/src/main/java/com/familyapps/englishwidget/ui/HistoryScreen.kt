package com.familyapps.englishwidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyapps.englishwidget.store
import java.time.LocalDate

/** 기록: 적립·사용 내역 / 주간 결과 / 학습 기록 */
@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val store = LocalContext.current.store
    val state by store.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }
    val tabs = listOf("용돈 내역", "주간 결과", "학습 기록")

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("기록", onBack)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, name ->
                if (i == tab) {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text(name) }
                } else {
                    OutlinedButton(onClick = { tab = i }, modifier = Modifier.weight(1f)) { Text(name) }
                }
            }
        }
        Text(
            "잔액 💰 ${Fmt.won(state.balance)}",
            fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        when (tab) {
            0 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                val entries = state.ledger.reversed()
                if (entries.isEmpty()) item { Text("아직 내역이 없어요") }
                items(entries, key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${e.at.take(10)} ${e.at.drop(11).take(5)} · ${e.type.label}", fontSize = 13.sp)
                            Text(e.memo, fontSize = 16.sp)
                        }
                        Text(
                            Fmt.signedWon(e.amount),
                            fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            color = if (e.amount >= 0) Color(0xFF2E7D32) else Color(0xFFC62828),
                        )
                    }
                    HorizontalDivider()
                }
            }
            1 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                val weeks = state.settlements.values.sortedByDescending { it.monday }
                if (weeks.isEmpty()) item { Text("아직 정산된 주가 없어요. 토요일 문제를 마치거나 일요일이 되면 정산돼요.") }
                items(weeks, key = { it.monday }) { s ->
                    val m = LocalDate.parse(s.monday)
                    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${Fmt.monthDay(m)} ~ ${Fmt.monthDay(m.plusDays(5))}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("점수 ${s.correct}/${s.maxScore} (만점 18) · 완료 ${s.attendedDays}일 · 놓친 날 ${s.blindDays}일" +
                                if (s.notStartedDays > 0) " · 시작 전 ${s.notStartedDays}일" else "")
                            Text("정답 ${Fmt.won(s.correctAmount)} + 개근 ${Fmt.won(s.attendanceBonus)} + 만점 ${Fmt.won(s.perfectBonus)}")
                            Text("합계 ${Fmt.won(s.total)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                val days = state.days.values.filter { it.answers.isNotEmpty() }.sortedByDescending { it.date }
                if (days.isEmpty()) item { Text("아직 푼 문제가 없어요") }
                items(days, key = { it.date }) { d ->
                    val date = LocalDate.parse(d.date)
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(
                            "${Fmt.monthDay(date)} (${Fmt.weekday(date)}) ${d.answers.count { it.correct }}/3",
                            fontWeight = FontWeight.Bold, fontSize = 16.sp,
                        )
                        for (a in d.answers) {
                            Text(
                                (if (a.correct) "⭕ " else "❌ ") + "${a.en} = ${a.ko}" + if (!a.correct) "  (고른 답: ${a.chosen})" else "",
                                fontSize = 15.sp,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
