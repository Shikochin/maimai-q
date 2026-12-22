package com.abcccc.maimaiqueue

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/**
 * One colour for both signs on every client, not blue and pink (maintainer 2026-12-22: “性别符号统一
 * 改成黑色……去掉彩色”, “如果太过抢夺焦点，就改成灰色”): in black it stood out as much as the nickname, so it
 * is the grey of secondary text. On a row that is greyed out it is as grey as the nickname. The
 * website has the same, --q-gender and --gender.
 */
val GenderMarkColor: Color = SecondaryText

/** The height of the sign as a share of the nickname's size: as high as the letters. */
const val GENDER_MARK_HEIGHT_EM = 0.74f

/**
 * How far the sign goes below the baseline: about 1 px at 14 (maintainer 2026-12-22: “两个符号都向下大约
 * 一个像素”). Standing exactly on the baseline it looked too high beside the name.
 */
const val GENDER_MARK_DROP_EM = 0.07f

/** The room between the nickname and the sign, as a share of the nickname's size. */
const val GENDER_MARK_GAP_EM = 0.38f

/** The no-break space before the sign in a nickname's own text, about as wide in the font. */
private const val NO_BREAK_SPACE_EM = 0.25f

/**
 * The two signs, drawn and not taken from the font, whose ♂ and ♀ look different and sit at
 * another height on every device. The arrow of ♂ leans 45° to the upper right, ♀ stands upright,
 * and both are level with the name (maintainer 2026-12-22: “上下与文字齐平”, “只有男倾斜45度，女还是保持
 * 竖直”). Each drawing is 20 high and fills its grid to the edge; ♀ is narrower, so that both begin
 * equally far from the name. The website has the same paths (GenderMark.vue).
 */
private fun genderVector(name: String, width: Float, path: String): ImageVector =
    ImageVector.Builder(name, defaultWidth = width.dp, defaultHeight = 20.dp, viewportWidth = width, viewportHeight = 20f)
        .addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
        .build()

private val MaleMark by lazy {
    genderVector("Male", 20f, "M12.9 13 a5.9 5.9 0 1 1 -11.8 0 a5.9 5.9 0 1 1 11.8 0 z M11.17 8.83 L18.9 1.1 M12.7 1.1 H18.9 V7.3")
}
private val FemaleMark by lazy {
    genderVector("Female", 14f, "M12.9 7 a5.9 5.9 0 1 1 -11.8 0 a5.9 5.9 0 1 1 11.8 0 z M7 12.9 V18.9 M3.7 15.9 H10.3")
}

/** The width of the sign for its height. */
private fun genderMarkAspect(gender: String?): Float = if (gender == "MALE") 1f else 0.7f

/** Whether a sign follows the nickname; nothing for 不愿透露. */
fun hasGenderMark(gender: String?): Boolean = gender == "MALE" || gender == "FEMALE"

/**
 * The sign after a nickname of [fontSize] in the same row. The nickname needs
 * `Modifier.alignByBaseline()`: the sign stands on the same baseline.
 */
@Composable
fun RowScope.GenderMark(gender: String?, fontSize: TextUnit, color: Color = GenderMarkColor) {
    if (!hasGenderMark(gender)) return
    val height = with(LocalDensity.current) { (fontSize * GENDER_MARK_HEIGHT_EM).toDp() }
    val gap = with(LocalDensity.current) { (fontSize * GENDER_MARK_GAP_EM).toDp() }
    val drop = with(LocalDensity.current) { (fontSize * GENDER_MARK_DROP_EM).roundToPx() }
    GenderMarkIcon(gender, color, Modifier.alignBy { it.measuredHeight - drop }.padding(start = gap).size(height * genderMarkAspect(gender), height))
}

/**
 * The sign inside a nickname's own text of [fontSize], for a name that may wrap: a no-break space
 * and then `appendInlineContent(id)`.
 */
fun genderMarkInlineContent(gender: String?, fontSize: TextUnit, color: Color): InlineTextContent {
    val lead = GENDER_MARK_GAP_EM - NO_BREAK_SPACE_EM
    return InlineTextContent(
        Placeholder(
            (lead + GENDER_MARK_HEIGHT_EM * genderMarkAspect(gender)).em,
            GENDER_MARK_HEIGHT_EM.em,
            PlaceholderVerticalAlign.AboveBaseline
        )
    ) {
        val em = with(LocalDensity.current) { fontSize.toDp() }
        GenderMarkIcon(
            gender,
            color,
            Modifier.offset(y = em * GENDER_MARK_DROP_EM).padding(start = em * lead).fillMaxSize()
        )
    }
}

@Composable
private fun GenderMarkIcon(gender: String?, color: Color, modifier: Modifier) {
    val male = gender == "MALE"
    Icon(if (male) MaleMark else FemaleMark, contentDescription = if (male) "男" else "女", tint = color, modifier = modifier)
}
