package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.DialogListBox
import com.abcccc.maimaiqueue.DialogListDivider
import com.abcccc.maimaiqueue.DialogNavItem
import com.abcccc.maimaiqueue.OperationIcon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.abcccc.maimaiqueue.phone.*
import com.abcccc.maimaiqueue.phone.SheetTopLine

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.player.QueueSnapshot

// The sheets of joining: J0 加入排队 and N3 允许 maimai Q 在后台运行.

/** J0 加入排队: scanning the terminal's code, or 线上登记 (grey with the website's reason when closed). */
@Composable
fun JoinChooserSheet(view: QueueView, onScan: () -> Unit, onOnline: () -> Unit, onClose: () -> Unit) {
    val pageState = view.state
    val onlineOpen = pageState != null && QueueSnapshot.onlineRegistrationAvailable(pageState)
    AppSheet(onDismiss = onClose) {
        SheetTitle("加入排队", OperationIcon.JOIN_QUEUE)
        SheetTopLine()
        TestSheetNotice()
        Spacer(Modifier.height(12.dp))
        // The terminal's list of ways (DialogNavItem), as 与朋友共同游玩 there.
        DialogListBox {
            DialogNavItem("扫描现场终端上的二维码", "扫描现场终端首页的二维码后，在手机上选择机台。提交成功后无需签到。", onScan)
            DialogListDivider()
            // Under a button title the small text is a whole sentence (copy table J0).
            val summary = (pageState?.let(QueueSnapshot::onlineRegistrationSummary) ?: "现场终端离线，暂不能线上加入排队") + "。"
            DialogNavItem("线上加入排队", summary, onOnline, enabled = onlineOpen, disabledReason = summary)
        }
        SheetTextButton("取消", onClose)
    }
}

/** N3 允许 maimai Q 在后台运行, once after reminders were first switched on (design 3.5). */
@Composable
fun BackgroundRunningSheet(onSettings: () -> Unit, onClose: () -> Unit) {
    AppSheet(onDismiss = onClose) {
        SheetTitle("允许 maimai Q 在后台运行")
        SheetText("部分手机会在锁屏后结束后台应用，导致排队提醒延迟或丢失。请在系统设置中允许 maimai Q 在后台运行，并关闭对它的省电限制。")
        SheetText("设置项的名称和位置因手机品牌而异。")
        SheetPrimary("前往设置", onClick = onSettings)
        SheetTextButton("暂不设置", onClose)
    }
}
