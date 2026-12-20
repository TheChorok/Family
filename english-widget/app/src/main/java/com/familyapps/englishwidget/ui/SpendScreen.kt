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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyapps.englishwidget.store
import kotlinx.coroutines.launch
import java.time.Instant

/** 용돈 쓰기: 교환표에서 고르거나 금액 직접 입력 → 부모 비밀번호 → 차감 */
@Composable
fun SpendScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = context.store
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var amount by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("용돈 쓰기", onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("💰 ${Fmt.won(state.balance)}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            SectionTitle("교환표")
            if (state.exchange.isEmpty()) Text("교환표가 비어 있어요. 부모 설정에서 추가할 수 있어요.")
            for (item in state.exchange) {
                val enough = item.cost <= state.balance
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .alpha(if (enough) 1f else 0.45f)
                        .clickable(enabled = enough) {
                            amount = item.cost.toString()
                            memo = item.name
                        },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.name, fontSize = 19.sp, modifier = Modifier.weight(1f))
                        Text(Fmt.won(item.cost), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            SectionTitle("사용할 금액")
            AmountField(amount, { amount = it }, "금액")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(memo, { memo = it.take(30) }, label = { Text("어디에 썼나요? (예: 게임 30분)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val value = amount.toIntOrNull() ?: 0
            if (value > state.balance) Text("잔액보다 많아요", color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = value in 1..state.balance,
                onClick = { confirm = true },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("🔒 부모님 확인 후 사용하기", fontSize = 18.sp) }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirm) {
        val value = amount.toIntOrNull() ?: 0
        PinDialog(
            title = "${Fmt.won(value)} 사용",
            onDismiss = { confirm = false },
            onSuccess = {
                confirm = false
                scope.launch {
                    try {
                        store.update { store.engine.spend(it, Instant.now(), value, memo) }
                        toast(context, "${Fmt.won(value)}을 사용했어요")
                        amount = ""
                        memo = ""
                    } catch (e: IllegalArgumentException) {
                        toast(context, e.message ?: "사용할 수 없어요")
                    }
                }
            },
        )
    }
}
