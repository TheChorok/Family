package com.familyapps.englishwidget.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import family.english.core.ParentLock
import family.english.core.Wordbook
import kotlinx.coroutines.launch

/** 처음 실행: 레벨 선택 → 부모 비밀번호 → 복구 코드 */
@Composable
fun SetupScreen() {
    val context = LocalContext.current
    val store = context.store
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    var book by remember { mutableStateOf<Wordbook?>(null) }
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val code = remember { ParentLock.newRecoveryCode() }
    var wrote by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        Text("오늘의 영어", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("하루 3문제, 꾸준히 하면 용돈이 쌓여요 💰", fontSize = 16.sp)
        Spacer(Modifier.height(20.dp))

        when (step) {
            0 -> {
                Text("1. 레벨을 골라 주세요", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (store.bookList.isEmpty()) {
                    Text("단어장 파일이 없어요. 앱을 다시 설치해 주세요.", color = MaterialTheme.colorScheme.error)
                }
                for (b in store.bookList) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { book = b; step = 1 },
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text(b.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            if (b.description.isNotBlank()) Text(b.description, fontSize = 14.sp)
                            Text("단어 ${b.words.size}개 · 표현 ${b.phrases.size}개", fontSize = 13.sp)
                        }
                    }
                }
            }
            1 -> {
                Text("2. 부모 비밀번호 만들기", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("용돈 사용, 금액 변경, 백업 복원에 필요해요. 아이에게는 알려주지 마세요.", fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                PinField(pin1, { pin1 = it }, "비밀번호 숫자 4자리")
                Spacer(Modifier.height(8.dp))
                PinField(pin2, { pin2 = it }, "한 번 더 입력")
                if (pin2.length == 4 && pin1 != pin2) {
                    Text("두 비밀번호가 달라요", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(16.dp))
                Row {
                    Button(onClick = { step = 0 }) { Text("이전") }
                    Gap()
                    Button(enabled = pin1.length == 4 && pin1 == pin2, onClick = { step = 2 }) { Text("다음") }
                }
            }
            else -> {
                Text("3. 복구 코드", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                RecoveryCodeBox(code, "비밀번호를 잊었을 때 이 코드로 새로 만들 수 있어요. 지금 한 번만 보여요.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = wrote, onCheckedChange = { wrote = it })
                    Text("종이에 적어 두었어요")
                }
                Spacer(Modifier.height(12.dp))
                Text("선택한 레벨: ${book?.title}", fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                Row {
                    Button(onClick = { step = 1 }) { Text("이전") }
                    Gap()
                    Button(
                        enabled = wrote && !busy && book != null,
                        onClick = {
                            scope.launch {
                                busy = true
                                store.setup(book!!, pin1, code)
                                busy = false
                                requestPinWidget(context)
                            }
                        },
                    ) { Text("시작하기 🎉") }
                }
            }
        }
    }
}
