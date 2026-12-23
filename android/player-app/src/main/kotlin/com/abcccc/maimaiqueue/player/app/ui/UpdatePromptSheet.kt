package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.player.MobileUpdate
import com.abcccc.maimaiqueue.player.MobileUpdatePrompt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * P9 发现新版本 (design 4.8): a newer app offered by the current venue. [registrationText] is the
 * line for a player with a registration (MobileUpdatePrompt.registrationText).
 */
@Composable
fun UpdatePromptSheet(
    update: MobileUpdate,
    registrationText: String?,
    onDownload: () -> Unit,
    onLater: () -> Unit
) {
    AppSheet(onDismiss = onLater) {
        SheetTitle(MobileUpdatePrompt.title(update))
        listOfNotNull(MobileUpdatePrompt.TEXT, registrationText).forEach { message ->
            Text(
                text = message,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        SheetPrimary(MobileUpdatePrompt.DOWNLOAD, onClick = onDownload)
    }
}
