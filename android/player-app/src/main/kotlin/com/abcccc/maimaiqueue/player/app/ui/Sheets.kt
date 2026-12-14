package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.SecureFlagPolicy
import com.abcccc.maimaiqueue.AbsenceStatusBackground
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.NoShowStatusBackground
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.OperationDialogTitle
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PageBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SuccessBackground
import com.abcccc.maimaiqueue.SuccessText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.TestNotice

/** In a sheet that offers operations, while a test is shown. */
@Composable
fun TestSheetNotice() {
    if (LocalTesting.current) SheetNotice(TestNotice.LINE)
}

/** What an explanation sheet shows; [countdownSeconds] 5 when it opened by itself on first use, 0 from “?”. */
data class Explanation(
    val title: String,
    val blocks: List<com.abcccc.maimaiqueue.player.DetailBlock>,
    val countdownSeconds: Int
)

/**
 * The explanation of a tick box (the website's PairedQueueIntroduction): opened by “?” at any
 * time, and by itself the first time the box is ticked, when it can be closed after 5 seconds.
 */
@Composable
fun ExplanationSheet(explanation: Explanation, onClose: () -> Unit) {
    var remaining by androidx.compose.runtime.remember(explanation) { androidx.compose.runtime.mutableIntStateOf(explanation.countdownSeconds) }
    LaunchedEffect(explanation) {
        while (remaining > 0) {
            kotlinx.coroutines.delay(1_000)
            remaining -= 1
        }
    }
    AppSheet(onDismiss = { if (remaining == 0) onClose() }, dismissible = remaining == 0) {
        SheetTitle(explanation.title)
        explanation.blocks.forEach { block ->
            SheetText(block.text)
            block.items.forEach { item ->
                Row(Modifier.padding(start = 6.dp, top = 4.dp)) {
                    Text("·", color = SecondaryText, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(item, color = SecondaryText, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
        SheetPrimary(com.abcccc.maimaiqueue.player.PairedQueueCopy.DETAILS_CLOSE, onClick = onClose, enabled = remaining == 0)
        // As on the website: the button keeps its name and the seconds are written under it.
        if (remaining > 0) PageNote(com.abcccc.maimaiqueue.player.PairedQueueCopy.detailsCountdown(remaining), centred = true, top = 8.dp)
    }
}

/** Waiting for the terminal (A8): the spinner, the website's sentence and 在后台等待. */
@Composable
fun WaitingContent(onBackground: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 22.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = SystemBlue, trackColor = SoftBlue, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
    }
    PageNote(com.abcccc.maimaiqueue.player.QueueCommandRunner.QUEUE_COMMAND_SUBMITTED_NOTICE, centred = true)
    Spacer(Modifier.height(14.dp))
    BarButton("在后台等待", onClick = onBackground, secondary = true)
}

