package com.lvdong.fit

import android.app.Application
import com.lvdong.fit.data.Engine
import com.lvdong.fit.update.UpdateManager

class LvdongApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Engine.init(this).start()
        UpdateManager.init(this)
    }
}
