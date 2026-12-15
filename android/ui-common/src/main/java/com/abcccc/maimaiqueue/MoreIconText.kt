package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/**
 * Guides name the terminal's 更多 button (and the website's, which looks the same) by its icon, not
 * by the word (maintainer 2026-12-14: “所有的更多都改成logo”). The text holds [MORE_BUTTON_MARK],
 * ⋮, and is drawn here with the button itself in its place: three dots in blue on the button's light
 * blue, so that a player recognises it on the terminal. The menu's own title and the button's
 * accessibility name stay “更多”. [Text] here is the project's own, so the spacing rules still apply.
 */
const val MORE_BUTTON_MARK = "⋮"

private const val MORE_ICON_ID = "more-button"

/** [Text], with every [MORE_BUTTON_MARK] drawn as the 更多 button's icon; plain [Text] without one. */
@Composable
fun MoreIconText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null
) {
    if (MORE_BUTTON_MARK !in text) {
        Text(text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, modifier = modifier)
        return
    }
    val annotated = buildAnnotatedString {
        text.split(MORE_BUTTON_MARK).forEachIndexed { index, part ->
            if (index > 0) appendInlineContent(MORE_ICON_ID, MORE_BUTTON_MARK)
            append(part)
        }
    }
    val inlineContent = mapOf(
        MORE_ICON_ID to InlineTextContent(
            Placeholder(width = 1.6.em, height = 1.3.em, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter)
        ) {
            val shape = RoundedCornerShape(4.dp)
            Box(
                Modifier.fillMaxSize().padding(horizontal = 1.5.dp).clip(shape).background(SoftBlue)
                    .border(1.dp, SystemBlue.copy(alpha = .22f), shape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多", tint = SystemBlue, modifier = Modifier.fillMaxSize(.86f))
            }
        }
    )
    Text(
        annotated,
        inlineContent = inlineContent,
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        modifier = modifier
    )
}
