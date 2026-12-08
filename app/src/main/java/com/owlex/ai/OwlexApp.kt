package com.owlex.ai

import android.app.Application
import com.owlex.ai.update.UpdateManager

class OwlexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        UpdateManager.init(this)
    }
}
