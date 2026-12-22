package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.NotificationKind
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.PlayerAccount
import com.abcccc.maimaiqueue.player.PlayerProfile
import com.abcccc.maimaiqueue.player.app.BuildConfig

// 玩家资料 (design 4.6, mockup P1, P1-b): the profile card, then 资料, 移动端, 隐私与终端权限,
// 账户安全 and 机厅与系统. A switch saves when tapped and springs back with the reason when the
// save fails (design 4.6).

/** What the tab's switches and rows do. */
class ProfileCallbacks(
    val onSignIn: () -> Unit,
    val onEditRow: (ProfileRow) -> Unit,
    val onRemindersChange: (Boolean) -> Unit,
    val onPrivacyChange: (field: String, value: Boolean) -> Unit,
    val onChangePassword: () -> Unit,
    val onSignOut: () -> Unit,
    val onVenue: () -> Unit,
    val onAppDetails: () -> Unit,
    val onAvatar: () -> Unit,
    /** A4 (1.4.0): 绑定玩家账户 opens A5, 取消记住 opens A6. */
    val onKeptBinding: () -> Unit = {},
    val onForgetKept: () -> Unit = {}
)

enum class ProfileRow { NICKNAME_GENDER, QQ, DEFAULT_PREFERENCE, NOTIFICATIONS }

@Composable
fun ProfileTab(
    account: PlayerAccount?,
    venueName: String,
    remindersEnabled: Boolean,
    remindersError: String,
    privacyError: String,
    updateAvailable: Boolean,
    callbacks: ProfileCallbacks,
    /** The profile this phone keeps without an account (1.4.0): A4 instead of 登录玩家账户. */
    keptProfile: com.abcccc.maimaiqueue.player.KeptProfile? = null
) {
    TabPageHeader("玩家资料")
    TestNoticeBox()
    if (account == null && keptProfile != null) {
        KeptProfileContent(keptProfile, venueName, updateAvailable, callbacks)
        return
    }
    if (account == null) {
        RowGroup(top = 12.dp) {
            DetailRow("登录玩家账户", "", onClick = callbacks.onSignIn)
        }
        SectionLabel("机厅与系统")
        RowGroup {
            DetailRow("当前机厅", venueName, onClick = callbacks.onVenue)
            RowDivider()
            DetailRow("应用详情", BuildConfig.VERSION_NAME, dot = updateAvailable, onClick = callbacks.onAppDetails)
        }
        return
    }
    val profile = account.profile
    Column(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBackground)
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.clip(CircleShape).clickable(onClick = callbacks.onAvatar)) {
            // The picture once one is set (it was never shown before 2026-11-30); the letter
            // circle until then, as something to tap for 点按头像修改头像.
            val avatarUrl = profile.avatarUrl
            if (avatarUrl != null) PlayerAvatarPicture(avatarUrl, 72) else PlayerAvatarCircle(profile.profileId, profile.nickname, 72)
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(profile.nickname, color = PrimaryText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            genderMark(profile.gender)?.let { (mark, color) ->
                Text(mark, color = color, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
            }
        }
        Text(
            listOfNotNull(profile.publicPlayerId?.let { "玩家编号 $it" }, account.venue.name?.takeIf(String::isNotEmpty) ?: venueName.ifEmpty { null })
                .joinToString("·"),
            color = SecondaryText,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        Text("点按头像修改头像", color = SystemBlue, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp).clickable(onClick = callbacks.onAvatar))
    }
    SectionLabel("资料")
    RowGroup {
        DetailRow("昵称和性别", "${profile.nickname}·${genderWord(profile.gender)}") { callbacks.onEditRow(ProfileRow.NICKNAME_GENDER) }
        RowDivider()
        DetailRow("QQ 号", listOfNotNull(profile.qqNumber, qqVisibilityWord(profile.qqVisibility)).joinToString("·")) {
            callbacks.onEditRow(ProfileRow.QQ)
        }
        RowDivider()
        DetailRow("默认游玩偏好", preferenceWord(profile.defaultPreference)) { callbacks.onEditRow(ProfileRow.DEFAULT_PREFERENCE) }
        RowDivider()
        DetailRow("排队通知", notificationSummary(profile.notifications)) { callbacks.onEditRow(ProfileRow.NOTIFICATIONS) }
    }
    SectionLabel("移动端")
    RowGroup {
        SwitchRow(
            "排队期间在这台手机上提醒",
            remindersError.ifEmpty { "在现场终端创建的登记，打开一次移动端后开始提醒。" },
            remindersEnabled,
            errorText = remindersError.isNotEmpty(),
            onChange = callbacks.onRemindersChange
        )
    }
    SectionLabel("隐私与终端权限")
    RowGroup {
        SwitchRow("公开到访过的机厅", "允许网页端展示本人的机厅记录。", profile.visitedVenuesPublic) {
            callbacks.onPrivacyChange("visited_venues_public", it)
        }
        RowDivider()
        SwitchRow("允许现场终端编辑资料", "关闭后，在现场终端编辑资料前，须由本人扫码认证。如需修改 QQ 号，请在移动设备上登录玩家账户。", profile.terminalEditingAllowed) {
            callbacks.onPrivacyChange("terminal_editing_allowed", it)
        }
        // 终端操作前扫码认证 (1.4.0): shown where the server knows the switch.
        profile.terminalOperationAllowed?.let { allowed ->
            RowDivider()
            SwitchRow(
                "允许现场终端操作登记",
                "关闭后，在现场终端更改游玩偏好、转至其他机台、延后游玩或退出排队前，须由本人扫码认证，固定组合中的任一名玩家均可认证。现场终端无法连接服务端时，仍可直接操作登记。",
                allowed
            ) {
                callbacks.onPrivacyChange("terminal_operation_allowed", it)
            }
        }
    }
    if (privacyError.isNotEmpty()) FieldHelp(privacyError, error = true)
    SectionLabel("账户安全")
    RowGroup {
        DetailRow("修改密码", "", onClick = callbacks.onChangePassword)
        RowDivider()
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = callbacks.onSignOut), contentAlignment = Alignment.Center) {
            Text("退出登录", color = Destructive, fontSize = 15.sp)
        }
    }
    SectionLabel("机厅与系统")
    RowGroup {
        DetailRow("当前机厅", account.venue.name?.takeIf(String::isNotEmpty) ?: venueName, onClick = callbacks.onVenue)
        RowDivider()
        DetailRow("应用详情", BuildConfig.VERSION_NAME, dot = updateAvailable, onClick = callbacks.onAppDetails)
    }
    Text(
        "网页端与移动端使用同一个玩家账户。",
        color = SecondaryText,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 20.dp)
    )
}

internal fun genderMark(gender: String?): Pair<String, Color>? = when (gender) {
    "MALE" -> "♂" to Color(0xFF1479D1)
    "FEMALE" -> "♀" to Color(0xFFE04B87)
    else -> null
}

/** The website's playerGenderLabel. */
fun genderWord(gender: String?): String = when (gender) {
    "MALE" -> "男"
    "FEMALE" -> "女"
    else -> "不愿透露"
}

/** The website's profilePreferenceText. */
fun preferenceWord(preference: String?): String = when (preference) {
    "SOLO" -> "单人游玩"
    "OPEN_TO_JOIN" -> "允许他人加入"
    else -> "每次询问"
}

/** The website's two choices of QQ visibility. */
fun qqVisibilityWord(visibility: String?): String? = when (visibility) {
    "PUBLIC_WEBSITE" -> "在所有设备上显示"
    "TERMINAL_ONLY" -> "仅现场终端显示"
    else -> null
}

/**
 * A4 (plan 第七章 7.1): the kept profile's card, that it has no account, and the three rows the
 * phone offers without one; nothing of the profile can be edited.
 */
@Composable
private fun KeptProfileContent(
    kept: com.abcccc.maimaiqueue.player.KeptProfile,
    venueName: String,
    updateAvailable: Boolean,
    callbacks: ProfileCallbacks
) {
    val profile = kept.profile
    val venue = kept.venue.name?.takeIf(String::isNotEmpty) ?: venueName
    Column(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBackground)
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // The picture is shown, not changed (no 点按头像修改头像).
        val avatarUrl = profile.avatarUrl
        if (avatarUrl != null) PlayerAvatarPicture(avatarUrl, 72) else PlayerAvatarCircle(profile.profileId, profile.nickname, 72)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(profile.nickname, color = PrimaryText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            genderMark(profile.gender)?.let { (mark, color) ->
                Text(mark, color = color, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
            }
        }
        Text(
            listOfNotNull(profile.publicPlayerId?.let { "玩家编号 $it" }, venue.ifEmpty { null }).joinToString("·"),
            color = SecondaryText,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        Text(KEPT_ACCOUNT_LINE, color = SecondaryText, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
    }
    Text(KEPT_PROFILE_NOTE, color = SecondaryText, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 12.dp))
    RowGroup(top = 12.dp) {
        DetailRow("排队通知", notificationSummary(profile.notifications)) { callbacks.onEditRow(ProfileRow.NOTIFICATIONS) }
        RowDivider()
        DetailRow(BIND_ACCOUNT, "", onClick = callbacks.onKeptBinding)
        RowDivider()
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = callbacks.onForgetKept), contentAlignment = Alignment.Center) {
            Text(FORGET_KEPT, color = Destructive, fontSize = 15.sp)
        }
    }
    SectionLabel("机厅与系统")
    RowGroup {
        DetailRow("当前机厅", venue, onClick = callbacks.onVenue)
        RowDivider()
        DetailRow("应用详情", BuildConfig.VERSION_NAME, dot = updateAvailable, onClick = callbacks.onAppDetails)
    }
}

/** A4's sentences (plan 第八章). */
const val KEPT_ACCOUNT_LINE = "玩家账户·未绑定"
const val KEPT_PROFILE_NOTE = "此设备已记住这份玩家资料。修改资料或更改登记前，需要先绑定玩家账户。"
const val FORGET_KEPT = "取消记住"

/** Under the notification settings of a kept profile, which are shown and not changed. */
const val KEPT_NOTIFICATIONS_NOTE = "绑定玩家账户后，可以在这里修改排队通知设置。"

/** Under 设置排队通知, as on the terminal and the website. */
const val NOTIFICATIONS_SUBTITLE = "排队通知会显示在移动端。开启网页推送后，也可以在网页端接收部分通知。"
const val NOTIFICATIONS_OFF_LINE = "关闭后，不会向这名玩家发送下列通知。"

/** 排队通知 on the row (design 4.6): “已开启：全部 4 项”, “已开启：N 项”, or “已关闭”. */
fun notificationSummary(settings: NotificationSettings): String {
    if (!settings.enabled) return "已关闭"
    val on = settings.kinds.size
    return if (on == NotificationKind.entries.size) "已开启：全部 $on 项" else "已开启：$on 项"
}

/** The four kinds, each with its line and its switch; under a main switch that is off they are grey. */
@Composable
fun NotificationKindRows(settings: NotificationSettings, enabled: Boolean = true, onChange: (NotificationKind, Boolean) -> Unit) {
    NotificationKind.entries.forEachIndexed { index, kind ->
        if (index > 0) RowDivider()
        SwitchRow(kind.title, kind.line, kind in settings.kinds, enabled = enabled && settings.enabled) { onChange(kind, it) }
    }
}
