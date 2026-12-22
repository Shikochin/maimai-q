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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.PlayingPositionBorderColor
import com.abcccc.maimaiqueue.PositionBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.WarningText
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit

// The queue's rows and blocks of the phone apps (player app design 4.2), shared with the
// management app since 2026-12-13 so both draw the same machine cards.

/** A machine's name as the terminal's home heads it: its remark (左侧·) in grey, 机台 A in black. */
fun machineHeadingText(name: String): AnnotatedString {
    val dot = name.lastIndexOf('·')
    if (dot <= 0) return AnnotatedString(name)
    return buildAnnotatedString {
        withStyle(SpanStyle(color = SecondaryText, fontWeight = FontWeight.Medium)) { append(name.substring(0, dot + 1)) }
        append(name.substring(dot + 1))
    }
}

/** The orange border of a playing position past its planned time. */
val OvertimeBorder = Color(0xFFF0B35B)

/** A position as one compact row (design 4.2): name and time on the left, its registrations on the right. */
@Composable
fun PositionRow(
    label: String,
    sub: String?,
    playing: Boolean,
    overtime: Boolean,
    onClick: (() -> Unit)? = null,
    tiles: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 64.dp).clip(shape)
            .background(if (playing) SoftBlue else PositionBackground)
            .border(if (overtime) 2.dp else 1.dp, if (overtime) OvertimeBorder else if (playing) PlayingPositionBorderColor else Separator, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(78.dp).padding(start = 8.dp)) {
            Text(label, color = if (playing) SystemBlue else SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
            if (sub != null) {
                Text(positionSubKeptTogether(sub), color = if (overtime) WarningText else SecondaryText, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 15.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.width(6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), content = tiles)
    }
}


/**
 * [sub] with its words kept whole (U84): at a large font size the narrow column breaks between
 * words, never inside 分钟 or 游玩 (已游玩 86 分 / 钟). A number keeps to its unit. Only words that
 * fit the column at 130 % are joined, so nothing is pushed past its edge.
 */
fun positionSubKeptTogether(sub: String): String {
    var text = sub.replace(Regex("""(\d+) (小时|分钟)"""), "$1\u00A0$2")
    POSITION_SUB_WORDS.forEach { word -> text = text.replace(word, word.toList().joinToString("\u2060")) }
    return text
}

private val POSITION_SUB_WORDS = listOf("已游玩", "可以游玩", "很快", "可能", "最快", "分钟", "小时", "已暂停")

/** A tile's line, [height] high whatever font draws it; [text] gets the modifier that centres it. */
@Composable
private fun TileLine(height: TextUnit, modifier: Modifier = Modifier, text: @Composable (Modifier) -> Unit) {
    val boxHeight = with(LocalDensity.current) { height.toDp() }
    Box(modifier.height(boxHeight), contentAlignment = Alignment.CenterStart) {
        text(Modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true))
    }
}

/**
 * A registration's block (design 4.2): nickname 17 and its small line 12 in [background] and
 * [smallColor] (the colours of its state); [own] with a blue border, [busy] with a small spinner
 * while the terminal is waited for (management app).
 */
@Composable
fun RegistrationTile(
    name: String,
    smallLine: String,
    background: Color,
    smallColor: Color,
    own: Boolean,
    preview: Boolean,
    /** The only block of its position: it takes the whole row (U55). */
    alone: Boolean,
    modifier: Modifier,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        // As wide as its share of the row, at most 200 (mockup .tile); a lone block the whole row.
        modifier.then(if (alone) Modifier else Modifier.widthIn(max = 200.dp)).fillMaxWidth().clip(shape).background(background)
            .then(if (own) Modifier.border(2.dp, SystemBlue, shape) else Modifier)
            .then(if (preview) Modifier.alpha(.85f) else Modifier)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Column(Modifier.padding(end = if (busy) 18.dp else 0.dp)) {
            // Each line exactly its line height: Android makes a line taller for a fallback
            // font, so a Chinese name took 56 px where a Latin one took 50, and the lines under
            // two names side by side were 2 apart (comparison with the management mockup,
            // 2026-12-13).
            TileLine(22.sp) {
                Text(name, color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, maxLines = 1, modifier = it)
            }
            TileLine(16.sp, Modifier.padding(top = 2.dp)) {
                Text(
                    smallLine,
                    color = smallColor,
                    fontSize = 12.sp,
                    fontWeight = if (smallColor == SecondaryText) FontWeight.Normal else FontWeight.Medium,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    modifier = it
                )
            }
        }
        if (busy) {
            androidx.compose.material3.CircularProgressIndicator(
                color = SystemBlue,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.TopEnd).size(14.dp)
            )
        }
    }
}
