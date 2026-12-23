package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.GenderMark
import top.yukonga.miuix.kmp.preference.CheckboxPreference

/** What 昵称 and 性别 are shown for, in the [TipCard] at the top of 昵称和性别. */
internal const val NICKNAME_GENDER_TIP =
    "昵称会显示在排队登记中，应便于现场辨认。性别以符号显示在登记详情中；选择“不愿透露”时不显示符号。"

/** The three genders, in the order they are offered. */
internal val genderOptions = listOf("MALE" to "男", "FEMALE" to "女", "UNDISCLOSED" to "不愿透露")

/**
 * The form of 昵称和性别, shared by the profile row's page (P2) and the creation flow's first
 * step: Miuix section titles, a Miuix text field for the nickname and [CheckboxPreference] rows
 * for the gender. Only one gender stays checked: checking another unchecks the previous one, and
 * the checked row is not unchecked by tapping it again.
 *
 * @param error the save or field error, shown in place of the nickname rule when not empty.
 * @param autoFocus whether the page's first job is typing the nickname (creation flow).
 */
@Composable
internal fun NicknameGenderForm(
    nickname: String,
    onNicknameChange: (String) -> Unit,
    gender: String,
    onGenderChange: (String) -> Unit,
    error: String,
    autoFocus: Boolean = false,
) {
    FormTitle("昵称")
    FormTextField(
        value = nickname,
        onValueChange = onNicknameChange,
        label = "输入现场容易辨认的昵称",
        error = error.isNotEmpty(),
        autoFocus = autoFocus,
    )
    FormHelp(error.ifEmpty { "最多 18 个字符。" }, error = error.isNotEmpty())
    FormTitle("性别")
    FormCard {
        genderOptions.forEach { (value, label) ->
            CheckboxPreference(
                title = label,
                checked = gender == value,
                onCheckedChange = { checked -> if (checked) onGenderChange(value) },
                endActions = if (value == "UNDISCLOSED") null else ({ GenderMark(value, 15.sp) }),
            )
        }
    }
}
