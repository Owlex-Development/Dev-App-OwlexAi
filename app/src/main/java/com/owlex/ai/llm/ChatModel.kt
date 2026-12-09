package com.owlex.ai.llm

import com.owlex.ai.models.OfflineModel

/** A model the chat can use: one on the phone, or one of Google's with the user's key. */
sealed interface ChatModel {
    /** Saved as the picked model; Google's start with "gemini:". */
    val id: String
    /** As the picker shows it. */
    val name: String

    data class Local(val model: OfflineModel) : ChatModel {
        override val id get() = model.id
        override val name get() = model.name.substringBefore(" Instruct")
    }

    data class Cloud(val model: Gemini.Model) : ChatModel {
        override val id get() = "gemini:" + model.id
        override val name get() = model.name
    }
}
