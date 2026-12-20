package com.familyapps.englishwidget.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.familyapps.englishwidget.store
import com.familyapps.englishwidget.widget.EnglishWidgetReceiver
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

class MainActivity : ComponentActivity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        scope.launch { store.refresh() }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

enum class Screen { Home, History, Spend, Parent }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(primary = Color(0xFFFFB24D), secondary = Color(0xFF9DC3FF), background = Color(0xFF1C1B1F), surface = Color(0xFF1C1B1F))
    } else {
        lightColorScheme(primary = Color(0xFFE07A00), secondary = Color(0xFF2F6FD0), background = Color(0xFFFFF8EC), surface = Color(0xFFFFF8EC))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val store = context.store
    val state by store.state.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var askParentPin by remember { mutableStateOf(false) }

    // 화면이 켜져 있는 동안 1분마다 날짜 확인 (자정 넘김 대비)
    LaunchedEffect(Unit) {
        while (true) {
            store.refresh()
            delay(60_000)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.safeDrawingPadding()) {
            if (state.profile == null) {
                SetupScreen()
            } else {
                val view = store.engine.view(state, Instant.now())
                BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
                when (screen) {
                    Screen.Home -> HomeScreen(
                        view = view,
                        onHistory = { screen = Screen.History },
                        onSpend = { screen = Screen.Spend },
                        onParent = { askParentPin = true },
                    )
                    Screen.History -> HistoryScreen(onBack = { screen = Screen.Home })
                    Screen.Spend -> SpendScreen(onBack = { screen = Screen.Home })
                    Screen.Parent -> ParentScreen(onBack = { screen = Screen.Home })
                }
            }
        }
    }

    if (askParentPin) {
        PinDialog(
            title = "부모 설정",
            onDismiss = { askParentPin = false },
            onSuccess = {
                askParentPin = false
                screen = Screen.Parent
            },
        )
    }
}

/** 홈 화면에 위젯 추가 요청 (런처가 지원하는 경우 확인 창이 뜸) */
fun requestPinWidget(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ok = manager.isRequestPinAppWidgetSupported &&
        manager.requestPinAppWidget(ComponentName(context, EnglishWidgetReceiver::class.java), null, null)
    if (!ok) {
        Toast.makeText(context, "홈 화면을 길게 누르고 [위젯] → '오늘의 영어'를 추가해 주세요", Toast.LENGTH_LONG).show()
    }
}

fun toast(context: Context, msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
