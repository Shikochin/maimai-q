package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp

// Icons drawn from path data, and the tick boxes, shared by the terminal and the player app.
// Moved from QueueTerminalUi.kt unchanged (plan step 3); only `private` became public.

fun pathIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(pathData = addPathNodes(pathData), fill = SolidColor(Color.Black)).build()

// Material Icons, rounded set: the same path data draws the mockup, so the two cannot differ.
val PersonRoundIcon: ImageVector by lazy {
    pathIcon(
        "PersonRound",
        "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v1c0 .55.45 1 1 1h14c.55 0 1-.45 1-1v-1c0-2.66-5.33-4-8-4z"
    )
}

val SmartphoneRoundIcon: ImageVector by lazy {
    pathIcon(
        "SmartphoneRound",
        "M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM16 18H8c-.55 0-1-.45-1-1V7c0-.55.45-1 1-1h8c.55 0 1 .45 1 1v10c0 .55-.45 1-1 1z"
    )
}

val MinusIcon: ImageVector by lazy { pathIcon("Minus", "M5 11h14v2H5z") }

/**
 * The one tick of every client, on a 24 grid: its corner is a little sharper than a right angle
 * (78 degrees; maintainer 2026-12-22: “微微锐角”, as Apple's). The website has the same path in
 * src/queue/tick.js.
 */
const val TICK_PATH = "M5.4 13.0 L9.9 18.0 L18.6 6.0"

/** The tick as an icon: a finished result, the chosen row of a list, a banner. */
val TickIcon: ImageVector by lazy { strokeIcon("Tick", OperationIconPath(TICK_PATH), lineWidth = 2.6f) }

val FlowTextDividerInset = 16.dp

@Composable
fun TickBox(checked: Boolean, enabled: Boolean = true) {
    Box(
        Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    !enabled -> PageBackground
                    checked -> SystemBlue
                    else -> CardBackground
                }
            )
            .border(
                1.dp,
                when {
                    !enabled -> Separator.copy(alpha = .6f)
                    checked -> SystemBlue
                    else -> Separator
                },
                RoundedCornerShape(6.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) StraightCheckMark(Modifier.size(12.dp), color = if (enabled) Color.White else TertiaryText)
    }
}
