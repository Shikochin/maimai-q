package com.abcccc.maimaiqueue.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.AbsenceStatusBackground
import com.abcccc.maimaiqueue.AbsenceStatusColor
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.DisabledBackground
import com.abcccc.maimaiqueue.LogClockWidth
import com.abcccc.maimaiqueue.NoShowStatusBackground
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.OnlineRegistrationStatusBackground
import com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.PageBackground
import com.abcccc.maimaiqueue.PlayingPositionBorderColor
import com.abcccc.maimaiqueue.PositionBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SelectedRowBackground
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SuccessText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text

// The visual operation log (docs/plans/log-visualisation-2026-12.md, approved 2026-12-14; mockup
// tmp/claude-work/ui-review/log-visualisation-2026-12.html): the row of a log list with its name
// tiles, and 这项操作刚完成时, the queue right after an operation. Shared by the player app, the
// management app (phone sizes, text at 86 %) and the terminal (its own sizes, LogPartSizes.Terminal).

/** What became of a registration in an entry: the colour of its name tile (plan 二.2). */
enum class LogTileKind {
    UNCHANGED, PLAYING, PENDING_CHECK_IN, POSTPONED, NO_SHOW, NEW, REMOVED, ENDED;

    companion object {
        fun of(outcome: String?): LogTileKind = entries.firstOrNull { it.name == outcome } ?: UNCHANGED
    }
}

/** A name tile of a row: one registration, or the two of a fixed pair. [mine]: the player's own (blue outline). */
data class LogTile(val names: List<String>, val kind: LogTileKind, val mine: Boolean = false)

/** An entry another one caused, shown under it (plan 二.4). */
data class LogOutcomeLine(val title: String, val tiles: List<LogTile>)

/** What a row shows. [sentence] stands in for the tiles when there are none. */
data class LogRowContent(
    val clock: String,
    val icon: OperationIcon?,
    val title: String,
    val tiles: List<LogTile>,
    val sentence: String,
    val outcomes: List<LogOutcomeLine>,
    /** machine and source. */
    val meta: String,
    /** 与我有关. */
    val mine: Boolean = false
)

/** The colour of a name in the diagram, as the terminal recorded it. */
enum class LogDiagramTone {
    NORMAL, NEW, POSTPONED, PENDING_CHECK_IN, NO_SHOW, REMOVED, ENDED;

    companion object {
        fun of(tone: String?): LogDiagramTone = entries.firstOrNull { it.name == tone } ?: NORMAL
    }
}

data class LogDiagramTile(val name: String, val state: String, val tone: LogDiagramTone, val involved: Boolean)

/** A position of the diagram; [departed] ones are drawn dashed at the bottom (原游玩位置 A). */
data class LogDiagramPosition(
    val label: String,
    val previous: String?,
    val playing: Boolean,
    val departed: Boolean,
    val tiles: List<LogDiagramTile>
)

data class LogDiagramMachine(val name: String, val positions: List<LogDiagramPosition>)

/**
 * The sizes of the log parts. Phone: the mockup's px before its 86 % (the apps scale text), line
 * heights ÷ 0.86 so that they come out as drawn. Terminal: the mockup's px as they are.
 */
class LogPartSizes(
    val rowTop: Dp, val rowBottom: Dp, val rowStart: Dp, val rowEnd: Dp, val rowGap: Dp,
    val clockWidth: TextUnit, val clockSize: TextUnit, val clockLine: TextUnit,
    val iconWidth: Dp, val iconHeight: Dp, val iconSize: Dp,
    val titleSize: TextUnit, val titleLine: TextUnit,
    /** The terminal is wide enough for machine and source at the end of the title line. */
    val metaInline: Boolean, val metaSize: TextUnit, val metaLine: TextUnit, val metaTop: Dp,
    val sentenceSize: TextUnit, val sentenceLine: TextUnit, val sentenceTop: Dp,
    val tilesTop: Dp, val tilesGap: Dp,
    val tileSize: TextUnit, val tileLine: TextUnit, val tileHorizontal: Dp,
    val subTop: Dp, val subStart: Dp, val subTitleSize: TextUnit, val subTitleLine: TextUnit, val subTilesTop: Dp,
    val machineSize: TextUnit, val machineLine: TextUnit, val machineTop: Dp,
    val positionTop: Dp, val positionMinHeight: Dp,
    val labelWidth: Dp, val labelStart: Dp, val labelSize: TextUnit, val labelLine: TextUnit,
    val previousSize: TextUnit, val previousLine: TextUnit,
    val nameTileMax: Dp, val nameTileHorizontal: Dp, val nameTileVertical: Dp,
    val nameSize: TextUnit, val nameLine: TextUnit, val stateSize: TextUnit, val stateLine: TextUnit
) {
    companion object {
        private fun phoneLine(px: Float) = (px / 0.86f).sp

        /** .ev, .mt, .dq, .t2 of the mockup (player app and management app). */
        val Phone = LogPartSizes(
            rowTop = 11.dp, rowBottom = 11.dp, rowStart = 12.dp, rowEnd = 10.dp, rowGap = 10.dp,
            clockWidth = LogClockWidth, clockSize = 11.sp, clockLine = phoneLine(17f),
            iconWidth = 16.dp, iconHeight = 17.dp, iconSize = 15.dp,
            titleSize = 14.sp, titleLine = phoneLine(17f),
            metaInline = false, metaSize = 11.sp, metaLine = phoneLine(14f), metaTop = 5.dp,
            sentenceSize = 12.sp, sentenceLine = phoneLine(15f), sentenceTop = 3.dp,
            tilesTop = 6.dp, tilesGap = 5.dp,
            tileSize = 13.sp, tileLine = phoneLine(15f), tileHorizontal = 7.dp,
            subTop = 8.dp, subStart = 9.dp, subTitleSize = 13.sp, subTitleLine = phoneLine(16f), subTilesTop = 4.dp,
            machineSize = 15.sp, machineLine = phoneLine(18f), machineTop = 10.dp,
            positionTop = 6.dp, positionMinHeight = 46.dp,
            labelWidth = 80.dp, labelStart = 7.dp, labelSize = 12.sp, labelLine = phoneLine(14f),
            previousSize = 11.sp, previousLine = phoneLine(13f),
            nameTileMax = 150.dp, nameTileHorizontal = 8.dp, nameTileVertical = 5.dp,
            nameSize = 15.sp, nameLine = phoneLine(17f), stateSize = 12.sp, stateLine = phoneLine(14f)
        )

        /** .T .ev, .T .mt, .T .rp of the mockup (1280 × 720). */
        val Terminal = LogPartSizes(
            rowTop = 10.dp, rowBottom = 10.dp, rowStart = 14.dp, rowEnd = 14.dp, rowGap = 12.dp,
            clockWidth = LogClockWidth, clockSize = 11.sp, clockLine = 20.sp,
            iconWidth = 20.dp, iconHeight = 20.dp, iconSize = 18.dp,
            titleSize = 15.sp, titleLine = 20.sp,
            metaInline = true, metaSize = 12.sp, metaLine = 16.sp, metaTop = 6.dp,
            sentenceSize = 12.sp, sentenceLine = 18.sp, sentenceTop = 2.dp,
            tilesTop = 7.dp, tilesGap = 6.dp,
            tileSize = 13.sp, tileLine = 18.sp, tileHorizontal = 9.dp,
            subTop = 9.dp, subStart = 10.dp, subTitleSize = 13.sp, subTitleLine = 18.sp, subTilesTop = 5.dp,
            machineSize = 15.sp, machineLine = 20.sp, machineTop = 4.dp,
            positionTop = 4.dp, positionMinHeight = 40.dp,
            labelWidth = 92.dp, labelStart = 10.dp, labelSize = 12.sp, labelLine = 16.sp,
            previousSize = 11.sp, previousLine = 15.sp,
            nameTileMax = 240.dp, nameTileHorizontal = 10.dp, nameTileVertical = 3.dp,
            nameSize = 14.sp, nameLine = 17.sp, stateSize = 12.sp, stateLine = 14.sp
        )
    }
}

private val RemovedBackground = Color(0xFFFF3B30).copy(alpha = .075f)
private val GhostBorder = Color(0xFFB9B9BE)
private val SubLine = Color(0xFFE5E5EA)

/** The day above a group of rows (.dayh): 今天, 昨天, 12 月 11 日 周五. */
@Composable
fun LogDayHeading(text: String, top: Dp = 14.dp, phone: Boolean = true) {
    Text(
        text,
        color = SecondaryText,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = if (phone) (16f / 0.86f).sp else 16.sp,
        modifier = Modifier.padding(start = 4.dp, top = top)
    )
}

/**
 * A row of a log list (.ev): time and icon on the left; title, name tiles (or the sentence), the
 * entries it caused, and machine and source. [divider]: the hairline above it, as every row but the first has.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogListRow(
    row: LogRowContent,
    sizes: LogPartSizes = LogPartSizes.Phone,
    divider: Boolean = false,
    selected: Boolean = false,
    chevron: Boolean = true,
    onClick: (() -> Unit)?
) {
    val clockWidth = with(LocalDensity.current) { sizes.clockWidth.toDp() }
    Box(
        Modifier.fillMaxWidth()
            .then(if (selected) Modifier.background(SelectedRowBackground) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = sizes.rowStart, end = sizes.rowEnd, top = sizes.rowTop, bottom = sizes.rowBottom)) {
            Text(
                row.clock,
                color = TertiaryText,
                fontSize = sizes.clockSize,
                fontWeight = FontWeight.Medium,
                lineHeight = sizes.clockLine,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(clockWidth)
            )
            Spacer(Modifier.width(sizes.rowGap))
            Box(Modifier.width(sizes.iconWidth).height(sizes.iconHeight), contentAlignment = Alignment.Center) {
                // Title colour, never red: the list has no buttons (plan 二.3).
                if (row.icon != null) OperationIconImage(row.icon, PrimaryText, sizes.iconSize)
            }
            Spacer(Modifier.width(sizes.rowGap))
            Column(Modifier.weight(1f)) {
                if (sizes.metaInline) {
                    Row {
                        Text(
                            row.title,
                            color = PrimaryText,
                            fontSize = sizes.titleSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = sizes.titleLine,
                            modifier = Modifier.weight(1f).alignByBaseline()
                        )
                        Spacer(Modifier.width(12.dp))
                        LogRowMeta(row, sizes, Modifier.alignByBaseline())
                    }
                } else {
                    Text(row.title, color = PrimaryText, fontSize = sizes.titleSize, fontWeight = FontWeight.SemiBold, lineHeight = sizes.titleLine)
                }
                if (row.tiles.isNotEmpty()) {
                    LogTiles(row.tiles, sizes, Modifier.padding(top = sizes.tilesTop))
                } else if (row.sentence.isNotEmpty()) {
                    Text(
                        row.sentence,
                        color = SecondaryText,
                        fontSize = sizes.sentenceSize,
                        lineHeight = sizes.sentenceLine,
                        modifier = Modifier.padding(top = sizes.sentenceTop)
                    )
                }
                row.outcomes.forEach { outcome ->
                    Column(
                        Modifier.padding(top = sizes.subTop).fillMaxWidth()
                            .drawBehind { drawRect(SubLine, size = Size(2.dp.toPx(), size.height)) }
                            .padding(start = sizes.subStart)
                    ) {
                        Text(
                            outcome.title,
                            color = SecondaryText,
                            fontSize = sizes.subTitleSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = sizes.subTitleLine
                        )
                        if (outcome.tiles.isNotEmpty()) LogTiles(outcome.tiles, sizes, Modifier.padding(top = sizes.subTilesTop))
                    }
                }
                if (!sizes.metaInline) LogRowMeta(row, sizes, Modifier.padding(top = sizes.metaTop))
            }
            if (chevron) {
                Box(Modifier.align(Alignment.CenterVertically).padding(start = sizes.rowGap)) { RowChevron(14.dp) }
            }
        }
        if (divider) {
            // From the title on.
            Box(Modifier.padding(start = sizes.rowStart + clockWidth + sizes.iconWidth + sizes.rowGap * 2).fillMaxWidth().height(1.dp).background(Hairline))
        }
    }
}

fun registrationLogTitle(displayId: String): String = "“$displayId”的登记日志"

/** The machine name may already include a middle dot. Keep the time on its own line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogEntryFacts(
    time: String?,
    machine: String?,
    source: String?,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = (17f / 0.86f).sp
) {
    Column(modifier) {
        if (!time.isNullOrBlank()) {
            Text(time, color = SecondaryText, fontSize = fontSize, lineHeight = lineHeight)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (value in listOfNotNull(machine, source)) {
                if (value.isNotBlank()) {
                    Text(value, color = SecondaryText, fontSize = fontSize, lineHeight = lineHeight)
                }
            }
        }
    }
}

@Composable
private fun LogRowMeta(row: LogRowContent, sizes: LogPartSizes, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(row.meta, color = TertiaryText, fontSize = sizes.metaSize, lineHeight = sizes.metaLine, maxLines = 1)
        // In blue words beside the facts, not a tinted tag (2026-12-22: tags read “AI 味”).
        if (row.mine) {
            Spacer(Modifier.width(12.dp))
            Text(
                "与我有关",
                color = SystemBlue,
                fontSize = sizes.metaSize,
                fontWeight = FontWeight.SemiBold,
                lineHeight = sizes.metaLine,
                maxLines = 1
            )
        }
    }
}

/** The name tiles of a row (.mts): wrapped, never cut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogTiles(tiles: List<LogTile>, sizes: LogPartSizes = LogPartSizes.Phone, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(sizes.tilesGap),
        verticalArrangement = Arrangement.spacedBy(sizes.tilesGap)
    ) {
        tiles.forEach { LogNameTile(it, sizes) }
    }
}

/** One name tile (.mt): the colour says what became of the registration (plan 二.2). */
@Composable
fun LogNameTile(tile: LogTile, sizes: LogPartSizes = LogPartSizes.Phone) {
    val shape = RoundedCornerShape(6.dp)
    val (background, foreground) = when (tile.kind) {
        LogTileKind.UNCHANGED -> PageBackground to PrimaryText
        LogTileKind.PLAYING -> SoftBlue to SystemBlue
        LogTileKind.PENDING_CHECK_IN -> OnlineRegistrationStatusBackground to OnlineRegistrationStatusColor
        LogTileKind.POSTPONED -> AbsenceStatusBackground to AbsenceStatusColor
        LogTileKind.NO_SHOW -> NoShowStatusBackground to NoShowStatusColor
        LogTileKind.NEW -> CardBackground to PrimaryText
        LogTileKind.REMOVED -> RemovedBackground to Destructive
        LogTileKind.ENDED -> DisabledBackground to TertiaryText
    }
    // The player's own registration is outlined in blue, as on the queue page; it wins over the
    // green of a new one, as in the mockup.
    val outline = when {
        tile.mine -> SystemBlue
        tile.kind == LogTileKind.NEW -> SuccessText
        else -> null
    }
    Row(
        Modifier.height(IntrinsicSize.Min).clip(shape).background(background)
            .then(if (outline != null) Modifier.border(1.5.dp, outline, shape) else Modifier)
            .padding(horizontal = sizes.tileHorizontal, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tile.names.forEachIndexed { index, name ->
            if (index > 0) {
                Box(Modifier.padding(horizontal = 6.dp).width(1.dp).fillMaxHeight().background(foreground.copy(alpha = .25f)))
            }
            Text(
                name,
                color = foreground,
                fontSize = sizes.tileSize,
                fontWeight = FontWeight.Medium,
                lineHeight = sizes.tileLine,
                maxLines = 1,
                softWrap = false,
                textDecoration = if (tile.kind == LogTileKind.REMOVED) TextDecoration.LineThrough else null
            )
        }
    }
}

/**
 * 这项操作刚完成时 for one machine (.dgm and its .dq): the machine's name, then its positions; the
 * registrations the operation was about in black, the others in grey; 原 A1 in blue under a
 * position whose registration moved; those who left in dashed boxes at the bottom.
 */
@Composable
fun LogDiagramMachineView(machine: LogDiagramMachine, sizes: LogPartSizes = LogPartSizes.Phone, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            machine.name,
            color = PrimaryText,
            fontSize = sizes.machineSize,
            fontWeight = FontWeight.SemiBold,
            lineHeight = sizes.machineLine,
            modifier = Modifier.padding(top = sizes.machineTop)
        )
        machine.positions.forEach { LogDiagramPositionView(it, sizes) }
    }
}

@Composable
private fun LogDiagramPositionView(position: LogDiagramPosition, sizes: LogPartSizes) {
    val shape = RoundedCornerShape(12.dp)
    val box = when {
        position.departed -> Modifier.drawBehind {
            val stroke = 1.dp.toPx()
            drawRoundRect(
                GhostBorder,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(12.dp.toPx() - stroke / 2),
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
            )
        }
        position.playing -> Modifier.clip(shape).background(SoftBlue).border(1.dp, PlayingPositionBorderColor, shape)
        else -> Modifier.clip(shape).background(PositionBackground).border(1.dp, Separator, shape)
    }
    Row(
        Modifier.padding(top = sizes.positionTop).fillMaxWidth().heightIn(min = sizes.positionMinHeight)
            .then(box).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(sizes.labelWidth).padding(start = sizes.labelStart)) {
            Text(
                position.label,
                color = if (position.playing) SystemBlue else SecondaryText,
                fontSize = sizes.labelSize,
                fontWeight = FontWeight.SemiBold,
                lineHeight = sizes.labelLine,
                maxLines = 1,
                softWrap = false
            )
            // Only a registration of this operation that moved has one: always the blue of a move.
            if (position.previous != null) {
                Text(
                    position.previous,
                    color = SystemBlue,
                    fontSize = sizes.previousSize,
                    fontWeight = FontWeight.Medium,
                    lineHeight = sizes.previousLine,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (position.tiles.isEmpty()) {
                // A playing position nobody is in.
                Text(
                    "暂无登记",
                    color = TertiaryText,
                    fontSize = sizes.stateSize,
                    lineHeight = sizes.stateLine,
                    modifier = Modifier.padding(horizontal = sizes.nameTileHorizontal)
                )
            }
            position.tiles.forEach { tile ->
                // Shares the row up to its cap (.t2: flex 1, max-width); a weight that fills
                // would override the cap.
                LogDiagramTileView(
                    tile,
                    sizes,
                    Modifier.weight(1f, fill = false).widthIn(max = sizes.nameTileMax).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LogDiagramTileView(tile: LogDiagramTile, sizes: LogPartSizes, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val dim = !tile.involved
    val background = when (tile.tone) {
        LogDiagramTone.POSTPONED -> AbsenceStatusBackground
        LogDiagramTone.PENDING_CHECK_IN -> OnlineRegistrationStatusBackground
        LogDiagramTone.NO_SHOW -> NoShowStatusBackground
        LogDiagramTone.ENDED -> DisabledBackground
        LogDiagramTone.REMOVED -> RemovedBackground
        LogDiagramTone.NORMAL, LogDiagramTone.NEW -> Color.White.copy(alpha = .9f)
    }
    val nameColour = when (tile.tone) {
        LogDiagramTone.ENDED -> TertiaryText
        LogDiagramTone.REMOVED -> Destructive
        else -> if (dim) SecondaryText else PrimaryText
    }
    val (stateColour, stateWeight) = when (tile.tone) {
        LogDiagramTone.POSTPONED -> AbsenceStatusColor to FontWeight.Medium
        LogDiagramTone.PENDING_CHECK_IN -> OnlineRegistrationStatusColor to FontWeight.Medium
        LogDiagramTone.NO_SHOW -> NoShowStatusColor to FontWeight.Medium
        LogDiagramTone.REMOVED -> Destructive to FontWeight.Medium
        LogDiagramTone.ENDED -> TertiaryText to FontWeight.Normal
        else -> (if (dim) TertiaryText else SecondaryText) to FontWeight.Normal
    }
    Column(
        modifier.clip(shape).background(background)
            .then(if (tile.tone == LogDiagramTone.NEW) Modifier.border(1.5.dp, SuccessText, shape) else Modifier)
            .padding(horizontal = sizes.nameTileHorizontal, vertical = sizes.nameTileVertical)
    ) {
        Text(
            tile.name,
            color = nameColour,
            fontSize = sizes.nameSize,
            fontWeight = FontWeight.Medium,
            lineHeight = sizes.nameLine,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            textDecoration = if (tile.tone == LogDiagramTone.REMOVED) TextDecoration.LineThrough else null
        )
        if (tile.state.isNotEmpty()) {
            Text(
                tile.state,
                color = stateColour,
                fontSize = sizes.stateSize,
                fontWeight = stateWeight,
                lineHeight = sizes.stateLine,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
    }
}

/** An entry of a terminal before 1.4.0 (.oldnote): it kept no positions. */
@Composable
fun LogOldEntryNote(phone: Boolean = true) {
    Text(
        "这项操作由更早版本的现场终端记录，没有保存当时的位置。",
        color = TertiaryText,
        fontSize = 12.sp,
        lineHeight = if (phone) (16f / 0.86f).sp else 16.sp,
        modifier = Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PageBackground)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

/** While the diagram is read, or when it could not be. */
@Composable
fun LogDiagramMessage(text: String, phone: Boolean = true) {
    Text(
        text,
        color = TertiaryText,
        fontSize = 12.sp,
        lineHeight = if (phone) (16f / 0.86f).sp else 16.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
}
