package com.lvdong.fit

import android.app.Application
import com.lvdong.fit.data.Engine

class LvdongApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Engine.init(this).start()
    }
}
