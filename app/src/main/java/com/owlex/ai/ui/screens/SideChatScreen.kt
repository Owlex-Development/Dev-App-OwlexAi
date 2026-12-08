package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSpace

/** The side chat as its own page, opened from the Apps grid. */
@Composable
fun SideChatScreen(onBack: () -> Unit, onManageModels: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ScreenTopBar("Side chat", onBack)
        Column(Modifier.weight(1f).padding(bottom = OwlexSpace.xs)) {
            AppContent(APPS.first { it.id == "sidechat" }, onManageModels)
        }
    }
}
