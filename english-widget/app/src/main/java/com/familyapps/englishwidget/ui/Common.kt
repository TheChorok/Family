package com.familyapps.englishwidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyapps.englishwidget.store
import family.english.core.DayState
import family.english.core.ParentLock
import family.english.core.WeekSummary
import kotlinx.coroutines.launch
import java.time.Instant

/** 화면 위쪽 제목 줄 (뒤로 버튼 포함) */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) TextButton(onClick = onBack) { Text("← 뒤로", fontSize = 18.sp) }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

/** 숫자 4자리 비밀번호 입력칸 */
@Composable
fun PinField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter(Char::isDigit).take(4)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 금액(원) 입력칸 */
@Composable
fun AmountField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter(Char::isDigit).take(7)) },
        label = { Text(label) },
        singleLine = true,
        suffix = { Text("원") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

/**
 * 부모 비밀번호 확인 창. 5번 틀리면 5분 잠금.
 * "비밀번호를 잊었어요" → 복구 코드로 새 비밀번호 설정.
 */
@Composable
fun PinDialog(title: String, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val store = LocalContext.current.store
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf(false) }

    if (recovery) {
        RecoveryDialog(onDismiss = { recovery = false }, onDone = onSuccess)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🔒 $title") },
        text = {
            Column {
                Text("부모 비밀번호 4자리를 입력해 주세요.")
                Spacer(Modifier.padding(4.dp))
                PinField(pin, { pin = it }, "비밀번호")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
                TextButton(onClick = { recovery = true }) { Text("비밀번호를 잊었어요") }
            }
        },
        confirmButton = {
            Button(
                enabled = pin.length == 4 && !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        val wait = ParentLock.lockRemainingMs(store.state.value, Instant.now())
                        if (wait > 0) {
                            error = "여러 번 틀려서 잠겼어요. ${(wait + 59_999) / 60_000}분 뒤 다시 시도해 주세요."
                        } else if (store.verifyPin(pin)) {
                            onSuccess()
                        } else {
                            val left = ParentLock.lockRemainingMs(store.state.value, Instant.now())
                            error = if (left > 0) "5번 틀려서 5분 동안 잠겼어요." else "비밀번호가 맞지 않아요."
                            pin = ""
                        }
                        busy = false
                    }
                },
            ) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 복구 코드 확인 → 새 비밀번호 → 새 복구 코드 안내 */
@Composable
fun RecoveryDialog(onDismiss: () -> Unit, onDone: () -> Unit) {
    val store = LocalContext.current.store
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    var code by remember { mutableStateOf("") }
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var newCode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (step != 2) onDismiss() },
        title = { Text("비밀번호 다시 만들기") },
        text = {
            Column {
                when (step) {
                    0 -> {
                        Text("처음 설정할 때 받은 복구 코드를 입력해 주세요.")
                        OutlinedTextField(code, { code = it.uppercase().take(11) }, label = { Text("복구 코드 (예: 7KQ4M-2XHPA)") }, singleLine = true)
                    }
                    1 -> {
                        Text("새 비밀번호를 정해 주세요.")
                        PinField(pin1, { pin1 = it }, "새 비밀번호")
                        PinField(pin2, { pin2 = it }, "한 번 더")
                    }
                    else -> RecoveryCodeBox(newCode, "새 복구 코드예요. 이전 코드는 더 이상 쓸 수 없어요.")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                scope.launch {
                    busy = true
                    error = null
                    when (step) {
                        0 -> if (store.checkRecovery(code)) step = 1 else error = "복구 코드가 맞지 않아요."
                        1 -> if (pin1.length != 4 || pin1 != pin2) error = "두 비밀번호가 같은 숫자 4자리여야 해요." else {
                            newCode = store.changePin(pin1)
                            step = 2
                        }
                        else -> onDone()
                    }
                    busy = false
                }
            }) { Text(if (step == 2) "적어 두었어요" else "다음") }
        },
        dismissButton = { if (step != 2) TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 복구 코드를 크게 보여주는 상자 */
@Composable
fun RecoveryCodeBox(code: String, note: String) {
    Column {
        Text(note)
        Text(
            code,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
        Text("종이에 적어 안전한 곳에 보관해 주세요. 비밀번호를 잊었을 때 필요해요.", fontSize = 14.sp)
    }
}

/** 이번 주 요일별 현황 (앱용) */
@Composable
fun WeekRow(week: WeekSummary) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        week.days.forEachIndexed { i, d ->
            val bg = when (d.state) {
                DayState.DONE -> Color(0xFF8BD39A)
                DayState.PARTIAL -> Color(0xFFFFD866)
                DayState.BLIND -> Color(0xFFBDBDBD)
                DayState.TODAY -> Color(0xFFFFB866)
                DayState.FUTURE, DayState.NOT_STARTED -> Color(0x22888888)
            }
            Column(
                modifier = Modifier.weight(1f).background(bg, RoundedCornerShape(10.dp)).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(Fmt.WEEKDAYS[i], fontSize = 14.sp)
                Text(Fmt.dayMark(d), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Gap(w: Int = 8) = Spacer(Modifier.width(w.dp))
