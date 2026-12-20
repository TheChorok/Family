package com.familyapps.englishwidget

import android.app.Application
import android.content.Context
import com.familyapps.englishwidget.data.Store
import com.familyapps.englishwidget.system.MidnightScheduler

class EnglishApp : Application() {
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        // 프로세스가 뜰 때마다(앱·위젯·재부팅) 다음 자정 갱신을 예약. 같은 예약은 덮어씀.
        MidnightScheduler.schedule(this)
    }
}

/** 어디서나 저장소 접근 */
val Context.store: Store get() = (applicationContext as EnglishApp).store
