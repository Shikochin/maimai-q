package com.abcccc.maimaiqueue.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.LOG_FILTER_ALL
import com.abcccc.maimaiqueue.LogFilterOption
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue

/**
 * A filter of 操作日志 on a phone (log categories 一, 1.4.0): “机台：全部 ▾”, blue while it
 * filters; a tap opens its choices in a sheet, each with the line that says what it holds.
 * [options] start after 全部, which comes first.
 */
@Composable
fun LogFilterChip(
    name: String,
    options: List<LogFilterOption>,
    selected: String,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val all = listOf(LogFilterOption(LOG_FILTER_ALL, "全部")) + options
    // A machine that is gone from the venue leaves its filter without a choice: shown as 全部.
    val choice = all.firstOrNull { it.value == selected } ?: all.first()
    val filtering = choice.value != LOG_FILTER_ALL
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (filtering) SoftBlue else CardBackground)
            .then(if (filtering) Modifier else Modifier.border(1.dp, Separator, RoundedCornerShape(18.dp)))
            .clickable { open = true }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$name：${choice.label}",
            color = if (filtering) SystemBlue else PrimaryText,
            fontSize = 13.sp,
            fontWeight = if (filtering) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = if (filtering) SystemBlue else SecondaryText, modifier = Modifier.size(18.dp))
    }
    if (open) {
        AppSheet(onDismiss = { open = false }) {
            SheetTitle(name)
            RowGroup {
                all.forEachIndexed { index, option ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(option == choice, option.label, option.description) {
                        onSelect(option.value)
                        open = false
                    }
                }
            }
            SheetTextButton("取消") { open = false }
        }
    }
}
