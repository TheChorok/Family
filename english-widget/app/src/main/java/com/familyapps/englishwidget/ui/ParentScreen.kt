package com.familyapps.englishwidget.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyapps.englishwidget.store
import family.english.core.AppState
import family.english.core.Backup
import family.english.core.ExchangeItem
import family.english.core.RewardConfig
import family.english.core.Wordbook
import family.english.core.seoulDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** 부모 설정 (들어올 때 비밀번호 확인 완료 상태) */
@Composable
fun ParentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = context.store
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()

    // 보상 금액
    var perCorrect by remember { mutableStateOf(state.rewards.perCorrect.toString()) }
    var attendance by remember { mutableStateOf(state.rewards.attendanceBonus.toString()) }
    var perfect by remember { mutableStateOf(state.rewards.perfectBonus.toString()) }

    // 교환표 추가 입력
    var exName by remember { mutableStateOf("") }
    var exCost by remember { mutableStateOf("") }

    // 레벨 변경
    var pickBook by remember { mutableStateOf<Wordbook?>(null) }

    // 백업 복원 확인
    var restoreCandidate by remember { mutableStateOf<AppState?>(null) }

    // 비밀번호 변경
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var shownCode by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val text = Backup.encode(store.state.value, Instant.now())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                toast(context, "백업 파일을 저장했어요")
            } catch (e: Exception) {
                toast(context, "저장 실패: ${e.message}")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                restoreCandidate = Backup.decode(text)
            } catch (e: Exception) {
                toast(context, e.message ?: "백업 파일을 읽을 수 없어요")
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("부모 설정", onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {

            // ── 시간 잠금 해제 ──
            if (store.engine.isClockLocked(state, Instant.now())) {
                SectionTitle("⏰ 시간 잠금")
                Text("기기 시간이 뒤로 바뀐 것이 감지되어 문제 풀기가 잠겨 있어요.")
                Button(onClick = {
                    scope.launch {
                        store.update { store.engine.refresh(store.engine.resetClock(it, Instant.now()), Instant.now()) }
                        toast(context, "잠금을 풀었어요")
                    }
                }) { Text("시간 잠금 해제") }
                HorizontalDivider(Modifier.padding(top = 12.dp))
            }

            // ── 보상 금액 ──
            SectionTitle("보상 금액")
            AmountField(perCorrect, { perCorrect = it }, "정답 1개당")
            AmountField(attendance, { attendance = it }, "6일 개근 보너스")
            AmountField(perfect, { perfect = it }, "18/18 만점 보너스")
            val max = (perCorrect.toIntOrNull() ?: 0) * 18 + (attendance.toIntOrNull() ?: 0) + (perfect.toIntOrNull() ?: 0)
            Text("한 주 최고 ${Fmt.won(max)} · 바꾼 금액은 이후 적립분부터 적용돼요", fontSize = 13.sp)
            Button(onClick = {
                scope.launch {
                    try {
                        store.update {
                            store.engine.setRewards(it, RewardConfig(perCorrect.toInt(), attendance.toInt(), perfect.toInt()))
                        }
                        toast(context, "보상 금액을 저장했어요")
                    } catch (e: Exception) {
                        toast(context, "숫자를 확인해 주세요")
                    }
                }
            }) { Text("금액 저장") }
            HorizontalDivider(Modifier.padding(top = 12.dp))

            // ── 교환표 ──
            SectionTitle("교환표")
            for (item in state.exchange) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, modifier = Modifier.weight(1f), fontSize = 16.sp)
                    Text(Fmt.won(item.cost), fontSize = 16.sp)
                    TextButton(onClick = {
                        exName = item.name
                        exCost = item.cost.toString()
                    }) { Text("수정") }
                    TextButton(onClick = {
                        scope.launch { store.update { s -> store.engine.setExchange(s, s.exchange.filter { it.id != item.id }) } }
                    }) { Text("삭제") }
                }
            }
            OutlinedTextField(exName, { exName = it.take(20) }, label = { Text("이름 (예: 게임 30분)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            AmountField(exCost, { exCost = it }, "필요 금액")
            Button(
                enabled = exName.isNotBlank() && (exCost.toIntOrNull() ?: 0) > 0,
                onClick = {
                    scope.launch {
                        store.update { s ->
                            // 같은 이름이 있으면 금액 수정, 없으면 추가
                            val cost = exCost.toInt()
                            val list = if (s.exchange.any { it.name == exName.trim() }) {
                                s.exchange.map { if (it.name == exName.trim()) it.copy(cost = cost) else it }
                            } else {
                                s.exchange + ExchangeItem("ex-${System.currentTimeMillis()}", exName.trim(), cost)
                            }
                            store.engine.setExchange(s, list)
                        }
                        exName = ""
                        exCost = ""
                    }
                },
            ) { Text("추가 / 수정") }
            HorizontalDivider(Modifier.padding(top = 12.dp))

            // ── 레벨(단어장) ──
            SectionTitle("레벨 (단어장)")
            val currentId = state.profile?.wordbookId
            for (b in store.bookList) {
                val pr = state.progress[b.id]
                Row(
                    Modifier.fillMaxWidth().clickable { if (b.id != currentId) pickBook = b },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = b.id == currentId, onClick = { if (b.id != currentId) pickBook = b })
                    Column {
                        Text(b.title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "단어 ${pr?.wordsDone ?: 0}/${b.words.size} · 표현 ${pr?.phrasesDone ?: 0}/${b.phrases.size} 진행 (${b.id})",
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            Text("새 학기 단어장은 단어장 파일을 추가해 다시 빌드하면 여기에 나타나요. 진도는 단어장별로 따로 저장돼요.", fontSize = 13.sp)
            HorizontalDivider(Modifier.padding(top = 12.dp))

            // ── 백업 ──
            SectionTitle("기록 백업 / 복원")
            Text("앱을 지우거나 폰을 바꿀 때 기록과 용돈을 옮길 수 있어요.", fontSize = 14.sp)
            Row {
                Button(onClick = {
                    exportLauncher.launch("오늘의영어-백업-${Instant.now().seoulDate()}.json")
                }) { Text("백업 파일 저장") }
                Gap()
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Text("백업에서 복원")
                }
            }
            HorizontalDivider(Modifier.padding(top = 12.dp))

            // ── 비밀번호 변경 ──
            SectionTitle("비밀번호 변경")
            PinField(pin1, { pin1 = it }, "새 비밀번호")
            PinField(pin2, { pin2 = it }, "한 번 더")
            Button(enabled = pin1.length == 4 && pin1 == pin2, onClick = {
                scope.launch {
                    shownCode = store.changePin(pin1)
                    pin1 = ""
                    pin2 = ""
                }
            }) { Text("비밀번호 바꾸기") }
            Spacer(Modifier.height(32.dp))
        }
    }

    pickBook?.let { b ->
        AlertDialog(
            onDismissRequest = { pickBook = null },
            title = { Text("레벨 바꾸기") },
            text = { Text("'${b.title}'로 바꿀까요?\n오늘 이미 시작한 문제는 그대로 두고, 다음 날부터 새 단어장으로 나와요. 이전 단어장 진도는 저장돼요.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch { store.update { store.engine.changeWordbook(it, b) } }
                    pickBook = null
                }) { Text("바꾸기") }
            },
            dismissButton = { TextButton(onClick = { pickBook = null }) { Text("취소") } },
        )
    }

    restoreCandidate?.let { restored ->
        AlertDialog(
            onDismissRequest = { restoreCandidate = null },
            title = { Text("백업에서 복원") },
            text = {
                Text(
                    "지금 기록을 모두 백업 내용으로 바꿔요.\n" +
                        "백업 잔액: ${Fmt.won(restored.balance)}, 푼 날: ${restored.days.count { it.value.answers.isNotEmpty() }}일\n" +
                        "복원하면 부모 비밀번호도 백업 당시 것으로 바뀌어요.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        store.replaceAll(restored)
                        toast(context, "복원했어요")
                    }
                    restoreCandidate = null
                }) { Text("복원하기") }
            },
            dismissButton = { TextButton(onClick = { restoreCandidate = null }) { Text("취소") } },
        )
    }

    shownCode?.let { code ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("비밀번호를 바꿨어요") },
            text = { RecoveryCodeBox(code, "새 복구 코드예요. 이전 코드는 더 이상 쓸 수 없어요.") },
            confirmButton = { Button(onClick = { shownCode = null }) { Text("적어 두었어요") } },
        )
    }
}
