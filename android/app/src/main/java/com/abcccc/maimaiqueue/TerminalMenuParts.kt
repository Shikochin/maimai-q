package com.abcccc.maimaiqueue

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Parts of the redesigned personal and position menus (docs/reviews/personal-menu-independent-
 * 2026-12-21, index.html and position-menu.html): the lines of the information, the log rows,
 * and the grey band of what other players present do.
 */

/** The most important line of the information, 17 sp semibold; its parts share the line, spaced. */
@Composable
internal fun MenuHeadline(parts: List<Pair<String, Color>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        parts.forEach { (text, color) ->
            Text(text, color = color, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A line under the headline: the play partner or the preference, a wait under a status. */
@Composable
internal fun MenuSecondLine(text: String) {
    Text(
        text,
        color = SecondaryText,
        fontSize = QueueTextSize.Body,
        lineHeight = 20.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** A note of the information, 12 sp. */
@Composable
internal fun MenuNote(text: AnnotatedString, color: Color = SecondaryText) {
    Text(text, color = color, fontSize = QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
internal fun MenuNote(text: String, color: Color = SecondaryText) = MenuNote(AnnotatedString(text), color)

// ---------- the log rows ----------

/** How a log entry counts for the few rows of a registration's menu (README, 时间这一行做成日志). */
internal enum class MenuLogKind { JOIN, END, IMPORTANT, HIDDEN }

private val MENU_LOG_JOIN_TITLES = setOf("加入排队", "线上加入排队", "批量创建临时登记")
private val MENU_LOG_IMPORTANT_TITLES = setOf(
    "签到", "自动轮空一次", "调整等待顺序", "撤回至等待顺序", "补入至游玩位置", "推进至指定等待位置",
    "组成固定组合", "解除固定组合", "更改固定组合", "认领登记"
)

/**
 * Always shown: how the registration came (加入排队 and its kinds) and the latest 结束本轮. Shown
 * when there is room, newest first: what changed its place, its way of playing or where it goes.
 * Hidden: what the menu already says (states, preference, nickname), timers and counters.
 */
internal fun menuLogKind(title: String): MenuLogKind {
    val shown = shownAuditLogTitle(title)
    return when {
        shown in MENU_LOG_JOIN_TITLES -> MenuLogKind.JOIN
        shown == "结束本轮" || shown == "仅结束本轮" -> MenuLogKind.END
        shown in MENU_LOG_IMPORTANT_TITLES || shown.startsWith("记录未到场") ||
            shown.startsWith("转至") || shown.startsWith("自动转至") || shown.startsWith("回到") ->
            MenuLogKind.IMPORTANT
        else -> MenuLogKind.HIDDEN
    }
}

/** One row of a menu's log: the entry, and whether other entries lie between it and the row above. */
internal data class MenuLogRow(val line: RegistrationLogLine, val gapAbove: Boolean)

/**
 * At most four rows, newest first, 加入排队 always last; a row with hidden entries between it and
 * the one above gets a dashed line (maintainer's idea for the time line, kept for the rows). [lines]
 * is the registration's whole log, newest first.
 */
internal fun menuLogRows(lines: List<RegistrationLogLine>, maxRows: Int = 4): List<MenuLogRow> {
    val kinds = lines.map { menuLogKind(it.title) }
    val join = kinds.indices.lastOrNull { kinds[it] == MenuLogKind.JOIN }
    val end = kinds.indices.firstOrNull { kinds[it] == MenuLogKind.END }
    val room = maxRows - listOfNotNull(join, end).size
    val others = kinds.indices.filter { kinds[it] == MenuLogKind.IMPORTANT }.take(room.coerceAtLeast(0))
    // With none of those kinds (the join entry dropped by the 1000-entry limit, say), the newest
    // entry stands in, so that the whole log can still be reached from the menu.
    val chosen = (listOfNotNull(join, end) + others).sorted()
        .ifEmpty { if (lines.isEmpty()) emptyList() else listOf(0) }
    return chosen.mapIndexed { n, index ->
        MenuLogRow(lines[index], gapAbove = n > 0 && index - chosen[n - 1] > 1)
    }
}

/**
 * The log rows of a registration's menu, drawn as the rows of its log: the time, the operation's
 * icon, the title, how long ago within half an hour, and ›. Tapping a row opens that entry.
 */
@Composable
internal fun MenuLogBox(rows: List<MenuLogRow>, nowMillis: Long, onOpen: (String) -> Unit) {
    if (rows.isEmpty()) return
    val shape = RoundedCornerShape(ControlRadius)
    Column(Modifier.padding(top = QueueSpacing.M).fillMaxWidth().clip(shape).border(1.dp, Separator, shape)) {
        rows.forEachIndexed { index, row ->
            val entry = row.line.entry
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (entry != null) Modifier.clickable { onOpen(entry.id) } else Modifier)
                        .heightIn(min = 40.dp)
                        .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        entry?.let { auditLogClockText(it.timestampMillis) } ?: row.line.time,
                        color = TertiaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(42.dp)
                    )
                    Box(Modifier.width(22.dp), contentAlignment = Alignment.CenterStart) {
                        entry?.let(::auditLogIcon)?.let { OperationIconImage(it, PrimaryText, 18.dp) }
                    }
                    Text(
                        shownAuditLogTitle(row.line.title),
                        color = PrimaryText,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    entry?.let { menuLogAgo(it.timestampMillis, nowMillis) }?.let {
                        Text(it, color = TertiaryText, fontSize = QueueTextSize.Caption, maxLines = 1)
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TertiaryText.copy(alpha = .6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (index > 0) {
                    // The line starts at the title, as the log's own rows do; dashed over hidden entries.
                    Canvas(Modifier.fillMaxWidth().height(1.5.dp).padding(start = 84.dp)) {
                        if (row.gapAbove) {
                            drawLine(
                                color = Color(0xFFC7C7CC),
                                start = Offset(0f, size.height / 2),
                                end = Offset(size.width, size.height / 2),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                            )
                        } else {
                            drawLine(
                                color = DialogZoneLine,
                                start = Offset(0f, 0f),
                                end = Offset(size.width, 0f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                }
            }
        }
    }
}

/** How long ago, written only within half an hour (an older time stands in the first column). */
internal fun menuLogAgo(timestampMillis: Long, nowMillis: Long): String? {
    val difference = (nowMillis - timestampMillis).coerceAtLeast(0L)
    return when {
        difference < 60_000L -> "刚刚"
        difference <= 30 * 60_000L -> "${difference / 60_000L} 分钟前"
        else -> null
    }
}

// ---------- the grey band of the menus ----------

/** One cell of a menu's band: a “……时” condition, a sentence, a button, and maybe a small text button. */
internal data class MenuBandCell(
    val title: String,
    val description: String,
    val button: BandButton,
    /** A lesser choice under the button, such as 移除登记 under 未到场, centred, in small red text. */
    val textAction: BandButton? = null
)

/**
 * The grey band across a menu for what the other players present do: rows of one or two cells,
 * each with its button stretched under the text. Lines above and below it, between rows and
 * between the cells of a row.
 */
@Composable
internal fun MenuBand(rows: List<List<MenuBandCell>>, top: androidx.compose.ui.unit.Dp = 20.dp) {
    if (rows.isEmpty()) return
    Column(Modifier.padding(top = top).fillMaxWidth().background(PageBackground)) {
        HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
        rows.forEachIndexed { rowIndex, cells ->
            if (rowIndex > 0) HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
            val withTextAction = cells.any { it.textAction != null }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                cells.forEachIndexed { index, cell ->
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(MenuBandLine))
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(
                            start = if (index == 0) 24.dp else 16.dp,
                            end = if (index == cells.lastIndex) 24.dp else 16.dp,
                            top = 16.dp,
                            bottom = if (withTextAction) 10.dp else 18.dp
                        )
                    ) {
                        Text(cell.title, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(cell.description, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
                        Spacer(Modifier.height(12.dp))
                        Spacer(Modifier.weight(1f))
                        MenuBandButton(cell.button, Modifier.fillMaxWidth())
                        when {
                            cell.textAction != null -> MenuBandTextAction(cell.textAction)
                            // The cells of a row keep their buttons on one line.
                            withTextAction -> Spacer(Modifier.height(46.dp))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MenuBandLine, thickness = 1.dp)
    }
}

private val MenuBandLine = Color(0xFFE1E1E6)

@Composable
private fun MenuBandButton(button: BandButton, modifier: Modifier) {
    when (button.kind) {
        BandButtonKind.PRIMARY -> PrimaryButton(button.text, button.onClick, modifier, icon = button.icon)
        BandButtonKind.DANGER -> DangerSecondaryButton(button.text, button.onClick, modifier, icon = button.icon)
        BandButtonKind.BLUE -> SecondaryButton(button.text, button.onClick, modifier)
        BandButtonKind.DISABLED -> {
            val context = LocalContext.current
            Box(
                modifier.height(52.dp).clip(RoundedCornerShape(ControlRadius))
                    .background(DisabledBackground)
                    .clickable { showDisabledActionReason(context, button.text, button.disabledReason) },
                contentAlignment = Alignment.Center
            ) {
                ButtonIconAndText(button.text, button.icon, TertiaryText, QueueTextSize.Control)
            }
        }
    }
}

@Composable
private fun MenuBandTextAction(button: BandButton) {
    val context = LocalContext.current
    val enabled = button.kind != BandButtonKind.DISABLED
    val color = if (enabled) Destructive else TertiaryText
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(ControlRadius))
                .clickable {
                    if (enabled) button.onClick() else showDisabledActionReason(context, button.text, button.disabledReason)
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            button.icon?.let {
                OperationIconImage(it, color, 15.dp)
                Spacer(Modifier.width(5.dp))
            }
            Text(button.text, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
