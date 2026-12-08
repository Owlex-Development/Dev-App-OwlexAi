package com.owlex.ai.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.owlex.ai.models.ModelCatalog
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.models.OfflineModel
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import java.util.Locale

/** What this phone has, which models suit it, and how the Models app works. */
@Composable
fun ModelsHelpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val device = remember { DeviceInfo.read(context) }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopBar("About models", onBack)
        Column(
            Modifier
                .fillMaxSize()
                .edgeFade()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade)
        ) {
            Label("This phone")
            Group {
                InfoRow(Iconsax.Mobile, "Device", device.name)
                InfoRow(Iconsax.Cpu, "Processor", "${device.cores} cores · ${device.abi}")
                InfoRow(Iconsax.Ram, "Memory (RAM)", "${gb(device.totalRam)} total · ${gb(device.availableRam)} free now")
                InfoRow(Iconsax.Driver, "Free storage", gb(device.freeStorage))
                InfoRow(Iconsax.InfoCircle, "Android", device.android)
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            Label("Speed test")
            SpeedTest()

            Spacer(Modifier.height(OwlexSpace.xl))
            Label("Which models suit it")
            Group {
                ModelCatalog.models.forEach { model ->
                    val fit = Fit.of(model, device)
                    Row(Modifier.padding(OwlexSpace.md), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(fit.color))
                        Spacer(Modifier.width(OwlexSpace.sm))
                        Column(Modifier.weight(1f)) {
                            Text(model.name, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                            Text(fit.label, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                        }
                        Text(
                            String.format(Locale.US, "%.1f GB", model.sizeBytes / 1e9),
                            style = OwlexType.Hint,
                            color = OwlexColors.TextTertiary
                        )
                    }
                }
            }
            Spacer(Modifier.height(OwlexSpace.xs))
            Text(
                "A model needs about its own size in free memory while it runs, plus room for the " +
                    "phone. Smaller models answer faster; larger ones answer better.",
                Modifier.padding(horizontal = OwlexSpace.xxs),
                style = OwlexType.Hint,
                color = OwlexColors.TextTertiary
            )

            Spacer(Modifier.height(OwlexSpace.xl))
            Label("What you can do")
            Group {
                Feature(Iconsax.Import, "Download and resume", "Pause any time; resuming continues from where it stopped, even after closing the app.")
                Feature(Iconsax.Lamp, "Chat offline", "Pick a downloaded model in the chat's model menu. Nothing leaves your phone.")
                Feature(Iconsax.MessageText, "Side chat", "Ask about terms or ideas from your main chat; it reads that conversation to answer.")
                Feature(Iconsax.Export, "Export", "Copy a model to any folder, for other apps or a backup.")
                Feature(Iconsax.Trash, "Delete", "Free the space; you can download it again later.")
            }
        }
    }
}

/** What the Models help page shows about the phone. */
private data class DeviceInfo(
    val name: String,
    val android: String,
    val cores: Int,
    val abi: String,
    val totalRam: Long,
    val availableRam: Long,
    val freeStorage: Long
) {
    companion object {
        fun read(context: Context): DeviceInfo {
            val memory = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
            return DeviceInfo(
                name = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
                android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                cores = Runtime.getRuntime().availableProcessors(),
                abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?",
                totalRam = memory.totalMem,
                availableRam = memory.availMem,
                freeStorage = runCatching { StatFs(ModelDownloader.folder().path).availableBytes }.getOrDefault(0L)
            )
        }
    }
}

/** How well a model suits the phone, from its memory. */
private enum class Fit(val label: String) {
    Good("Runs well"),
    Slow("Runs, but may be slow or close other apps"),
    TooBig("Too large for this phone's memory");

    val color: Color
        get() = when (this) {
            Good -> Color(0xFF1DB954)
            Slow -> Color(0xFFFFB020)
            TooBig -> Color(0xFFE5484D)
        }

    companion object {
        fun of(model: OfflineModel, device: DeviceInfo): Fit {
            val ratio = device.totalRam.toDouble() / model.sizeBytes
            return when {
                ratio >= 5 -> Good
                ratio >= 3 -> Slow
                else -> TooBig
            }
        }
    }
}

private fun gb(bytes: Long) = String.format(Locale.US, "%.1f GB", bytes / 1e9)

@Composable
private fun Label(text: String) {
    Text(
        text.uppercase(),
        Modifier.padding(start = OwlexSpace.xxs, bottom = OwlexSpace.xs),
        style = OwlexType.Label,
        color = OwlexColors.TextTertiary
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadius.CardShape, 6.dp)
            .clip(OwlexRadius.CardShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
    ) { content() }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.padding(OwlexSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = OwlexColors.Icon)
        Spacer(Modifier.width(OwlexSpace.sm))
        Text(label, Modifier.weight(1f), style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
        Text(value, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(OwlexSpace.md)) {
        Icon(icon, null, Modifier.size(22.dp), tint = OwlexColors.Icon)
        Spacer(Modifier.width(OwlexSpace.sm))
        Column {
            Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Text(text, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        }
    }
}
