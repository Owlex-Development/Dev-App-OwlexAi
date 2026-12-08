package com.owlex.ai

import android.app.Application
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.update.UpdateManager

class OwlexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        LogUploader.init(this)
        UpdateManager.init(this)
        ModelDownloader.init(this)
    }
}
