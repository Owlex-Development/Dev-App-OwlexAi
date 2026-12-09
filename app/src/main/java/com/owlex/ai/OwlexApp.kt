package com.owlex.ai

import android.app.Application
import com.owlex.ai.linux.LinuxEnv
import com.owlex.ai.llm.Chats
import com.owlex.ai.llm.LlmEngine
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.update.UpdateManager

class OwlexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        LogUploader.init(this)
        UpdateManager.init(this)
        ModelDownloader.init(this)
        LlmEngine.init(this)
        LinuxEnv.init(this)
        com.owlex.ai.llm.Gemini.init(this)
        com.owlex.ai.projects.Projects.init(this)
        Chats.modelId = Settings.chatModel(this)
    }
}
