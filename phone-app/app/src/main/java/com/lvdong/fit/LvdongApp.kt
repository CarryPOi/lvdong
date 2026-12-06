package com.lvdong.fit

import android.app.Application
import com.lvdong.fit.ai.AiRepository
import com.lvdong.fit.data.Engine
import com.lvdong.fit.update.UpdateManager

class LvdongApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AiRepository.init(this)
        Engine.init(this).start()
        UpdateManager.init(this)
    }
}
