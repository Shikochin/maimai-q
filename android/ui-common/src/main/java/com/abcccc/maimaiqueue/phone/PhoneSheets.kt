package com.abcccc.maimaiqueue.phone

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.abcccc.maimaiqueue.SuccessText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.overSideMargins
import com.abcccc.maimaiqueue.Text

// Bottom sheets, rows and the result banner of the phone apps, shared with the management app
// since 2026-12-13 (moved from the player app unchanged).

// The bottom sheets of the phone (design 1.3): a handle, the 22 title (with the operation's icon
// where it has one), the 14 text, a notice, the content, the buttons, and 取消 or 关闭 at the bottom.

/**
 * A bottom sheet over the page. [dismissible] false while the terminal is being waited for: it
 * cannot be dragged down or closed with the back gesture (design 1.3, 3.2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value -> dismissible || value != SheetValue.Hidden }
    )
    // The sheet is a window of its own, which provides the screen's density again: without this
    // its text lost the apps' 86 % (player-app design 1.1) and was 16 % larger than the page's
    // (comparison with the management mockup, 2026-12-13).
    val pageDensity = LocalDensity.current
    val top = remember { com.abcccc.maimaiqueue.DialogSheetTop() }
    ModalBottomSheet(
        onDismissRequest = { if (dismissible) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = CardBackground,
        scrimColor = Color.Black.copy(alpha = .28f),
        dragHandle = {
            // The strip takes the tint of a tinted top (DialogTopArea), so the colour reaches the sheet's edge.
            Box(
                Modifier.fillMaxWidth().background(top.tone ?: CardBackground).padding(top = 8.dp, bottom = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(width = 36.dp, height = 5.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (top.tone != null) Color.Black.copy(alpha = .14f) else Separator)
                )
            }
        },
        properties = androidx.compose.material3.ModalBottomSheetProperties(
            securePolicy = SecureFlagPolicy.Inherit,
            shouldDismissOnBackPress = dismissible
        )
    ) {
        CompositionLocalProvider(LocalDensity provides pageDensity, com.abcccc.maimaiqueue.LocalDialogSheetTop provides top) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = SheetSideMargin).navigationBarsPadding()
                    .padding(bottom = 20.dp),
                content = content
            )
        }
    }
}

/** The left and right margin of a phone sheet's content. */
val SheetSideMargin = 20.dp

/**
 * Content drawn across the whole width of a phone sheet, over its margins: the terminal's menu and
 * dialog parts (a tinted top, the grey band), which pad themselves by the sheet's margin
 * (LocalDialogSidePadding).
 */
@Composable
fun SheetFullWidth(content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(com.abcccc.maimaiqueue.LocalDialogSidePadding provides SheetSideMargin) {
        Column(Modifier.overSideMargins(SheetSideMargin), content = content)
    }
}

/** The 22 title of a sheet; an operation with an icon carries it (OperationDialogTitle). */
@Composable
fun SheetTitle(title: String, icon: OperationIcon? = null, centred: Boolean = false) {
    if (icon != null) {
        OperationDialogTitle(title, icon)
    } else {
        Text(
            title,
            color = PrimaryText,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 28.sp,
            textAlign = if (centred) TextAlign.Center else null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SheetText(text: String, centred: Boolean = false, emphasized: String = "") {
    Text(
        emphasize(text, emphasized),
        color = SecondaryText,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        textAlign = if (centred) TextAlign.Center else null,
        modifier = Modifier.padding(top = 6.dp).fillMaxWidth()
    )
}


/**
 * A notice in a sheet, as the terminal's reminder in a dialog's top area (DialogWarning): amber, or
 * red for what cannot be undone.
 */
@Composable
fun SheetNotice(text: String, danger: Boolean = false, title: String? = null) {
    Column(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(com.abcccc.maimaiqueue.ControlRadius))
            .background(if (danger) NoShowStatusBackground else com.abcccc.maimaiqueue.WarningBackground)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        val color = if (danger) NoShowStatusColor else com.abcccc.maimaiqueue.WarningText
        if (title != null) Text(title, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
        Text(text, color = color, fontSize = 12.sp, lineHeight = 19.sp)
    }
}

/** The main button of a sheet, 52 high, 16 below the content. */
@Composable
fun SheetPrimary(text: String, onClick: () -> Unit, enabled: Boolean = true, danger: Boolean = false, icon: OperationIcon? = null) {
    Spacer(Modifier.height(16.dp))
    if (icon == null) {
        BarButton(text, onClick = onClick, enabled = enabled, danger = danger)
    } else {
        val background = when {
            !enabled -> com.abcccc.maimaiqueue.DisabledBackground
            danger -> com.abcccc.maimaiqueue.Destructive
            else -> SystemBlue
        }
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(background)
                .clickable(enabled = enabled, onClick = onClick),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val color = if (enabled) Color.White else TertiaryText
            Icon(icon.imageVector, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 取消, 关闭 or 返回 at the bottom of a sheet. */
@Composable
fun SheetTextButton(text: String, onClick: () -> Unit) {
    Box(Modifier.padding(top = 2.dp).fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = SystemBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * A row with a round mark for one choice among several, drawn as the terminal's radio list
 * ([com.abcccc.maimaiqueue.DialogChoiceList], the 延后游玩 style; 2026-12-22): a ring, the title,
 * at most one sentence. A grey row says [disabledReason] when tapped.
 */
@Composable
fun RadioRow(
    selected: Boolean,
    title: String,
    description: String?,
    enabled: Boolean = true,
    badge: String? = null,
    disabledReason: String? = null,
    onClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().background(if (selected) com.abcccc.maimaiqueue.SelectedRowBackground else Color.Transparent)
            .clickable {
                if (enabled) onClick() else com.abcccc.maimaiqueue.showDisabledActionReason(context, title, disabledReason)
            }
            .heightIn(min = com.abcccc.maimaiqueue.MinTouchTarget)
            .padding(
                start = com.abcccc.maimaiqueue.RowMarkStart,
                end = com.abcccc.maimaiqueue.QueueSpacing.L,
                top = com.abcccc.maimaiqueue.QueueSpacing.M,
                bottom = com.abcccc.maimaiqueue.QueueSpacing.M
            ),
        verticalAlignment = if (description.isNullOrEmpty()) Alignment.CenterVertically else Alignment.Top
    ) {
        com.abcccc.maimaiqueue.DialogRadio(selected, enabled, Modifier.padding(top = if (description.isNullOrEmpty()) 0.dp else 1.dp))
        Spacer(Modifier.width(com.abcccc.maimaiqueue.RowMarkGap))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = if (enabled) PrimaryText else TertiaryText,
                    fontSize = com.abcccc.maimaiqueue.QueueTextSize.Control,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 21.sp
                )
                // 推荐 (.rec): only on 本次游玩偏好 of a new registration.
                if (badge != null) {
                    Text(
                        badge,
                        color = SystemBlue,
                        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Label,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50)).background(SoftBlue).padding(horizontal = 7.dp, vertical = 1.dp)
                    )
                }
            }
            if (!description.isNullOrEmpty()) {
                Text(
                    description,
                    color = if (enabled) SecondaryText else TertiaryText,
                    fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

/**
 * A tick row as the terminal's (SoloPassingChoice): a sentence, its explanation, and an optional
 * “?” that explains more; its text starts where a [RadioRow]'s does. [named]: the title is a name
 * (a machine, a reminder), set as a row's title. [nested]: it belongs to the chosen radio row
 * above, whose tint it keeps, and stands under that row's text.
 */
@Composable
fun TickRow(
    checked: Boolean,
    title: String,
    description: String?,
    enabled: Boolean = true,
    onHelp: (() -> Unit)? = null,
    named: Boolean = false,
    nested: Boolean = false,
    onToggle: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (nested) com.abcccc.maimaiqueue.SelectedRowBackground else Color.Transparent)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(
                start = if (nested) com.abcccc.maimaiqueue.RowTextStart else com.abcccc.maimaiqueue.RowMarkStart,
                end = com.abcccc.maimaiqueue.QueueSpacing.L,
                top = if (nested) 2.dp else com.abcccc.maimaiqueue.QueueSpacing.M,
                bottom = com.abcccc.maimaiqueue.QueueSpacing.M
            ),
        verticalAlignment = if (description.isNullOrEmpty()) Alignment.CenterVertically else Alignment.Top
    ) {
        com.abcccc.maimaiqueue.TickBox(checked, enabled)
        Spacer(Modifier.width(if (nested) 10.dp else com.abcccc.maimaiqueue.RowMarkGap))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) PrimaryText else TertiaryText,
                fontSize = if (named) com.abcccc.maimaiqueue.QueueTextSize.Control else com.abcccc.maimaiqueue.QueueTextSize.Body,
                fontWeight = if (named) FontWeight.Medium else FontWeight.Normal,
                lineHeight = if (named) 21.sp else 20.sp
            )
            if (!description.isNullOrEmpty()) {
                Text(description, color = SecondaryText, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = if (named) 2.dp else 4.dp))
            }
        }
        if (onHelp != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(24.dp).clip(CircleShape).border(1.5.dp, SystemBlue, CircleShape).clickable(onClick = onHelp),
                contentAlignment = Alignment.Center
            ) { Text("?", color = SystemBlue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}


enum class BannerKind { SUCCESS, RUNNING, FAILURE }

data class ResultBanner(val kind: BannerKind, val title: String, val detail: String, val id: Long = System.nanoTime())

/**
 * The result banner under the title (design 1.5): green, blue or red; gone after 10 seconds.
 * With [keepWhileRunning] a blue banner stays until its result replaces it or it is closed (the
 * management app, which keeps following an operation: the banner vanished mid-wait there, and
 * the page moving under the finger sent taps to the wrong tile). The player app's blue banners
 * are final "still waiting" notes, so they close as the others do.
 */
@Composable
fun ResultBannerView(banner: ResultBanner, onClose: () -> Unit) = ResultBannerView(banner, keepWhileRunning = false, onClose = onClose)

/**
 * A result banner over the top of the page (U80): it comes and goes without moving the page under
 * the finger. [modifier] places it in the caller's Box, below the status bar; the page's own
 * margins and a shadow set it off the content under it.
 */
@Composable
fun FloatingResultBanner(banner: ResultBanner?, keepWhileRunning: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // The last banner, still drawn while it slides away.
    var shown by remember { mutableStateOf(banner) }
    if (banner != null) shown = banner
    AnimatedVisibility(
        visible = banner != null,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 }
    ) {
        shown?.let { ResultBannerView(it, keepWhileRunning, onClose, floating = true) }
    }
}

@Composable
fun ResultBannerView(banner: ResultBanner, keepWhileRunning: Boolean, onClose: () -> Unit) =
    ResultBannerView(banner, keepWhileRunning, onClose, floating = false)

@Composable
private fun ResultBannerView(banner: ResultBanner, keepWhileRunning: Boolean, onClose: () -> Unit, floating: Boolean) {
    LaunchedEffect(banner.id) {
        if (keepWhileRunning && banner.kind == BannerKind.RUNNING) return@LaunchedEffect
        kotlinx.coroutines.delay(10_000)
        onClose()
    }
    val color = when (banner.kind) {
        BannerKind.SUCCESS -> SuccessText
        BannerKind.RUNNING -> SystemBlue
        BannerKind.FAILURE -> NoShowStatusColor
    }
    Row(
        (if (floating) Modifier.padding(start = PageGutter, end = PageGutter, top = 8.dp).shadow(8.dp, RoundedCornerShape(14.dp)) else Modifier.padding(top = 12.dp))
            .fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBackground)
            .border(1.dp, Hairline, RoundedCornerShape(14.dp)).padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        // The mark alone, without a tinted circle behind it.
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            when (banner.kind) {
                BannerKind.SUCCESS -> Icon(com.abcccc.maimaiqueue.TickIcon, null, tint = color, modifier = Modifier.size(20.dp))
                BannerKind.FAILURE -> Icon(androidx.compose.material.icons.Icons.Filled.Close, null, tint = color, modifier = Modifier.size(20.dp))
                BannerKind.RUNNING -> CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(banner.title, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
            if (banner.detail.isNotEmpty()) {
                Text(banner.detail, color = SecondaryText, fontSize = 11.sp, lineHeight = 16.5.sp, modifier = Modifier.padding(top = 1.dp))
            }
        }
        // A banner kept while its operation is followed has no ×: it changes into the result
        // (the management mockup); the player app's banners keep theirs.
        if (!(keepWhileRunning && banner.kind == BannerKind.RUNNING)) {
            Box(Modifier.size(28.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Text("×", color = TertiaryText, fontSize = 18.sp)
            }
        }
    }
}

/** The page colour, for sheets that show a card on a grey ground. */
val SheetGround = PageBackground

/**
 * The line under a sheet's title and its sentences, as under the top area of the terminal's
 * dialogs (DialogTopArea): it stops at the margins, and the content under it starts 18 below.
 * A sheet that is only a title, a few sentences and its buttons has none (maintainer 2026-12-22:
 * the phone apps are drawn as the terminal).
 */
@Composable
fun SheetTopLine() {
    Spacer(Modifier.height(20.dp))
    androidx.compose.material3.HorizontalDivider(color = com.abcccc.maimaiqueue.DialogZoneLine, thickness = 1.dp)
    Spacer(Modifier.height(6.dp))
}

/**
 * 取消 and the confirming button side by side at the bottom of a sheet, as the terminal's dialogs
 * (DialogActions): the button says 确认 with the operation's icon; red where it removes something,
 * grey (and saying why when tapped) while it cannot be used.
 */
@Composable
fun SheetActions(
    confirmText: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    danger: Boolean = false,
    icon: OperationIcon? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
    cancelText: String = "取消"
) {
    com.abcccc.maimaiqueue.DialogActions(
        confirmText = confirmText,
        onConfirm = onConfirm,
        onCancel = onCancel,
        kind = when {
            !enabled -> com.abcccc.maimaiqueue.ConfirmKind.DISABLED
            danger -> com.abcccc.maimaiqueue.ConfirmKind.DESTRUCTIVE
            else -> com.abcccc.maimaiqueue.ConfirmKind.PRIMARY
        },
        icon = icon,
        disabledReason = disabledReason,
        cancelText = cancelText,
        top = 20.dp
    )
}
