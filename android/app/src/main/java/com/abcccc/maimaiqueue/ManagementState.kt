package com.abcccc.maimaiqueue

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abcccc.maimaiqueue.phone.BannerKind
import com.abcccc.maimaiqueue.phone.ResultBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The state of the management app (docs/plans/management-redesign-2026-12.md): the connection,
// the data of the venue, the page shown over the tabs, and every operation with its result
// banner (blue while the terminal is waited for, green when it has done it, red when it has not).

internal const val MANAGEMENT_PREFERENCES = "management_app_preferences"
internal const val MANAGEMENT_ENDPOINT_KEY = "management_endpoint"
internal const val MANAGEMENT_TOKEN_KEY = "management_token"

/** Title of the blue banner while the terminal has not answered. */
internal const val MANAGEMENT_WAITING_TITLE = "正在等待现场终端确认"

/** Title of the red banner when the terminal refused. */
internal const val MANAGEMENT_REJECTED_TITLE = "现场终端未执行"

/** After 30 seconds without an answer; the app keeps following and shows the result later. */
internal const val MANAGEMENT_STILL_WAITING = "操作仍在等待现场终端处理，处理后会显示结果。"

/** Ends the detail of the green banner. */
internal const val MANAGEMENT_DONE_SUFFIX = "现场终端已执行"

/** A request that never reached the terminal: not sent, or refused by the server (修改密码's title). */
internal const val MANAGEMENT_NOT_DONE_TITLE = "未能完成"

/**
 * What an operation is called in its banners: [operation] the operation's name (暂缓一次), [subject]
 * whom or what it acts on (小林·位置 A3), [success] the green banner's title.
 */
internal data class ManagementOperationLabel(
    val operation: String,
    val subject: String,
    val success: String
)

/** A page over the tabs, opened by a row or a button; 返回 closes it. */
internal sealed interface ManagementPage {
    data class Profile(val profileId: String) : ManagementPage
    data class ProfileField(val profileId: String, val field: String) : ManagementPage
    data class Settings(val section: String, val itemId: String? = null) : ManagementPage
    data class Reorder(val machineId: String) : ManagementPage
    data object CreateRegistration : ManagementPage
    data object Connect : ManagementPage
    /** 等待执行的操作 (management-additions A2). */
    data object Commands : ManagementPage
    /** 创建玩家资料 (C4). */
    data object CreateProfile : ManagementPage
    /** 批量创建临时登记 (C6), from 创建登记's 也可以. */
    data object BatchCreate : ManagementPage
}

/** An operation sent to the terminal that has not been answered yet (the spinner on its tile). */
internal data class ManagementPendingOperation(
    val commandId: String?,
    val label: ManagementOperationLabel,
    val keys: Set<String>,
    val sentAtMillis: Long
)

internal class ManagementState(
    private val preferences: SharedPreferences,
    private val scope: CoroutineScope,
    defaultEndpoint: String,
    defaultToken: String
) {
    var endpoint by mutableStateOf(
        preferences.getString(MANAGEMENT_ENDPOINT_KEY, null)?.trim().orEmpty().ifBlank { defaultEndpoint.trim() }
    )
        private set
    var token by mutableStateOf(
        preferences.getString(MANAGEMENT_TOKEN_KEY, null)?.trim().orEmpty().ifBlank { defaultToken.trim() }
    )
        private set
    val configured: Boolean get() = endpoint.isNotBlank() && token.isNotBlank()

    var overview by mutableStateOf<ManagementOverview?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var banner by mutableStateOf<ResultBanner?>(null)
    var selectedTab by mutableStateOf(0)

    /** The pages over the tabs, the last one shown. */
    var pages by mutableStateOf<List<ManagementPage>>(emptyList())
        private set
    var pending by mutableStateOf<List<ManagementPendingOperation>>(emptyList())
        private set

    /**
     * The last request could not reach the server (no network, server down): the queue shown
     * is the last one read, and whether the terminal is online is unknown.
     */
    var serverUnreachable by mutableStateOf(false)
        private set

    fun api() = ManagementApi(endpoint, token)

    fun open(page: ManagementPage) {
        pages = pages + page
    }

    fun back() {
        pages = pages.dropLast(1)
    }

    fun closePages() {
        pages = emptyList()
    }

    fun isPending(key: String): Boolean = pending.any { key in it.keys }

    fun saveConnection(newEndpoint: String, newToken: String) {
        // Corrected when saved, not while typing (maintainer, 2026-11-29): https:// added,
        // http changed to https, a full-width colon changed to a half-width one.
        endpoint = correctServerAddressInput(newEndpoint).trimEnd('/')
        token = newToken.trim()
        preferences.edit()
            .putString(MANAGEMENT_ENDPOINT_KEY, endpoint)
            .putString(MANAGEMENT_TOKEN_KEY, token)
            .apply()
        overview = null
        if (configured) refresh()
    }

    fun refresh(onDone: (() -> Unit)? = null) {
        if (!configured) return
        loading = true
        scope.launch {
            runCatching { api().fetchOverview() }
                .onSuccess {
                    overview = it
                    serverUnreachable = false
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    if (throwable is java.io.IOException) {
                        // The header says 暂时无法连接服务器。 already; a banner on every
                        // automatic refresh popped up with nothing sent (end-to-end run).
                        serverUnreachable = true
                    } else if (pending.isEmpty() && banner == null) {
                        // Never over another banner: it replaced the failure of the operation
                        // just sent, which named it, with a bare reason.
                        fail(failureText(throwable, "暂时无法连接服务器。"), MANAGEMENT_NOT_DONE_TITLE)
                    }
                }
            loading = false
            onDone?.invoke()
        }
    }

    /**
     * Takes back a command nobody waits for any more (a rollback preview given up or closed),
     * without a banner: the server refuses it once the terminal has taken it, which is fine.
     */
    fun cancelQuietly(commandId: String) {
        if (commandId.isBlank()) return
        scope.launch { runCatching { api().cancelCommand(commandId) } }
    }

    fun fail(detail: String, title: String = MANAGEMENT_REJECTED_TITLE) {
        banner = ResultBanner(BannerKind.FAILURE, title, detail)
    }

    /**
     * Sends an operation and follows it until the terminal answers (30 times a second), with the
     * banners. [keys] are the registrations and machines whose tiles spin meanwhile; [onDone]
     * runs when the terminal has done it.
     */
    fun track(
        label: ManagementOperationLabel,
        keys: Set<String> = emptySet(),
        onDone: (() -> Unit)? = null,
        /** The red banner gives the terminal's reason alone (回溯排队状态, mockup R6). */
        reasonOnlyWhenRefused: Boolean = false,
        /** The green banner's title from the terminal's own sentence where it gives one (检查更新). */
        successFromTerminal: Boolean = false,
        send: suspend (ManagementApi) -> ManagementCommandResult
    ) {
        val operation = ManagementPendingOperation(null, label, keys, System.currentTimeMillis())
        pending = pending + operation
        // The blue banner this operation shows, to tell later whether another has replaced it.
        var running = ResultBanner(BannerKind.RUNNING, MANAGEMENT_WAITING_TITLE, joinDetail(label.operation, label.subject))
        banner = running
        scope.launch {
            // Sending: a failure here means the terminal never got it (or a chain stopped).
            val api = api()
            val initial = try {
                send(api)
            } catch (cancelled: CancellationException) {
                pending = pending - operation
                throw cancelled
            } catch (throwable: Throwable) {
                // A chain of commands that stopped part of the way names its own title (操作未全部完成).
                if (throwable is ManagementChainStopped) fail(throwable.detail, throwable.title)
                else {
                    if (throwable is java.io.IOException) serverUnreachable = true
                    fail(
                        joinDetail(label.operation, label.subject, failureText(throwable, "请求没有送达服务器，请稍后再试。")),
                        MANAGEMENT_NOT_DONE_TITLE
                    )
                }
                pending = pending - operation
                // Refused by the server (the queue moved on, say): show the queue it means, as
                // the banner asks to refresh; the banner stays (end-to-end run, 2026-12-13).
                if (throwable !is java.io.IOException) refresh()
                return@launch
            }
            serverUnreachable = false
            // Following: the command is with the server, so a failed read says nothing about it.
            // Once a second for 30 seconds, then every 5 seconds until the terminal answers or
            // the server gives up on it (it expires waiting commands after 10 minutes): a
            // terminal that comes back later still carries it out, and the app says so then.
            runCatching {
                var result = initial
                var polls = 0
                val giveUpAt = System.currentTimeMillis() + MANAGEMENT_FOLLOW_LIMIT_MILLIS
                while (result.isWaiting() && initial.commandId.isNotEmpty() && System.currentTimeMillis() < giveUpAt) {
                    if (polls == 30) {
                        // Only in place of this operation's own banner: one another action put up
                        // meanwhile (a refused 撤销, say) stays (功能审查后的调整).
                        val shown = banner == null || banner === running
                        running = ResultBanner(BannerKind.RUNNING, MANAGEMENT_STILL_WAITING, joinDetail(label.operation, label.subject))
                        if (shown) banner = running
                    }
                    delay(if (polls < 30) 1_000L else 5_000L)
                    polls += 1
                    result = runCatching { api.fetchCommand(initial.commandId) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(result)
                }
                result
            }.onSuccess { result ->
                if (result.isDone()) {
                    // The terminal answers before its new queue reaches the server: keep the
                    // operation's tiles spinning and the banner blue until an overview the
                    // terminal uploaded after it arrives, so the green banner and the pages
                    // change together (and nobody taps a tile that is about to move).
                    awaitTerminalUpload(api, result, result.commandId.ifEmpty { initial.commandId })
                }
                when {
                    result.status.equals("REJECTED", true) || result.status.equals("FAILED", true) -> {
                        val reason = result.detail ?: "现场终端没有执行这次操作。"
                        fail(if (reasonOnlyWhenRefused) reason else joinDetail(label.operation, label.subject, reason))
                    }
                    // Taken back from 等待执行的操作: never reported as done. Taken back here, its
                    // banner (已撤销…) has replaced this one; taken back on another device, this
                    // one still waits blue, so it says the same as a cancel here would.
                    result.status.equals("CANCELLED", true) -> {
                        if (banner == null || banner === running) {
                            banner = ResultBanner(BannerKind.SUCCESS, managementCancelledTitle(label.operation), label.subject)
                        }
                    }
                    result.isWaiting() ->
                        banner = ResultBanner(BannerKind.RUNNING, MANAGEMENT_STILL_WAITING, joinDetail(label.operation, label.subject))
                    else -> {
                        val title = result.detail?.takeIf { successFromTerminal && it.isNotBlank() } ?: label.success
                        banner = ResultBanner(
                            BannerKind.SUCCESS,
                            title.removeSuffix("。"),
                            joinDetail(label.subject, MANAGEMENT_DONE_SUFFIX)
                        )
                        onDone?.invoke()
                    }
                }
                pending = pending - operation
                refresh()
            }.onFailure { throwable ->
                pending = pending - operation
                if (throwable is CancellationException) throw throwable
            }
        }
    }

    /**
     * Reads the overview until it holds the queue as the terminal left it after the command
     * [commandId] (at most [MANAGEMENT_UPLOAD_WAIT_MILLIS]; the venue's network can take several
     * seconds).
     */
    private suspend fun awaitTerminalUpload(api: ManagementApi, result: ManagementCommandResult, commandId: String) {
        val completedAt = result.completedAtMillis ?: return
        val startedAt = System.currentTimeMillis()
        var limit = MANAGEMENT_UPLOAD_WAIT_MILLIS
        while (true) {
            val read = runCatching { api.fetchOverview() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            if (read != null) {
                overview = read
                serverUnreachable = false
                if (managementOverviewShows(read, commandId, completedAt)) return
                // A terminal that names its commands will say it; wait for that a little longer
                // than for a guess by the time.
                if (read.handledCommandIds != null) limit = MANAGEMENT_NAMED_UPLOAD_WAIT_MILLIS
            }
            if (System.currentTimeMillis() - startedAt >= limit) return
            delay(1_000L)
        }
    }

    /** A queue operation of [request]; its success title is the action's own sentence. */
    fun queueAction(request: ManagementTerminalActionRequest, operation: String, subject: String, onDone: (() -> Unit)? = null) {
        val current = overview ?: return
        val keys = request.registrationIds.toSet() + buildSet {
            add(request.machine.id)
            request.targetMachine?.id?.let(::add)
        }
        track(
            ManagementOperationLabel(operation, subject, managementQueueActionSuccess(request)),
            keys,
            onDone
        ) { api -> api.terminalQueueAction(current, request) }
    }

    /** An operation that does not wait for the terminal (修改密码): green at once. */
    fun direct(
        label: ManagementOperationLabel,
        onDone: (() -> Unit)? = null,
        /** Runs when the request has ended, either way (not when the banner closes). */
        onFinished: (() -> Unit)? = null,
        send: suspend (ManagementApi) -> String?
    ) {
        banner = ResultBanner(BannerKind.RUNNING, "正在提交", joinDetail(label.operation, label.subject))
        scope.launch {
            runCatching { send(api()) }
                .onSuccess { detail ->
                    banner = ResultBanner(BannerKind.SUCCESS, label.success.removeSuffix("。"), detail ?: label.subject)
                    onDone?.invoke()
                    refresh()
                }
                .onFailure { throwable ->
                    if (throwable !is CancellationException) {
                        fail(failureText(throwable, "请求没有送达服务器，请稍后再试。"), MANAGEMENT_NOT_DONE_TITLE)
                    }
                }
            onFinished?.invoke()
        }
    }

    private fun failureText(throwable: Throwable, fallback: String): String = managementFailureText(throwable, fallback)
}

/** The green title of an operation taken back from 等待执行的操作 (A3): 已撤销暂缓一次. */
internal fun managementCancelledTitle(operation: String): String = "已撤销$operation"

private fun ManagementCommandResult.isWaiting() =
    status.uppercase() in setOf("PENDING", "PROCESSING", "IN_PROGRESS")

private fun ManagementCommandResult.isDone() = status.equals("APPLIED", true)

/** How long the app follows a command the terminal has not answered (the server expires it at 10 minutes). */
internal const val MANAGEMENT_FOLLOW_LIMIT_MILLIS = 11 * 60_000L

/** How long the app waits for the terminal's upload after it carried an operation out. */
internal const val MANAGEMENT_UPLOAD_WAIT_MILLIS = 15_000L

/** The same for a terminal that names the commands its uploads hold (an upload already under way, then the one with the change). */
internal const val MANAGEMENT_NAMED_UPLOAD_WAIT_MILLIS = 30_000L

/**
 * Whether [overview] holds the queue as the terminal left it after the command [commandId].
 *
 * The terminal names the commands it had handled when it built each upload, which settles it.
 * Without that (an older terminal or server) it goes by the time: received in a later whole
 * second than the command was completed. That is only a guess: an upload built before the
 * command and slow on the venue's network passes it, and comparing within the same second let
 * the banner turn green over the old queue in the end-to-end run (2026-12-13).
 */
internal fun managementOverviewShows(overview: ManagementOverview, commandId: String, completedAtMillis: Long): Boolean {
    val handled = overview.handledCommandIds
    return if (handled != null && commandId.isNotEmpty()) {
        commandId.trim().lowercase() in handled
    } else {
        overview.receivedAtMillis > completedAtMillis
    }
}

/**
 * The reason a request failed, in the app's words: the server's own sentence, the terminal's
 * sentences for network failures (never the system's English message), or [fallback].
 */
internal fun managementFailureText(throwable: Throwable, fallback: String): String = when (throwable) {
    is ManagementApiException -> throwable.message?.takeIf { it.isNotBlank() } ?: fallback
    is java.net.SocketTimeoutException -> "连接服务器超时。"
    is java.net.UnknownHostException -> "无法解析服务器地址。"
    is javax.net.ssl.SSLException -> "无法建立安全连接，请检查设备时间或服务器证书。"
    is java.net.ConnectException -> "无法连接服务器。"
    else -> fallback
}

internal fun joinDetail(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString("·")

/**
 * [text] kept on one line where it can (word joiners between its characters, no-break spaces).
 * Only for Chinese text: between a number or a Latin letter and Chinese the joiners take away the
 * gap the system draws there (09:05 创建 became 09:05创建 in the end-to-end run).
 */
/**
 * A panel's description with its last word and full stop kept on one line, so a narrow panel
 * never leaves one character such as "用。" on a line of its own (2026-12-13). Only an ending
 * of Chinese characters is joined: word joiners would stop the spacing around Latin text.
 */
internal fun managementPanelDescription(text: String): String {
    val tail = text.takeLast(3)
    val chinese = tail.none { it == ' ' || (it.code < 0x2E80 && it.isLetterOrDigit()) }
    return if (text.length > 6 && chinese) text.dropLast(3) + managementKeptTogether(tail) else text
}

internal fun managementKeptTogether(text: String): String =
    buildString {
        val spaced = text.replace(' ', '\u00A0')
        var index = 0
        while (index < spaced.length) {
            if (index > 0) append('\u2060')
            val next = index + Character.charCount(spaced.codePointAt(index))
            append(spaced, index, next)
            index = next
        }
    }

/**
 * The pieces of a facts line, each but the last ending in its dot, laid out one after another so
 * a line wraps only between them (约 12 分钟后游玩 was split into 游 and 玩).
 */
internal fun managementFactPieces(facts: List<String>): List<String> {
    val shown = facts.filter { it.isNotBlank() }
    return shown.mapIndexed { index, fact -> if (index < shown.lastIndex) "$fact·" else fact }
}
