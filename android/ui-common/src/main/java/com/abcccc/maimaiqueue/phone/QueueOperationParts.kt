package com.abcccc.maimaiqueue.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.PageBackground
import com.abcccc.maimaiqueue.PositionBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text

// The parts of the queue operations that the management app and the player app draw alike
// (玩家操作现场队列, plan 5.1: “确认弹窗和未到场卡片直接用管理端重新设计时写好的那一套…移到
// ui-common”): the grey panels of a position (屏幕记录与现场不一致时, 玩家不在现场时) with their
// button, the choice cards of 未到场 and 延后游玩, the outline buttons of 结束本轮游玩, and the
// player app's own two: the operator's line and 在现场扫码后可以操作.

/**
 * [text] with its last word and full stop kept on one line, so a narrow panel never leaves one
 * character such as "用。" on a line of its own (2026-12-13). Only an ending of Chinese characters
 * is joined: word joiners would stop the spacing around Latin text.
 */
fun panelDescription(text: String): String {
    val tail = text.takeLast(3)
    val chinese = tail.none { it == ' ' || (it.code < 0x2E80 && it.isLetterOrDigit()) }
    return if (text.length > 6 && chinese) text.dropLast(3) + keptTogether(tail) else text
}

/** [text] that never breaks inside: its spaces non-breaking, its characters joined. */
fun keptTogether(text: String): String =
    buildString {
        val spaced = text.replace(' ', ' ')
        var index = 0
        while (index < spaced.length) {
            if (index > 0) append('⁠')
            val next = index + Character.charCount(spaced.codePointAt(index))
            append(spaced, index, next)
            index = next
        }
    }

/**
 * A grey panel (.panel .one): its heading, then what it is for with its one button on the right,
 * as the mockup draws every panel of the menus (a full-width button under the text was not).
 */
@Composable
fun QueuePanel(
    title: String?,
    description: String?,
    top: Dp = 12.dp,
    button: @Composable () -> Unit
) {
    Column(
        Modifier.padding(top = top).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PageBackground)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // The mockup draws this panel 12 high on screen (its style came from the terminal's,
        // never shrunk to 86 %), so 14 here; 2026-12-13.
        if (title != null) {
            Text(title, color = SecondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
        }
        Row(Modifier.padding(top = if (title != null) 4.dp else 0.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                panelDescription(description.orEmpty()),
                color = SecondaryText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            button()
        }
    }
}

/** A white button of a panel; a grey one stays tappable so that it can say why. */
@Composable
fun QueuePanelButton(
    text: String,
    icon: OperationIcon?,
    danger: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val color = when {
        !enabled -> TertiaryText
        danger -> Destructive
        else -> SystemBlue
    }
    Row(
        Modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(CardBackground).clickable(onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let {
            OperationIconImage(it, color, 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** A card of a choice (延后游玩, 未到场): title, a coloured summary or why it is grey, the facts. */
@Composable
fun QueueChoiceCard(
    title: String,
    summary: String,
    facts: List<Pair<String, String>>,
    reason: String,
    destructive: Boolean = false,
    titleIcon: OperationIcon? = null,
    onClick: () -> Unit
) {
    val enabled = reason.isEmpty()
    Column(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (enabled) CardBackground else PageBackground)
            .border(1.dp, Separator, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val titleColor = when {
                !enabled -> TertiaryText
                destructive -> Destructive
                else -> PrimaryText
            }
            titleIcon?.let {
                OperationIconImage(it, titleColor, 18.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(title, color = titleColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp, modifier = Modifier.weight(1f))
            if (enabled) RowChevron(20.dp)
        }
        Text(
            if (enabled) summary else reason,
            color = when {
                !enabled -> TertiaryText
                destructive -> Destructive
                else -> AbsenceStatusColor
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 18.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
        facts.forEach { (label, fact) ->
            Row(Modifier.padding(top = 3.dp)) {
                Text(label, color = TertiaryText, fontSize = 11.5.sp, lineHeight = 16.5.sp, modifier = Modifier.width(48.dp))
                Spacer(Modifier.width(6.dp))
                Text(fact, color = SecondaryText, fontSize = 11.5.sp, lineHeight = 16.5.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * A white outline button under the main one of a sheet, 48 high (结束本轮游玩's other two ways);
 * the management mockup spaces it 9 with an 18 icon, the player app's (.outline-btn) 10 with 16.
 */
@Composable
fun OutlineSheetButton(
    text: String,
    icon: OperationIcon?,
    danger: Boolean,
    top: Dp = 9.dp,
    iconSize: Dp = 18.dp,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val color = if (danger) Destructive else SystemBlue
    Row(
        Modifier.padding(top = top).fillMaxWidth().height(48.dp).clip(shape).background(CardBackground)
            .border(1.dp, if (danger) Color(0xFFFFC9C5) else Color(0xFFB8D7FF), shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let {
            OperationIconImage(it, color, iconSize)
            Spacer(Modifier.width(if (iconSize < 18.dp) 6.dp else 8.dp))
        }
        Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Who enters the playing position next, in 结束本轮游玩 (mockup .nextrow): the position's name in a
 * 78 column on the left, its registrations' tiles on the right.
 */
@Composable
fun NextGroupRow(label: String, tiles: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 58.dp).clip(shape).background(PositionBackground)
            .border(1.dp, Separator, shape).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = PrimaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 18.sp,
            modifier = Modifier.width(78.dp).padding(start = 8.dp)
        )
        Spacer(Modifier.width(6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), content = tiles)
    }
}

/** The line that names who operates, above a confirmation's button (mockup .opnote). */
@Composable
fun OperatorNote(text: String) {
    Text(text, color = SecondaryText, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 12.dp).fillMaxWidth())
}

/**
 * 在现场扫码后可以操作 (mockup .gate, P10): what to do before the operations can be used, with a
 * blue 扫码 on the right. [onScan] null: a reason alone (an offline terminal, a blocked account)
 * in a grey box, as the website draws it (the mockup draws only the scan).
 */
@Composable
fun OperationGate(title: String?, text: String, onScan: (() -> Unit)?) {
    val scan = onScan != null
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (scan) SoftBlue else PageBackground)
            .padding(start = 13.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            if (title != null) {
                Text(title, color = SystemBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
            }
            Text(
                text,
                color = SecondaryText,
                fontSize = if (title != null) 13.sp else 14.sp,
                lineHeight = if (title != null) 19.sp else 20.sp,
                modifier = Modifier.padding(top = if (title != null) 1.dp else 0.dp)
            )
        }
        if (onScan != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(SystemBlue)
                    .clickable(onClick = onScan).padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("扫码", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/**
 * 此位置中的登记, its line, and on the right [action] in red with its icon (移除登记, 移除这组登记),
 * grey when [enabled] is false; a grey one stays tappable so that it can say why.
 */
@Composable
fun PositionRegistrationsHeading(top: Dp, action: String?, icon: OperationIcon?, enabled: Boolean, onAction: () -> Unit) {
    Row(Modifier.padding(top = top).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("此位置中的登记", color = SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(SectionLine))
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            val color = if (enabled) Destructive else TertiaryText
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon?.let {
                    OperationIconImage(it, color, 12.dp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(action, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
