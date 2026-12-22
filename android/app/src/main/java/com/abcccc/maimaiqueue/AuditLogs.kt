package com.abcccc.maimaiqueue

import java.util.UUID

enum class AuditLogCategory {
    MACHINE_A,
    MACHINE_B,
    MACHINE_C,
    MACHINE_D,
    MACHINE_E,
    MACHINE_F,
    MACHINE_G,
    MACHINE_H,
    MACHINE_I,
    MACHINE_J,
    SYSTEM,
    PLAYER_PROFILE
}

enum class AuditLogSource {
    ON_SITE_TERMINAL,
    QQ_BOT,
    SYSTEM_AUTOMATIC,
    WEBSITE_REMOTE,
    MOBILE_DEVICE,
    MANAGEMENT_APP,
    /** 移动端: the player app (design 3.8), whose commands come as WEBSITE_REMOTE with operation_client MOBILE. */
    MOBILE_APP,
    /**
     * 网页端管理端: management commands that come as MANAGEMENT_APP with operation_client WEB
     * (docs/plans/management-additions-api-2026-12.md 一).
     */
    MANAGEMENT_WEB
}

/** The management app or the web management console: both speak as 管理端 to players. */
internal val AuditLogSource.isManagement: Boolean
    get() = this == AuditLogSource.MANAGEMENT_APP || this == AuditLogSource.MANAGEMENT_WEB

/** The log source of a management command, by its operation_client. */
internal fun managementAuditLogSource(operationClient: String?): AuditLogSource =
    if (operationClient == MANAGEMENT_WEB_OPERATION_CLIENT) {
        AuditLogSource.MANAGEMENT_WEB
    } else {
        AuditLogSource.MANAGEMENT_APP
    }

internal const val MANAGEMENT_WEB_OPERATION_CLIENT = "WEB"

enum class PublicQueueEventType {
    REGISTRATION_ADDED,
    REGISTRATION_REMOVED,
    REGISTRATION_UPDATED,
    QUEUE_REORDERED,
    PLAYING_CHANGED,
    NO_SHOW_DEFERRED,
    NO_SHOW_MOVED_TO_TAIL,
    NO_SHOW_REMOVED,
    TEMPORARY_AWAY_EXPIRED,
    ONLINE_REGISTRATION_ADDED,
    ONLINE_CHECK_IN_COMPLETED,
    ONLINE_CHECK_IN_TIMED_OUT,
    ONLINE_CHECK_IN_MISSED,
    ABSENCE_CHANGED,
    MACHINE_STOPPED,
    MACHINE_RESTORED,
    REGISTRATION_OPENED,
    REGISTRATION_CLOSED,
    QUEUE_RESTORED,
    QUEUE_RESET,
    OTHER
}

enum class PublicQueueNotificationCategory {
    QUEUE_CHANGES,
    PLAYING_POSITION,
    ONLINE_CHECK_IN,
    ABSENCE,
    MACHINE_STATUS
}

data class AuditPlayerContact(
    val registrationKey: Int,
    val profileId: String,
    val qqNumber: String
)

data class AuditMachineIdentity(
    val stableId: String,
    val name: String
)

/**
 * The sources the log filters offer after 全部 (log categories 三, 1.4.0). QQ Bot is not among
 * them while the Bot is paused (maintainer 2026-12-15); its old entries are listed under 全部.
 */
internal val AUDIT_LOG_SOURCE_FILTERS = listOf(
    AuditLogSource.ON_SITE_TERMINAL,
    // 网页端 and 移动端 as one (1.4.1, maintainer 2026-12-15: “区分这两者并没有必要”).
    AuditLogSource.MOBILE_DEVICE,
    AuditLogSource.MANAGEMENT_APP,
    AuditLogSource.SYSTEM_AUTOMATIC
)

/** The sources 移动设备 stands for, in the filter and in a row. */
internal val AUDIT_LOG_MOBILE_DEVICE_SOURCES = setOf(
    AuditLogSource.MOBILE_APP,
    AuditLogSource.WEBSITE_REMOTE,
    AuditLogSource.MOBILE_DEVICE
)

/** Whether an entry from [source] is listed under the filter [filter] (null is 全部). */
internal fun auditLogSourceMatches(source: AuditLogSource, filter: AuditLogSource?): Boolean = when (filter) {
    null -> true
    AuditLogSource.MANAGEMENT_APP, AuditLogSource.MANAGEMENT_WEB ->
        source == AuditLogSource.MANAGEMENT_APP || source == AuditLogSource.MANAGEMENT_WEB
    // 移动设备: the website and the player app, and a scan join before 1.4.0 from either.
    AuditLogSource.MOBILE_DEVICE, AuditLogSource.MOBILE_APP, AuditLogSource.WEBSITE_REMOTE ->
        source in AUDIT_LOG_MOBILE_DEVICE_SOURCES
    else -> source == filter
}

/**
 * Who did an entry, by a player profile: the nickname in its closing 由“X”操作。 (or 由“X”本人操作。)
 * opens that profile, on the terminal and on the management side (1.4.1: the operator of a removal
 * on the terminal, as a remote player operation names its player).
 */
internal data class AuditLogActor(val profileId: String, val name: String)

data class AuditLogEntry(
    val id: String,
    val timestampMillis: Long,
    val category: AuditLogCategory,
    val title: String,
    val detail: String,
    val source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    val queueId: String? = null,
    val publicEventType: PublicQueueEventType? = null,
    val notificationCategories: Set<PublicQueueNotificationCategory> = emptySet(),
    val affectedRegistrationKeys: List<Int> = emptyList(),
    val affectedPlayerContacts: List<AuditPlayerContact> = emptyList(),
    val machineStableId: String? = null,
    val machineName: String? = null,
    /** What the players concerned are told about this, in words of their own (PlayerNotices). */
    val playerNotices: List<PlayerNotice> = emptyList(),
    /** Which operation this is ([AuditLogOperation]); null in entries written before 1.4.0. */
    val operation: String? = null,
    /** The entry of the operation this one is an outcome of, such as an automatic removal at a round's end. */
    val parentId: String? = null,
    /** The registrations it concerns, as the name tiles of its row. */
    val subjects: List<AuditLogSubject> = emptyList(),
    /** The queue right after the operation; null in outcome entries, entries without registrations and old entries. */
    val layout: AuditLogLayout? = null,
    /**
     * The player who did this from a phone or a computer to other players' registrations
     * (玩家操作现场队列, 1.4.0): their player profile and its nickname. The log names them
     * (“由“北川”操作。”), and the nickname opens the profile. Null for everything else.
     */
    val actorProfileId: String? = null,
    val actorName: String? = null,
    /**
     * The words the operation's feedback on the screen uses (“登记已移除”), which say the result,
     * while [title] names the operation (log categories 四, 1.4.0). Only while the terminal is
     * running: never stored or uploaded.
     */
    val feedbackTitle: String? = null
)

internal fun AuditLogEntry.withMachineIdentity(identity: AuditMachineIdentity?): AuditLogEntry {
    if (!category.supportsMachineIdentity()) {
        return if (machineStableId == null && machineName == null) {
            this
        } else {
            copy(machineStableId = null, machineName = null)
        }
    }
    if (identity == null || (machineStableId != null && machineName != null)) return this
    return copy(
        machineStableId = machineStableId ?: identity.stableId,
        machineName = machineName ?: identity.name
    )
}

internal fun AuditLogCategory.supportsMachineIdentity(): Boolean = when (this) {
    AuditLogCategory.SYSTEM,
    AuditLogCategory.PLAYER_PROFILE -> false
    else -> true
}

internal fun AuditLogEntry.withAffectedPlayerContacts(
    registrations: Collection<Registration>,
    playerProfiles: Collection<PlayerProfile>
): AuditLogEntry {
    val concernedKeys = (affectedRegistrationKeys + playerNotices.mapNotNull(PlayerNotice::registrationKey)).distinct()
    if (concernedKeys.isEmpty()) return this
    val registrationsByKey = registrations.associateBy(Registration::key)
    val profilesById = playerProfiles.associateBy(PlayerProfile::id)
    val discovered = concernedKeys.mapNotNull { registrationKey ->
        val registration = registrationsByKey[registrationKey] ?: return@mapNotNull null
        val profileId = registration.playerProfileId ?: return@mapNotNull null
        val qqNumber = profilesById[profileId]
            ?.normalizedQqNumber()
            ?.takeIf(::isValidQqNumber)
            ?: return@mapNotNull null
        AuditPlayerContact(
            registrationKey = registrationKey,
            profileId = profileId,
            qqNumber = qqNumber
        )
    }
    return copy(
        affectedPlayerContacts = (affectedPlayerContacts + discovered)
            .distinctBy(AuditPlayerContact::registrationKey)
    )
}

fun createAuditLogEntry(
    category: AuditLogCategory,
    title: String,
    detail: String,
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis(),
    publicEventType: PublicQueueEventType? = null,
    notificationCategories: Set<PublicQueueNotificationCategory> = emptySet(),
    affectedRegistrationKeys: Collection<Int> = emptyList()
): AuditLogEntry = AuditLogEntry(
    id = UUID.randomUUID().toString(),
    timestampMillis = timestampMillis,
    category = category,
    // In the words of 1.4.0, whatever words the caller used (log categories 四).
    title = shownAuditLogTitle(title),
    feedbackTitle = compactAppMiddleDotSpacing(title),
    detail = compactAppMiddleDotSpacing(detail),
    source = source,
    operation = auditLogOperation(title),
    publicEventType = publicEventType,
    notificationCategories = notificationCategories.ifEmpty {
        publicEventType?.let(::notificationCategoryForEventType)?.let(::setOf).orEmpty()
    },
    affectedRegistrationKeys = affectedRegistrationKeys.distinct()
)

/** Its turn came before its check-in and it skipped that turn; [old] is the registration before. */
internal fun Registration.skippedItsTurnUnsigned(old: Registration): Boolean =
    old.requiresOnSiteCheckIn && requiresOnSiteCheckIn &&
        temporaryAwaySkippedTurns > old.temporaryAwaySkippedTurns

fun createQueueAuditLog(
    category: AuditLogCategory,
    machineLabel: String,
    before: MachineQueue,
    after: MachineQueue,
    titleOverride: String? = null,
    publicEventTypeOverride: PublicQueueEventType? = null,
    affectedRegistrationKeysOverride: Collection<Int> = emptyList(),
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis(),
    /** The registrations that left were taken out by the player, not by someone else. */
    removedByPlayer: Boolean = false,
    /**
     * Who held the playing position before the operation, where [before] leaves some of them out
     * because they have an entry of their own (a no-show): the playing position did not change
     * “由空”.
     */
    playingBefore: List<Registration>? = null,
    /** 推进至指定等待位置: the registrations whose rounds it recorded, now back at the tail. */
    recordedRoundPlayers: List<Registration> = emptyList(),
    /**
     * Who holds the playing position now, where [after] leaves out a registration the system
     * brought over from the other machine (its own entry, 自动转至): it still plays beside them.
     */
    playingAfter: List<Registration>? = null,
    /**
     * Registrations somebody named in the operation (removed by hand, for example): what happened to
     * them is that operation, never an outcome of their turn (createQueueAuditLogs namedKeys).
     */
    namedKeys: Set<Int> = emptySet(),
    /** The change applies to the round being played (补入至游玩位置), not from the next round. */
    appliesToCurrentRound: Boolean = false
): AuditLogEntry? {
    if (before == after) return null
    val details = mutableListOf<String>()
    // An undo puts back what was there; it records nothing anew (review 2026-12-21: undoing 结束本轮
    // said a no-show had been recorded).
    val restoring = publicEventTypeOverride == PublicQueueEventType.QUEUE_RESTORED
    val changeKinds = mutableSetOf<String>()
    // The title of each postponement change, so that one kind of change gets its own title
    // (登记将暂缓一次 and so on, as the management app writes them); "" when it has none.
    val absenceTitles = mutableSetOf<String>()
    val beforeByKey = before.allRegistrations.associateBy { it.key }
    val afterByKey = after.allRegistrations.associateBy { it.key }
    val added = after.allRegistrations.filter { it.key !in beforeByKey }
    val removed = before.allRegistrations.filter { it.key !in afterByKey }
    val removedPendingCheckIn = removed.filter { it.requiresOnSiteCheckIn }
    val temporaryAwayExpired = if (
        publicEventTypeOverride == null ||
        publicEventTypeOverride == PublicQueueEventType.TEMPORARY_AWAY_EXPIRED ||
        publicEventTypeOverride == PublicQueueEventType.ONLINE_CHECK_IN_MISSED
    ) {
        // 轮空一次 counts in the same three skipped turns as 暂时离开. One that somebody removed by
        // name was removed by them, not by the rule (review 2026-12-21: a removal by 管理端 or a
        // player read “登记已自动移除”).
        removed.filter {
            it.key !in namedKeys &&
            (it.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY ||
                it.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN) &&
                it.temporaryAwaySkippedTurns >= 3
        }
    } else {
        emptyList()
    }
    val temporaryAwayExpiredKeys = temporaryAwayExpired.mapTo(mutableSetOf()) { it.key }
    val otherRemoved = removed.filter {
        !it.requiresOnSiteCheckIn && it.key !in temporaryAwayExpiredKeys
    }
    val unclassifiedRemoved = removed.filter { it.key !in temporaryAwayExpiredKeys }
    val affectedRegistrationKeys = mutableSetOf<Int>().apply {
        addAll(added.map { it.key })
        addAll(removed.map { it.key })
        addAll(affectedRegistrationKeysOverride)
    }

    if (added.isNotEmpty()) {
        changeKinds += "added"
        // Chosen when joining (允许系统在当前机台和 … 之间安排登记): part of what was done, said
        // as the line for the same choice made later (e2e 2026-12-21).
        val arranged = if (restoring) emptyList() else added.filter(Registration::alsoQueuesAtPairedMachine)
        val arrangedText = "已允许系统在两台机台之间安排登记" +
            if (arranged.isNotEmpty() && arranged.all(Registration::skipsPairedMachineThisRound)) {
                "，游玩一轮之后开始安排"
            } else {
                ""
            }
        details += if (publicEventTypeOverride == PublicQueueEventType.QUEUE_RESTORED) {
            "撤销操作后恢复 ${quotedNames(added)}"
        } else if (arranged.isNotEmpty() && arranged.size == added.size) {
            "${quotedNames(added)}已加入排队，并${arrangedText.removePrefix("已")}"
        } else {
            "${quotedNames(added)}已加入排队"
        }
        if (arranged.isNotEmpty() && arranged.size != added.size) {
            details += "${quotedNames(arranged)}$arrangedText"
        }
        // Two registrations that joined as a fixed pair (与朋友共同游玩, 为他人线上加入排队): the pair is
        // part of what happened. A pair with a registration already there is said below.
        if (!restoring) {
            val addedKeys = added.mapTo(mutableSetOf(), Registration::key)
            added.forEach { registration ->
                val partner = registration.fixedPartnerKey?.takeIf { it in addedKeys }?.let(afterByKey::get)
                if (partner != null && registration.key < partner.key) {
                    changeKinds += "pair"
                    val passing = if (registration.allowsPassing) "，并允许后方的登记越过" else ""
                    details += "“${registration.displayId}”已与“${partner.displayId}”组成固定组合$passing"
                }
            }
        }
    }
    if (removed.isNotEmpty()) {
        changeKinds += "removed"
        when (publicEventTypeOverride) {
            PublicQueueEventType.NO_SHOW_REMOVED ->
                details += "${quotedNames(removed)}本次未到场，登记已移除"
            PublicQueueEventType.ONLINE_CHECK_IN_TIMED_OUT -> {
                if (removedPendingCheckIn.isNotEmpty()) {
                    details += "${quotedNames(removedPendingCheckIn)}未在本次 $ONLINE_REGISTRATION_CHECK_IN_MINUTES 分钟签到时限内完成现场签到，登记已自动移除"
                }
                if (otherRemoved.isNotEmpty()) details += "${quotedNames(otherRemoved)}的登记已移除"
            }
            PublicQueueEventType.ONLINE_CHECK_IN_MISSED -> {
                if (removedPendingCheckIn.isNotEmpty()) {
                    details += "${quotedNames(removedPendingCheckIn)}再次轮到进入游玩位置时仍未完成现场签到，登记已自动移除"
                }
                if (otherRemoved.isNotEmpty()) details += "${quotedNames(otherRemoved)}的登记已移除"
            }
            else -> if (unclassifiedRemoved.isNotEmpty()) {
                details += if (removedByPlayer) {
                    "${quotedNames(unclassifiedRemoved)}已退出排队"
                } else {
                    "${quotedNames(unclassifiedRemoved)}的登记已移除"
                }
            }
        }
        val awayExpired = temporaryAwayExpired.filter { it.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY }
        val skipExpired = temporaryAwayExpired.filter { it.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN }
        if (awayExpired.isNotEmpty()) {
            details += "${quotedNames(awayExpired)}已轮空 3 次，再次轮到时仍为暂时离开，登记已自动移除"
        }
        if (skipExpired.isNotEmpty()) {
            details += "${quotedNames(skipExpired)}已轮空 3 次，再次轮到时仍设为轮空一次，登记已自动移除"
        }
    }

    // 重新开始待签到计时 (and 重新开始全部计时) gives these a fresh check-in window; an undo puts an
    // earlier start back. Said after the playing timer, as the operation names them.
    val checkInTimerRestarted = mutableListOf<Registration>()
    val checkInTimerPutBack = mutableListOf<Registration>()
    beforeByKey.keys.intersect(afterByKey.keys).forEach { key ->
        val old = beforeByKey.getValue(key)
        val new = afterByKey.getValue(key)
        val oldCheckInStart = old.onSiteCheckInStartedAtMillis
        val newCheckInStart = new.onSiteCheckInStartedAtMillis
        if (
            old.requiresOnSiteCheckIn && new.requiresOnSiteCheckIn &&
            oldCheckInStart != null && newCheckInStart != null && oldCheckInStart != newCheckInStart
        ) {
            if (newCheckInStart > oldCheckInStart) checkInTimerRestarted += new else checkInTimerPutBack += new
        }
        // Changed while it plays: this round stays as it is (maintainer, 2026-11-26). 补入至游玩位置
        // changes the round itself: the player shares it with the registration moved in.
        val fromNextRound = if (
            !appliesToCurrentRound &&
            before.playing.any { it.key == key } && after.playing.any { it.key == key }
        ) {
            "，本轮游玩结束后生效"
        } else {
            ""
        }
        if (old.displayId != new.displayId) {
            affectedRegistrationKeys += key
            changeKinds += "renamed"
            details += "“${old.displayId}”的昵称已改为“${new.displayId}”"
        }
        if (old.gender != new.gender) {
            affectedRegistrationKeys += key
            changeKinds += "profile"
            details += "“${new.displayId}”的性别已修改"
        }
        if (old.preference != new.preference) {
            affectedRegistrationKeys += key
            changeKinds += "preference"
            // When the fixed pair ended with it, the line about the pair says the preference.
            if (!(old.fixedPartnerKey != null && new.fixedPartnerKey == null)) {
                details += "“${new.displayId}”的本次游玩偏好已改为“${queuePreferenceLabel(new)}”$fromNextRound"
            }
        }
        if (old.alsoQueuesAtPairedMachine != new.alsoQueuesAtPairedMachine) {
            affectedRegistrationKeys += key
            changeKinds += "paired_machine"
            // Worded without a subject who did it: the choice also ends by itself, for example
            // when a fixed pair is formed.
            details += when {
                !new.alsoQueuesAtPairedMachine ->
                    "“${new.displayId}”不再由系统在两台机台之间安排，登记留在当前机台"
                new.skipsPairedMachineThisRound ->
                    "“${new.displayId}”已允许系统在两台机台之间安排登记，游玩一轮之后开始安排"
                else -> "“${new.displayId}”已允许系统在两台机台之间安排登记"
            }
        }
        // The choice belongs to 单人游玩 outside a fixed pair: when it ends because the
        // preference changed or a pair was formed, the line about that change says it all.
        if (
            old.allowsPassing != new.allowsPassing &&
            old.preference == new.preference &&
            old.fixedPartnerKey == new.fixedPartnerKey
        ) {
            affectedRegistrationKeys += key
            changeKinds += "passing"
            val partner = new.fixedPartnerKey?.let(afterByKey::get)
            when {
                partner == null -> details += if (new.allowsPassing) {
                    "“${new.displayId}”已允许后方的登记越过，与前方的登记共同游玩$fromNextRound"
                } else {
                    "“${new.displayId}”不再允许后方的登记越过$fromNextRound"
                }
                // A fixed pair has one choice: said once, for both.
                key < partner.key -> details += if (new.allowsPassing) {
                    "“${new.displayId}”和“${partner.displayId}”的固定组合已允许后方的登记越过，与前方的登记共同游玩$fromNextRound"
                } else {
                    "“${new.displayId}”和“${partner.displayId}”的固定组合不再允许后方的登记越过$fromNextRound"
                }
            }
        }
        // Two registrations that formed a pair with each other: said once, for both (it read
        // “乙已与丙组成固定组合；丙已与乙组成固定组合”).
        val newPartnerKey = new.fixedPartnerKey
        val pairAlreadySaid = old.fixedPartnerKey == null && newPartnerKey != null &&
            newPartnerKey < key &&
            beforeByKey[newPartnerKey]?.let { it.fixedPartnerKey == null } == true &&
            afterByKey[newPartnerKey]?.fixedPartnerKey == key
        if (old.fixedPartnerKey != new.fixedPartnerKey && pairAlreadySaid) {
            affectedRegistrationKeys += key
            changeKinds += "pair"
        } else if (old.fixedPartnerKey != new.fixedPartnerKey) {
            affectedRegistrationKeys += key
            changeKinds += "pair"
            details += when {
                old.fixedPartnerKey == null && new.fixedPartnerKey != null -> {
                    val partnerName = afterByKey[new.fixedPartnerKey]?.displayId
                    // The answer given while the pair was formed belongs to the same sentence.
                    val passing = if (new.allowsPassing) "，并允许后方的登记越过" else ""
                    if (partnerName == null) {
                        "“${new.displayId}”已组成固定组合$passing"
                    } else {
                        "“${new.displayId}”已与“${partnerName}”组成固定组合$passing"
                    }
                }
                old.fixedPartnerKey != null && new.fixedPartnerKey == null ->
                    "“${new.displayId}”的固定组合已解除，本次游玩偏好为“${queuePreferenceLabel(new)}”"
                else -> {
                    val oldPartnerName = old.fixedPartnerKey?.let(beforeByKey::get)?.displayId
                    val newPartnerName = new.fixedPartnerKey?.let(afterByKey::get)?.displayId
                    when {
                        oldPartnerName != null && newPartnerName != null ->
                            "“${new.displayId}”的固定组合已由“${oldPartnerName}”改为“${newPartnerName}”"
                        newPartnerName != null -> "“${new.displayId}”已改为与“${newPartnerName}”组成固定组合"
                        else -> "“${new.displayId}”的固定组合已改变"
                    }
                }
            }
        }
        if (old.absenceStatus != new.absenceStatus) {
            affectedRegistrationKeys += key
            changeKinds += "absence"
            absenceTitles += when (new.absenceStatus) {
                QueueAbsenceStatus.DEFER_ONE_ROUND -> "登记将暂缓一次"
                QueueAbsenceStatus.SKIP_ONE_TURN -> "登记将轮空一次"
                QueueAbsenceStatus.TEMPORARILY_AWAY -> "登记已设为暂时离开"
                QueueAbsenceStatus.NONE -> when (old.absenceStatus) {
                    QueueAbsenceStatus.DEFER_ONE_ROUND ->
                        if (new.deferOneRoundUsed && !old.deferOneRoundUsed) "暂缓一次已完成" else "暂缓一次已取消"
                    QueueAbsenceStatus.SKIP_ONE_TURN ->
                        if (new.temporaryAwaySkippedTurns > old.temporaryAwaySkippedTurns) {
                            "轮空一次，已轮空 ${new.temporaryAwaySkippedTurns} 次"
                        } else {
                            "轮空一次已取消"
                        }
                    QueueAbsenceStatus.TEMPORARILY_AWAY -> "暂时离开已取消"
                    QueueAbsenceStatus.NONE -> ""
                }
            }
            // Before the turn a state is written with 将; once it has happened, with 已
            // (maintainer, 2026-11-25).
            details += when (new.absenceStatus) {
                QueueAbsenceStatus.DEFER_ONE_ROUND -> "“${new.displayId}”将暂缓一次"
                QueueAbsenceStatus.SKIP_ONE_TURN -> "“${new.displayId}”将轮空一次"
                QueueAbsenceStatus.TEMPORARILY_AWAY -> "“${new.displayId}”已设为暂时离开"
                QueueAbsenceStatus.NONE -> when (old.absenceStatus) {
                    QueueAbsenceStatus.DEFER_ONE_ROUND ->
                        if (new.deferOneRoundUsed && !old.deferOneRoundUsed) {
                            "“${new.displayId}”的本次机会已跳过"
                        } else {
                            "“${new.displayId}”已取消暂缓一次"
                        }
                    QueueAbsenceStatus.SKIP_ONE_TURN ->
                        if (new.temporaryAwaySkippedTurns > old.temporaryAwaySkippedTurns) {
                            "“${new.displayId}”已轮空一次并移至队尾，已轮空 ${new.temporaryAwaySkippedTurns} 次"
                        } else {
                            "“${new.displayId}”已取消轮空一次"
                        }
                    QueueAbsenceStatus.TEMPORARILY_AWAY -> "“${new.displayId}”已取消暂时离开"
                    QueueAbsenceStatus.NONE -> "“${new.displayId}”已恢复正常排队状态"
                }
            }
        }
        if (
            new.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY &&
            new.temporaryAwaySkippedTurns > old.temporaryAwaySkippedTurns
        ) {
            affectedRegistrationKeys += key
            changeKinds += "absence"
            absenceTitles += "暂时离开，已轮空 ${new.temporaryAwaySkippedTurns} 次"
            details += "“${new.displayId}”已轮空 ${new.temporaryAwaySkippedTurns} 次"
        }
        if (new.skippedItsTurnUnsigned(old)) {
            affectedRegistrationKeys += key
            changeKinds += "absence"
            absenceTitles += "未签到，已轮空一次"
            details += "“${new.displayId}”轮到进入游玩位置时尚未完成现场签到，已轮空一次并移至队尾"
        }
        if (old.isTemporary && !new.isTemporary) {
            affectedRegistrationKeys += key
            changeKinds += "claimed"
            details += "“${new.displayId}”已认领登记"
        }
        if (
            old.playerProfileId != new.playerProfileId &&
            new.playerProfileId != null &&
            !(old.isTemporary && !new.isTemporary)
        ) {
            affectedRegistrationKeys += key
            changeKinds += "claimed"
            details += "“${new.displayId}”已关联玩家资料"
        }
        if (restoring && new.noShowCount != old.noShowCount) {
            affectedRegistrationKeys += key
            details += if (new.noShowCount > 0) {
                "“${new.displayId}”的未到场记录已恢复为 ${new.noShowCount} 次"
            } else {
                "“${new.displayId}”的未到场记录已清除"
            }
        } else if (new.noShowCount > old.noShowCount) {
            affectedRegistrationKeys += key
            changeKinds += "no_show"
            details += "“${new.displayId}”已记录第 ${new.noShowCount} 次未到场"
        }
        if (!restoring && old.noShowCount > 0 && new.noShowCount == 0) {
            affectedRegistrationKeys += key
            changeKinds += "no_show_cleared"
            details += "“${new.displayId}”正常完成游玩，未到场记录已清除"
        }
        if (old.requiresOnSiteCheckIn != new.requiresOnSiteCheckIn) {
            affectedRegistrationKeys += key
            changeKinds += "check_in"
            if (!new.requiresOnSiteCheckIn) changeKinds += "check_in_completed"
            details += if (new.requiresOnSiteCheckIn && restoring) {
                "“${new.displayId}”已恢复为尚未签到的线上登记"
            } else if (new.requiresOnSiteCheckIn) {
                "“${new.displayId}”已标记为线上登记，需在现场签到"
            } else if (source == AuditLogSource.MANAGEMENT_APP || source == AuditLogSource.MANAGEMENT_WEB) {
                // 立即签到 needs nobody on site (copy consistency 2026-12-21).
                "管理端已为“${new.displayId}”完成签到"
            } else {
                "“${new.displayId}”已在现场完成签到"
            }
        }
    }

    if (recordedRoundPlayers.isNotEmpty()) {
        affectedRegistrationKeys += recordedRoundPlayers.map { it.key }
        // In the words of its confirmation: 每补记一轮，该轮玩家的登记会回到队尾.
        details += "已补记游玩轮次，${quotedNames(recordedRoundPlayers)}的登记已回到队尾"
    }
    if (before.playing.map { it.key } != after.playing.map { it.key }) {
        affectedRegistrationKeys += before.playing.map { it.key }
        affectedRegistrationKeys += after.playing.map { it.key }
        changeKinds += "playing"
        details += "游玩位置由${positionNames(playingBefore ?: before.playing)}变为${positionNames(playingAfter ?: after.playing)}"
    }
    val beforeOrder = before.allRegistrations.map { it.key }
    val afterOrder = after.allRegistrations.map { it.key }
    if (beforeOrder.toSet() == afterOrder.toSet() && beforeOrder != afterOrder) {
        affectedRegistrationKeys += afterOrder
        changeKinds += "order"
        if ("playing" !in changeKinds) {
            // The playing position did not change: name the waiting registrations only.
            details += "等待顺序已调整为${quotedNames(after.waiting)}"
        }
    }
    if (
        before.playingStartedAtMillis != after.playingStartedAtMillis &&
        before.playing.map { it.key } == after.playing.map { it.key }
    ) {
        changeKinds += "timer"
        details += if (
            !restoring && after.playing.isNotEmpty() &&
            after.playing.all { new -> new.lastPlayedAtMillis != beforeByKey[new.key]?.lastPlayedAtMillis }
        ) {
            // A round ended with nobody to take the place: the same players play the next one
            // (结束本轮 with an empty waiting order). Its timer was not just reset.
            "${quotedNames(after.playing)}再次进入游玩位置"
        } else if (
            (after.playingStartedAtMillis ?: Long.MAX_VALUE) < (before.playingStartedAtMillis ?: Long.MIN_VALUE)
        ) {
            // An undo or a restore: the round's timer is back where it was, not started again.
            "游玩计时已恢复为原来的开始时间"
        } else {
            // One timer, one name: 游玩计时 and 待签到计时, as the buttons say (maintainer 2026-12-21: “统一”).
            "游玩计时已重新开始"
        }
    }
    if (checkInTimerRestarted.isNotEmpty()) {
        details += "${quotedNames(checkInTimerRestarted)}的待签到计时已重新开始"
    }
    if (checkInTimerPutBack.isNotEmpty()) {
        details += "${quotedNames(checkInTimerPutBack)}的待签到计时已恢复为原来的开始时间"
    }

    val publicEventType = publicEventTypeOverride ?: when {
        temporaryAwayExpired.isNotEmpty() -> PublicQueueEventType.TEMPORARY_AWAY_EXPIRED
        // A check-in and nothing else, as 管理端's 立即签到 or a scan sends it: the same entry as
        // 已到场 on the terminal (handoff 8.70, point 4).
        changeKinds == setOf("check_in", "check_in_completed") -> PublicQueueEventType.ONLINE_CHECK_IN_COMPLETED
        "no_show" in changeKinds -> PublicQueueEventType.REGISTRATION_UPDATED
        "absence" in changeKinds -> PublicQueueEventType.ABSENCE_CHANGED
        "added" in changeKinds && "removed" !in changeKinds -> PublicQueueEventType.REGISTRATION_ADDED
        "removed" in changeKinds && "added" !in changeKinds -> PublicQueueEventType.REGISTRATION_REMOVED
        "playing" in changeKinds -> PublicQueueEventType.PLAYING_CHANGED
        "order" in changeKinds -> PublicQueueEventType.QUEUE_REORDERED
        changeKinds.isNotEmpty() -> PublicQueueEventType.REGISTRATION_UPDATED
        else -> PublicQueueEventType.OTHER
    }
    val generatedTitle = when (publicEventType) {
        PublicQueueEventType.NO_SHOW_DEFERRED -> "记录未到场并暂缓一次"
        PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL -> "未到场，已移至队尾"
        PublicQueueEventType.NO_SHOW_REMOVED -> "未到场，已移除登记"
        PublicQueueEventType.TEMPORARY_AWAY_EXPIRED ->
            if (temporaryAwayExpired.all { it.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY }) {
                "暂时离开已达轮空上限"
            } else {
                "已达轮空上限，登记已移除"
            }
        PublicQueueEventType.ONLINE_REGISTRATION_ADDED -> "线上登记已创建"
        PublicQueueEventType.ONLINE_CHECK_IN_COMPLETED -> "线上登记已完成签到"
        PublicQueueEventType.ONLINE_CHECK_IN_TIMED_OUT -> "线上登记签到超时"
        PublicQueueEventType.ONLINE_CHECK_IN_MISSED -> "未签到登记已自动移除"
        else -> when {
            "added" in changeKinds && "removed" !in changeKinds -> "登记已创建"
            "removed" in changeKinds && "added" !in changeKinds ->
                if (removedByPlayer) "登记已退出排队" else "登记已移除"
            "claimed" in changeKinds -> "登记已认领"
            "renamed" in changeKinds -> "登记昵称已修改"
            "profile" in changeKinds -> "登记资料已更新"
            "no_show" in changeKinds -> "未到场状态已更新"
            "check_in" in changeKinds -> "线上登记签到状态已更新"
            "absence" in changeKinds -> absenceTitles.singleOrNull()?.takeIf(String::isNotEmpty)
                ?: "暂缓一次、轮空一次或暂时离开状态已更新"
            "pair" in changeKinds -> "固定组合已修改"
            "preference" in changeKinds -> "游玩偏好已更改"
            "paired_machine" in changeKinds -> "两台机台之间的安排已更改"
            // The choice belongs to the play preference.
            "passing" in changeKinds -> "游玩偏好已更改"
            "playing" in changeKinds -> "游玩位置已更新"
            "order" in changeKinds -> "等待顺序已调整"
            "timer" in changeKinds -> "本轮计时已重置"
            else -> "队列已更新"
        }
    }
    val notificationCategories = buildSet {
        add(notificationCategoryForEventType(publicEventType))
        if ("playing" in changeKinds) add(PublicQueueNotificationCategory.PLAYING_POSITION)
        if (
            "check_in" in changeKinds ||
            removedPendingCheckIn.isNotEmpty()
        ) add(PublicQueueNotificationCategory.ONLINE_CHECK_IN)
        if (
            "absence" in changeKinds ||
            "no_show" in changeKinds ||
            "no_show_cleared" in changeKinds ||
            temporaryAwayExpired.isNotEmpty()
        ) add(PublicQueueNotificationCategory.ABSENCE)
        if (
            changeKinds.any {
                it in setOf(
                    "added",
                    "removed",
                    "renamed",
                    "profile",
                    "preference",
                    "pair",
                    "claimed",
                    "timer"
                )
            } || "order" in changeKinds && "playing" !in changeKinds
        ) add(PublicQueueNotificationCategory.QUEUE_CHANGES)
    }
    return createAuditLogEntry(
        category = category,
        // Titles name no machine: the row shows it on its own (plan 决定 4, 2026-12-14).
        title = titleOverride?.let { auditLogTitleWithoutMachine(it, machineLabel) } ?: generatedTitle,
        detail = if (details.isEmpty()) {
            "队列状态发生变化。"
        } else {
            details.distinct().joinToString(separator = "；", postfix = "。")
        },
        source = source,
        timestampMillis = timestampMillis,
        publicEventType = publicEventType,
        notificationCategories = notificationCategories,
        affectedRegistrationKeys = affectedRegistrationKeys
    )
}

/**
 * The title of the entry of [action] itself, in the words the terminal has always written (they
 * are shown as 1.4.0 names them, [modernAuditLogTitle]); null where the change says it best: an
 * added registration, a no-show (its own entries by resolution, the rest is what followed), a
 * transfer, an online registration's timeout, a restore.
 */
internal fun semanticQueueLogTitle(action: QueueAction, before: MachineQueue? = null): String? = when (action) {
    is QueueAction.FinishRound -> "本轮已结束"
    is QueueAction.EndRoundOnly -> AUDIT_LOG_END_ROUND_ONLY_TITLE
    is QueueAction.RemoveCurrentRoundAndStartNext -> "本轮登记已移除"
    is QueueAction.EnterPlayingPosition -> "游玩位置已更新"
    is QueueAction.RestartPlayingTimer -> "本轮计时已重置"
    is QueueAction.RestartPendingCheckInTimers -> "待签到计时已重新开始"
    is QueueAction.RestartMachineTimers -> "机台全部计时已重新开始"
    is QueueAction.ReturnPlayingToWaitingFront -> "游玩登记已撤回至等待顺序"
    is QueueAction.MoveWaitingRegistrationIntoCurrentRound -> "等待登记已补入至游玩位置"
    is QueueAction.AdvanceToWaitingPosition -> "指定等待位置已进入游玩位置"
    is QueueAction.DeferOneRound -> "登记将暂缓一次"
    is QueueAction.CancelDeferOneRound -> "暂缓一次已取消"
    is QueueAction.TemporarilyLeave -> "登记已设为暂时离开"
    is QueueAction.CancelTemporaryLeave -> "暂时离开已取消"
    is QueueAction.SkipOneTurn -> "登记将轮空一次"
    is QueueAction.CancelSkipOneTurn -> "轮空一次已取消"
    // A preference change of a fixed pair's registration releases the pair (解除固定组合 on the
    // terminal is one), as the management app's RELEASE_FIXED_PAIR writes it.
    is QueueAction.ChangePreference ->
        if (before?.allRegistrations?.firstOrNull { it.key == action.registrationKey }?.fixedPartnerKey != null) {
            "固定组合已解除"
        } else {
            "游玩偏好已更改"
        }
    is QueueAction.SetAllowsPassing -> "游玩偏好已更改"
    is QueueAction.SetPairedMachineQueueing -> "两台机台之间的安排已更改"
    is QueueAction.CreateFixedPair -> "固定组合已建立"
    // A registration joins (为朋友加入排队, 与朋友共同游玩): 加入排队, the pair said in the detail
    // (copy guide: 加入排队 is the one name of joining; review 2026-12-21).
    is QueueAction.CreateFixedPairWithRegistration -> "登记已创建"
    is QueueAction.RenameRegistration -> "登记昵称已修改"
    is QueueAction.SyncPlayerProfileDetails -> "登记资料已更新"
    is QueueAction.ClaimRegistration, is QueueAction.ClaimWithPlayerProfile -> "登记已认领"
    is QueueAction.RemoveRegistrations -> "登记已移除"
    is QueueAction.LeaveQueue -> "登记已退出排队"
    is QueueAction.MoveWaitingPosition, is QueueAction.ReplaceOrder -> "等待顺序已调整"
    else -> null
}

/**
 * The public event of a no-show [action] by its resolution, as the terminal's own no-show writes
 * it: the reported registrations get their own entry (记录未到场并……), and what followed its own.
 */
internal fun noShowPublicEventType(action: QueueAction): PublicQueueEventType? =
    (action as? QueueAction.MarkNoShow)?.let {
        when (it.resolution) {
            NoShowResolution.DEFER_ONE_ROUND,
            NoShowResolution.DEFER_GROUP_ONE_ROUND -> PublicQueueEventType.NO_SHOW_DEFERRED
            NoShowResolution.MOVE_TO_TAIL -> PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL
            NoShowResolution.REMOVE -> PublicQueueEventType.NO_SHOW_REMOVED
        }
    }

/** The title of a no-show's own entry by its resolution, as the generated one ([noShowPublicEventType]). */
internal fun noShowLogTitle(action: QueueAction): String? = when (noShowPublicEventType(action)) {
    PublicQueueEventType.NO_SHOW_DEFERRED -> "记录未到场并暂缓一次"
    PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL -> "未到场，已移至队尾"
    PublicQueueEventType.NO_SHOW_REMOVED -> "未到场，已移除登记"
    else -> null
}

/** 仅结束本轮 has its own entry (1.4.1); it was written as 本轮已结束 (结束本轮) before. */
internal const val AUDIT_LOG_END_ROUND_ONLY_TITLE = "仅结束本轮"

fun createQueueAuditLogs(
    category: AuditLogCategory,
    machineLabel: String,
    before: MachineQueue,
    after: MachineQueue,
    titleOverride: String? = null,
    publicEventTypeOverride: PublicQueueEventType? = null,
    affectedRegistrationKeysOverride: Collection<Int> = emptyList(),
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis(),
    classifyAvailabilityOutcomes: Boolean = false,
    semanticAction: QueueAction? = null,
    /**
     * Who held the playing position before, where [before] (a baseline across a pair of machines)
     * leaves out a registration the system had brought over and that now went back (a no-show).
     */
    playingBefore: List<Registration>? = null,
    /** Who holds the playing position now, where [after] leaves out a registration brought over. */
    playingAfter: List<Registration>? = null
): List<AuditLogEntry> {
    if (before == after) {
        // A no-show of the only registration playing, one the system had brought over from the
        // other machine, with nobody to enter: it went back there (its own entry, 回到 …) and this
        // machine's queue is as it was without it, but the operation was done here and emptied
        // the playing position (review 2026-12-21).
        if (
            semanticAction is QueueAction.MarkNoShow && playingBefore != null &&
            playingBefore.map(Registration::key) != after.playing.map(Registration::key)
        ) {
            return listOf(
                createAuditLogEntry(
                    category = category,
                    title = auditLogTitleWithoutMachine(titleOverride ?: "未到场处理已完成", machineLabel),
                    detail = "游玩位置由${positionNames(playingBefore)}变为${positionNames(after.playing)}。",
                    source = source,
                    timestampMillis = timestampMillis,
                    publicEventType = PublicQueueEventType.PLAYING_CHANGED,
                    notificationCategories = setOf(
                        notificationCategoryForEventType(PublicQueueEventType.PLAYING_CHANGED)
                    ),
                    affectedRegistrationKeys = (playingBefore + after.playing).map(Registration::key).distinct()
                )
            )
        }
        return emptyList()
    }
    // The entry of what was done names that operation (maintainer 2026-12-15: “每条日志都应该精准的
    // 是那一个操作”), not what the change looks like: 补入至游玩位置 also corrects preferences and was
    // read as 更改游玩偏好, 撤回至等待顺序 as 进入游玩位置.
    @Suppress("NAME_SHADOWING")
    val titleOverride = titleOverride ?: semanticAction?.let { semanticQueueLogTitle(it, before) }

    val beforeByKey = before.allRegistrations.associateBy(Registration::key)
    val afterByKey = after.allRegistrations.associateBy(Registration::key)
    val noShowEventTypes = setOf(
        PublicQueueEventType.NO_SHOW_DEFERRED,
        PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
        PublicQueueEventType.NO_SHOW_REMOVED
    )
    // Only registrations of this machine's queue: one the system brought over from the other
    // machine goes back there without a no-show (QueueEngine), and is not on this baseline
    // (review 2026-12-16).
    val noShowKeys = if (publicEventTypeOverride in noShowEventTypes) {
        when (semanticAction) {
            is QueueAction.MarkNoShow -> semanticAction.registrationKeys
            else -> affectedRegistrationKeysOverride.toSet()
        }.filterTo(mutableSetOf()) { it in beforeByKey || it in afterByKey }
    } else {
        emptySet()
    }
    @Suppress("NAME_SHADOWING")
    val publicEventTypeOverride = publicEventTypeOverride
        ?.takeUnless { it in noShowEventTypes && noShowKeys.isEmpty() }
    val removed = before.allRegistrations.filter { it.key !in afterByKey }
    // What somebody did to a registration by name is that action. It is not an outcome of the
    // registration's turn: one that is removed while its check-in is pending did not miss the
    // check-in, and a postponement that is cancelled was not completed (review 2026-11-27).
    val namedKeys: Set<Int> = when (semanticAction) {
        is QueueAction.RemoveRegistrations -> semanticAction.registrationKeys
        is QueueAction.LeaveQueue -> setOf(semanticAction.registrationKey)
        is QueueAction.TransferRegistrations -> semanticAction.registrationKeys
        is QueueAction.ClearRegistrations -> beforeByKey.keys
        is QueueAction.CancelDeferOneRound -> setOf(semanticAction.registrationKey)
        is QueueAction.CancelSkipOneTurn -> setOf(semanticAction.registrationKey)
        is QueueAction.CancelTemporaryLeave -> setOf(semanticAction.registrationKey)
        else -> emptySet()
    }.let { keys ->
        // A fixed pair is postponed and released together.
        keys + keys.mapNotNull { beforeByKey[it]?.fixedPartnerKey }
    }
    val pendingCheckInRemoved = if (classifyAvailabilityOutcomes) {
        removed.filter {
            it.requiresOnSiteCheckIn && it.key !in noShowKeys && it.key !in namedKeys
        }
    } else {
        emptyList()
    }
    val temporaryAwayExpired = if (classifyAvailabilityOutcomes) {
        removed.filter {
            it.key !in noShowKeys &&
                it.key !in namedKeys &&
                it.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY &&
                it.temporaryAwaySkippedTurns >= 3
        }
    } else {
        emptyList()
    }
    // 轮空一次 counts in the same three skipped turns as 暂时离开 (2026-11-25).
    val skipExpired = if (classifyAvailabilityOutcomes) {
        removed.filter {
            it.key !in noShowKeys &&
                it.key !in namedKeys &&
                it.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN &&
                it.temporaryAwaySkippedTurns >= 3
        }
    } else {
        emptyList()
    }
    val skipCompleted = if (classifyAvailabilityOutcomes) {
        after.allRegistrations.filter { registration ->
            val old = beforeByKey[registration.key]
            registration.key !in noShowKeys &&
                registration.key !in namedKeys &&
                old?.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN &&
                registration.absenceStatus == QueueAbsenceStatus.NONE &&
                registration.temporaryAwaySkippedTurns > old.temporaryAwaySkippedTurns
        }
    } else {
        emptyList()
    }
    val pendingCheckInSkipped = if (classifyAvailabilityOutcomes) {
        after.allRegistrations.filter { registration ->
            val old = beforeByKey[registration.key]
            old != null && registration.skippedItsTurnUnsigned(old)
        }
    } else {
        emptyList()
    }
    val deferredCompleted = if (classifyAvailabilityOutcomes) {
        after.allRegistrations.filter { registration ->
            registration.key !in noShowKeys &&
                registration.key !in namedKeys &&
                beforeByKey[registration.key]?.absenceStatus ==
                QueueAbsenceStatus.DEFER_ONE_ROUND &&
                registration.absenceStatus == QueueAbsenceStatus.NONE
        }
    } else {
        emptyList()
    }
    val noShowRecordsCleared = if (classifyAvailabilityOutcomes) {
        after.allRegistrations.filter { registration ->
            val old = beforeByKey[registration.key]
            old != null && old.noShowCount > 0 && registration.noShowCount == 0
        }
    } else {
        emptyList()
    }
    val temporaryAwayAdvanced = if (classifyAvailabilityOutcomes) {
        after.allRegistrations.filter { registration ->
            val old = beforeByKey[registration.key]
            registration.key !in noShowKeys &&
                old?.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY &&
                registration.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY &&
                registration.temporaryAwaySkippedTurns > old.temporaryAwaySkippedTurns
        }
    } else {
        emptyList()
    }
    val splitKeys = buildSet {
        addAll(noShowKeys)
        addAll(pendingCheckInRemoved.map(Registration::key))
        addAll(pendingCheckInSkipped.map(Registration::key))
        addAll(temporaryAwayExpired.map(Registration::key))
        addAll(skipExpired.map(Registration::key))
        addAll(deferredCompleted.map(Registration::key))
        addAll(skipCompleted.map(Registration::key))
        addAll(temporaryAwayAdvanced.map(Registration::key))
    }
    // 退出排队 is the player's own decision, however it was carried out: the terminal writes 移除本轮
    // 登记 so when the player of the round's only registration chose it (2026-12-21), and its detail
    // said “的登记已移除” under the title 退出排队.
    val removedByPlayer = semanticAction is QueueAction.LeaveQueue ||
        titleOverride?.let { shownAuditLogTitle(it, machineLabel) } == "退出排队"
    // 推进至指定等待位置 records the rounds before the chosen position, and whoever played them is
    // back at the tail, as its confirmation says (每补记一轮，该轮玩家的登记会回到队尾); the log said only
    // who plays now. Registrations that did not play have entries of their own.
    val recordedRoundPlayers = if (semanticAction is QueueAction.AdvanceToWaitingPosition) {
        after.waiting.filter { registration ->
            val old = beforeByKey[registration.key]
            registration.key !in splitKeys && old != null &&
                registration.lastPlayedAtMillis != null &&
                registration.lastPlayedAtMillis != old.lastPlayedAtMillis
        }
    } else {
        emptyList()
    }
    val appliesToCurrentRound = semanticAction is QueueAction.MoveWaitingRegistrationIntoCurrentRound
    // A no-show of a registration the system had brought over from the other machine sends it back
    // there (its own entry, 回到 …) and records nothing: this machine's entry is still the operation,
    // 记录未到场, and not 进入游玩位置 “由空” of whoever entered next (review 2026-12-21).
    val returnedNoShow = semanticAction is QueueAction.MarkNoShow && noShowKeys.isEmpty()
    val entryTitle = titleOverride ?: "未到场处理已完成".takeIf { returnedNoShow }
    val entryPlayingBefore = playingBefore.takeIf { returnedNoShow }
    if (splitKeys.isEmpty() && noShowRecordsCleared.isEmpty()) {
        return listOfNotNull(
            createQueueAuditLog(
                category = category,
                machineLabel = machineLabel,
                before = before,
                after = after,
                titleOverride = entryTitle,
                publicEventTypeOverride = publicEventTypeOverride,
                affectedRegistrationKeysOverride = affectedRegistrationKeysOverride,
                source = source,
                timestampMillis = timestampMillis,
                removedByPlayer = removedByPlayer,
                playingBefore = entryPlayingBefore,
                playingAfter = playingAfter,
                recordedRoundPlayers = recordedRoundPlayers,
                namedKeys = namedKeys,
                appliesToCurrentRound = appliesToCurrentRound
            )
        )
    }

    fun names(registrations: Collection<Registration>): String =
        registrations.joinToString("、") { "“${it.displayId}”" }

    fun event(
        type: PublicQueueEventType,
        title: String,
        detail: String,
        keys: Collection<Int>,
        notificationCategories: Set<PublicQueueNotificationCategory> = emptySet()
    ): AuditLogEntry = createAuditLogEntry(
        category = category,
        title = title,
        detail = detail,
        source = source,
        timestampMillis = timestampMillis,
        publicEventType = type,
        notificationCategories = notificationCategories,
        affectedRegistrationKeys = keys
    )

    val entries = mutableListOf<AuditLogEntry>()
    if (noShowKeys.isNotEmpty()) {
        val registrations = noShowKeys.mapNotNull { beforeByKey[it] ?: afterByKey[it] }
        val stillDeferred = noShowKeys.any {
            afterByKey[it]?.absenceStatus == QueueAbsenceStatus.DEFER_ONE_ROUND
        }
        val detail = when (publicEventTypeOverride) {
            PublicQueueEventType.NO_SHOW_DEFERRED -> {
                if (stillDeferred) {
                    "${names(registrations)}未到场，将暂缓一次。跳过本次机会后，自动解除暂缓。"
                } else {
                    "${names(registrations)}本次未到场，本次机会已跳过，暂缓已自动解除。"
                }
            }
            PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL -> {
                // As the engine did it (review 2026-12-21): “本次不会重新进入游玩位置” only when the
                // same operation started the next round without them; while a round is still being
                // played they may well enter at its end.
                val startNext = semanticAction is QueueAction.MarkNoShow &&
                    semanticAction.startNextWhenPlayingBecomesEmpty
                val wasPlaying = registrations.any { registration ->
                    before.playing.any { it.key == registration.key }
                }
                // Someone entered the playing position: the absent one leaving a round of two
                // changes the list too, while the other player simply plays on (e2e 2026-12-21).
                val playingBeforeKeys = before.playing.mapTo(mutableSetOf(), Registration::key)
                val roundStarted = after.playing.any { it.key !in playingBeforeKeys }
                when {
                    startNext && roundStarted ->
                        "${names(registrations)}本次未到场，登记已移至队尾，本次不会重新进入游玩位置。"
                    !startNext && wasPlaying ->
                        "${names(registrations)}本次未到场，登记已离开游玩位置并移至队尾，游玩位置不会自动补入其他登记。"
                    wasPlaying -> "${names(registrations)}本次未到场，登记已离开游玩位置并移至队尾。"
                    else -> "${names(registrations)}本次未到场，登记已移至队尾。"
                }
            }
            else -> "${names(registrations)}本次未到场，登记已移除。"
        }
        // A fixed partner who stays loses the pair with the absent one; the split below leaves the
        // partner's own change out of every entry (independent review 2026-12-21).
        val pairsEnded = registrations.mapNotNull { absent ->
            val partnerKey = beforeByKey[absent.key]?.fixedPartnerKey
                ?.takeIf { it !in noShowKeys } ?: return@mapNotNull null
            val partner = afterByKey[partnerKey]?.takeIf { it.fixedPartnerKey != absent.key }
                ?: return@mapNotNull null
            partner.key to ("“${absent.displayId}”与“${partner.displayId}”的固定组合已解除，" +
                "“${partner.displayId}”的本次游玩偏好已改为“${queuePreferenceLabel(partner)}”。")
        }
        entries += event(
            type = publicEventTypeOverride ?: PublicQueueEventType.REGISTRATION_UPDATED,
            title = when (publicEventTypeOverride) {
                PublicQueueEventType.NO_SHOW_DEFERRED -> if (stillDeferred) {
                    // The older name: createAuditLogEntry stores its 1.4.0 name, 记录未到场并暂缓一次
                    // (shownAuditLogTitle), as for every other title.
                    "未到场，已暂缓一次"
                } else {
                    "未到场，本次机会已跳过"
                }
                PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL -> "未到场，已移至队尾"
                else -> "未到场，已移除登记"
            },
            detail = detail + pairsEnded.joinToString("") { it.second },
            keys = noShowKeys + pairsEnded.map { it.first }
        ).copy(
            // The words of the result on the screen, the same on every client; the stored titles above stay.
            feedbackTitle = when (publicEventTypeOverride) {
                PublicQueueEventType.NO_SHOW_DEFERRED ->
                    if (stillDeferred) "未到场，登记将暂缓一次" else "未到场，本次机会已跳过"
                PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL -> "未到场，登记已移至队尾"
                else -> "未到场，登记已移除"
            }
        )
    }
    if (pendingCheckInRemoved.isNotEmpty()) {
        entries += event(
            PublicQueueEventType.ONLINE_CHECK_IN_MISSED,
            "未签到登记已自动移除",
            "${names(pendingCheckInRemoved)}再次轮到进入游玩位置时仍未完成现场签到，登记已自动移除。",
            pendingCheckInRemoved.map(Registration::key)
        )
    }
    if (pendingCheckInSkipped.isNotEmpty()) {
        // An older server knows no event type of its own for this; the category makes it reach
        // the players who asked to be told about the check-in of their online registration.
        entries += event(
            PublicQueueEventType.ABSENCE_CHANGED,
            "未签到，已轮空一次",
            OnlineCheckInCopy.skippedOutcome(names(pendingCheckInSkipped)),
            pendingCheckInSkipped.map(Registration::key),
            setOf(PublicQueueNotificationCategory.ONLINE_CHECK_IN)
        )
    }
    if (temporaryAwayExpired.isNotEmpty()) {
        entries += event(
            PublicQueueEventType.TEMPORARY_AWAY_EXPIRED,
            "暂时离开已达轮空上限",
            "${names(temporaryAwayExpired)}已轮空 3 次，再次轮到时仍为暂时离开，登记已自动移除。",
            temporaryAwayExpired.map(Registration::key)
        )
    }
    if (skipExpired.isNotEmpty()) {
        entries += event(
            PublicQueueEventType.TEMPORARY_AWAY_EXPIRED,
            "已达轮空上限，登记已移除",
            "${names(skipExpired)}已轮空 3 次，再次轮到时仍设为轮空一次，登记已自动移除。",
            skipExpired.map(Registration::key)
        )
    }
    skipCompleted.groupBy(Registration::temporaryAwaySkippedTurns)
        .toSortedMap()
        .forEach { (skippedTurns, registrations) ->
            entries += event(
                PublicQueueEventType.ABSENCE_CHANGED,
                "轮空一次，已轮空 $skippedTurns 次",
                "${names(registrations)}本次已轮空并移至队尾，累计已轮空 $skippedTurns 次；轮空一次随即自动解除。",
                registrations.map(Registration::key)
            )
        }
    if (deferredCompleted.isNotEmpty()) {
        entries += event(
            PublicQueueEventType.ABSENCE_CHANGED,
            "暂缓一次已完成",
            "${names(deferredCompleted)}的本次机会已跳过，暂缓已自动解除，等待顺序不变。",
            deferredCompleted.map(Registration::key)
        )
    }
    if (noShowRecordsCleared.isNotEmpty()) {
        entries += event(
            PublicQueueEventType.ABSENCE_CHANGED,
            "未到场记录已清除",
            "${names(noShowRecordsCleared)}正常完成本次游玩，未到场记录已清除。",
            noShowRecordsCleared.map(Registration::key)
        )
    }
    temporaryAwayAdvanced.groupBy(Registration::temporaryAwaySkippedTurns)
        .toSortedMap()
        .forEach { (skippedTurns, registrations) ->
            entries += event(
                PublicQueueEventType.ABSENCE_CHANGED,
                "暂时离开，已轮空 $skippedTurns 次",
                "${names(registrations)}本次已轮空并移至队尾，累计已轮空 $skippedTurns 次。",
                registrations.map(Registration::key)
            )
        }
    val clearedNoShowByKey = noShowRecordsCleared.associateBy(Registration::key)
    val beforeWithoutSplitOutcomes = before.removeAll(splitKeys)
    val remainingBefore = beforeWithoutSplitOutcomes.copy(
        playing = beforeWithoutSplitOutcomes.playing.map { registration ->
            clearedNoShowByKey[registration.key]?.let { cleared ->
                registration.copy(
                    noShowCount = cleared.noShowCount,
                    lastNoShowActionWasDefer = cleared.lastNoShowActionWasDefer
                )
            } ?: registration
        },
        waiting = beforeWithoutSplitOutcomes.waiting.map { registration ->
            clearedNoShowByKey[registration.key]?.let { cleared ->
                registration.copy(
                    noShowCount = cleared.noShowCount,
                    lastNoShowActionWasDefer = cleared.lastNoShowActionWasDefer
                )
            } ?: registration
        }
    )
    val remainingAfter = after.removeAll(splitKeys)
    val remainingEntry = createQueueAuditLog(
        category = category,
        machineLabel = machineLabel,
        before = remainingBefore,
        after = remainingAfter,
        titleOverride = entryTitle,
        publicEventTypeOverride = publicEventTypeOverride
            ?.takeUnless { it in noShowEventTypes || it == PublicQueueEventType.ONLINE_CHECK_IN_MISSED },
        affectedRegistrationKeysOverride = affectedRegistrationKeysOverride.filterNot {
            it in splitKeys
        },
        source = source,
        timestampMillis = timestampMillis,
        removedByPlayer = removedByPlayer,
        // The no-show registrations are left out of remainingBefore, but they held the place, and
        // so did one the system had brought over that the same no-show sent back (left out of the
        // caller's baseline): the caller's list names it (review 2026-12-21).
        playingBefore = if (noShowKeys.isNotEmpty()) playingBefore ?: before.playing else entryPlayingBefore,
        playingAfter = playingAfter,
        recordedRoundPlayers = recordedRoundPlayers,
        namedKeys = namedKeys,
        appliesToCurrentRound = appliesToCurrentRound
    )
    if (noShowKeys.isNotEmpty() && remainingEntry != null) {
        // A no-show is the operation itself, and what came of it in the playing position (the
        // next registrations entering it) is part of its entry, as the next round is of 结束本轮.
        // As an entry of its own the rest was titled 进入游玩位置, an operation nobody did, it was
        // the main entry with the no-show under it, and the operator's note went on it (review
        // 2026-12-21).
        val noShowEntry = entries.first()
        val merged = noShowEntry.copy(
            detail = noShowEntry.detail + remainingEntry.detail,
            affectedRegistrationKeys =
                (noShowEntry.affectedRegistrationKeys + remainingEntry.affectedRegistrationKeys).distinct(),
            notificationCategories = noShowEntry.notificationCategories + remainingEntry.notificationCategories
        )
        entries[0] = merged
        return linkOutcomeEntries(entries, merged)
    }
    remainingEntry?.let(entries::add)
    if (remainingEntry == null && noShowKeys.isEmpty() && entryTitle != null && entries.isNotEmpty()) {
        // Everything the operation changed was an outcome of the turns it reached (进入游玩位置
        // when every registration it reached was postponed): the operation still has its entry,
        // and the outcomes go under it, not the first outcome in its place (review 2026-12-21).
        val main = createAuditLogEntry(
            category = category,
            title = auditLogTitleWithoutMachine(entryTitle, machineLabel),
            // What became of the playing position, which the outcomes under it do not say.
            detail = run {
                val held = entryPlayingBefore ?: before.playing
                val holds = playingAfter ?: after.playing
                when {
                    holds.isEmpty() -> "没有登记进入游玩位置。"
                    holds.map(Registration::key) == held.map(Registration::key) ->
                        "游玩位置仍为${positionNames(holds)}。"
                    else -> "游玩位置由${positionNames(held)}变为${positionNames(holds)}。"
                }
            },
            source = source,
            timestampMillis = timestampMillis,
            publicEventType = PublicQueueEventType.OTHER,
            notificationCategories = emptySet(),
            affectedRegistrationKeys = emptyList()
        )
        return linkOutcomeEntries(listOf(main) + entries, main)
    }
    // The outcomes go under the entry of what was done (plan 二.4): the remaining change, or
    // else the no-show, which is always the first.
    return linkOutcomeEntries(entries, remainingEntry ?: entries.firstOrNull())
}

/** Marks every entry but [main] as an outcome of it. */
internal fun linkOutcomeEntries(entries: List<AuditLogEntry>, main: AuditLogEntry?): List<AuditLogEntry> {
    if (main == null || entries.size < 2) return entries
    return entries.map { entry -> if (entry.id == main.id) entry else entry.copy(parentId = main.id) }
}

internal fun notificationCategoryForEventType(
    eventType: PublicQueueEventType
): PublicQueueNotificationCategory = when (eventType) {
    PublicQueueEventType.PLAYING_CHANGED -> PublicQueueNotificationCategory.PLAYING_POSITION
    PublicQueueEventType.ONLINE_REGISTRATION_ADDED,
    PublicQueueEventType.ONLINE_CHECK_IN_COMPLETED,
    PublicQueueEventType.ONLINE_CHECK_IN_TIMED_OUT,
    PublicQueueEventType.ONLINE_CHECK_IN_MISSED -> PublicQueueNotificationCategory.ONLINE_CHECK_IN
    PublicQueueEventType.NO_SHOW_DEFERRED,
    PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
    PublicQueueEventType.NO_SHOW_REMOVED,
    PublicQueueEventType.TEMPORARY_AWAY_EXPIRED,
    PublicQueueEventType.ABSENCE_CHANGED -> PublicQueueNotificationCategory.ABSENCE
    PublicQueueEventType.MACHINE_STOPPED,
    PublicQueueEventType.MACHINE_RESTORED,
    PublicQueueEventType.REGISTRATION_OPENED,
    PublicQueueEventType.REGISTRATION_CLOSED -> PublicQueueNotificationCategory.MACHINE_STATUS
    else -> PublicQueueNotificationCategory.QUEUE_CHANGES
}

fun createPlayerProfileAuditLog(
    before: PlayerProfile?,
    after: PlayerProfile,
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis()
): AuditLogEntry {
    if (before == null) {
        return createAuditLogEntry(
            category = AuditLogCategory.PLAYER_PROFILE,
            title = "玩家资料已创建",
            detail = "已创建“${after.nickname}”，默认游玩偏好为“${profilePreferenceAuditLabel(after.defaultPreference)}”。",
            source = source,
            timestampMillis = timestampMillis
        )
    }
    val details = buildList {
        if (before.nickname != after.nickname) add("昵称由“${before.nickname}”改为“${after.nickname}”")
        if (before.gender != after.gender) add("性别设置已修改")
        if (before.defaultPreference != after.defaultPreference) {
            add("默认游玩偏好改为${profilePreferenceAuditLabel(after.defaultPreference)}")
        }
        if (before.qqNumber != after.qqNumber) {
            add("QQ 号已更新")
        }
        // Named as on the profile page, so a save of these alone says what changed (review 2026-12-16).
        if (before.qqVisibility != after.qqVisibility) add("QQ 显示范围已修改")
        if (before.notificationPreferences != after.notificationPreferences) add("排队通知设置已修改")
    }
    return createAuditLogEntry(
        category = AuditLogCategory.PLAYER_PROFILE,
        title = "玩家资料已修改",
        detail = if (details.isEmpty()) "“${after.nickname}”的资料已保存。" else details.joinToString("；") + "。",
        source = source,
        timestampMillis = timestampMillis
    )
}

fun createPlayerProfileDeletionAuditLog(
    profile: PlayerProfile,
    source: AuditLogSource = AuditLogSource.MANAGEMENT_APP,
    timestampMillis: Long = System.currentTimeMillis()
): AuditLogEntry = createAuditLogEntry(
    category = AuditLogCategory.PLAYER_PROFILE,
    title = "玩家资料已删除",
    detail = "已删除玩家资料“${profile.nickname}”（玩家编号 ${profile.publicPlayerId ?: "未分配"}）。",
    source = source,
    timestampMillis = timestampMillis
)

fun createMachineTransferAuditLog(
    category: AuditLogCategory,
    sourceMachineLabel: String,
    destinationMachineLabel: String,
    registrations: List<Registration>,
    releasedPartnerRegistrations: List<Registration> = emptyList(),
    destinationMachineCapacity: Int = DEFAULT_MACHINE_CAPACITY,
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis(),
    /** The registration whose own player asked for the transfer; that player is not told of it. */
    actorKey: Int? = null,
    /**
     * [registrations] as they are at the destination: a member of a fixed pair moved alone keeps
     * only its own skipped turns, and one moved outside the pair of machines is no longer arranged
     * between them (review 2026-12-21). Null: as they were.
     */
    arrivedRegistrations: List<Registration>? = null
): AuditLogEntry? {
    if (registrations.isEmpty()) return null
    val arrivedByKey = arrivedRegistrations.orEmpty().associateBy(Registration::key)
    val affectedRegistrationKeys = (registrations + releasedPartnerRegistrations)
        .map { it.key }
        .distinct()
    val details = buildList {
        add(
            "已将${quotedNames(registrations)}从 $sourceMachineLabel 转至 $destinationMachineLabel 的队尾"
        )
        if (registrations.any { it.absenceStatus == QueueAbsenceStatus.DEFER_ONE_ROUND }) {
            if (releasedPartnerRegistrations.any {
                    it.absenceStatus == QueueAbsenceStatus.DEFER_ONE_ROUND
                }) {
                add("转入的登记不再暂缓，留在原机台的登记仍将暂缓一次")
            } else {
                add("转入后不再暂缓")
            }
        }
        registrations.filter {
            it.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY
        }.groupBy { registration ->
            val arrived = arrivedByKey[registration.key] ?: registration
            arrived.temporaryAwaySkippedTurns.takeIf { it != registration.temporaryAwaySkippedTurns }
        }.forEach { (changedTurns, away) ->
            when {
                changedTurns == null -> away.maxOf(Registration::temporaryAwaySkippedTurns).let { skippedTurns ->
                    add(if (skippedTurns > 0) "暂时离开状态和已轮空 $skippedTurns 次已保留" else "暂时离开状态已保留")
                }
                // The count a fixed pair shared stays with the pair; the registration keeps its own.
                changedTurns > 0 -> add("${quotedNames(away)}的暂时离开状态已保留，已轮空 $changedTurns 次")
                else -> add("${quotedNames(away)}的暂时离开状态已保留，尚未轮空")
            }
        }
        if (registrations.any { it.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN }) {
            // Arriving at the tail already does what 轮空一次 would.
            if (releasedPartnerRegistrations.any {
                    it.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN
                }) {
                add("转入的登记已在队尾，不再轮空，留在原机台的登记仍将轮空一次")
            } else {
                add("转入后已在队尾，不再轮空")
            }
        }
        if (releasedPartnerRegistrations.isNotEmpty()) {
            // Who stays behind is named (review 2026-12-21).
            val pairs = registrations.mapNotNull { moved ->
                releasedPartnerRegistrations.firstOrNull {
                    it.fixedPartnerKey == moved.key || moved.fixedPartnerKey == it.key
                }?.let { stayed -> "“${moved.displayId}”与“${stayed.displayId}”" }
            }
            // At a machine for one player the moved one plays alone (said below with that
            // machine); only who stays behind is open to others (review 2026-12-21).
            val movedOpenToJoin = registrations.filter { moved ->
                releasedPartnerRegistrations.any { it.fixedPartnerKey == moved.key || moved.fixedPartnerKey == it.key }
            }.all { moved ->
                (arrivedByKey[moved.key]?.preference ?: moved.preference) == PlayPreference.OPEN_TO_JOIN ||
                    (arrivedByKey[moved.key] == null && destinationMachineCapacity != 1)
            }
            add(
                when {
                    !movedOpenToJoin ->
                        "${pairs.joinToString("、")}的固定组合已解除，" +
                            "${quotedNames(releasedPartnerRegistrations)}的本次游玩偏好已改为“允许他人加入”"
                    pairs.size == 1 ->
                        "${pairs.single()}的固定组合已解除，两份登记的本次游玩偏好均已改为“允许他人加入”"
                    else ->
                        "${pairs.joinToString("、")}的固定组合已解除，这些登记的本次游玩偏好均已改为“允许他人加入”"
                }
            )
        }
        // The arrangement between the two machines of a pair ends outside the pair.
        registrations.filter { moved ->
            moved.alsoQueuesAtPairedMachine && arrivedByKey[moved.key]?.alsoQueuesAtPairedMachine == false
        }.takeIf { it.isNotEmpty() }?.let { ended ->
            add("${quotedNames(ended)}不再由系统在两台机台之间安排")
        }
        if (destinationMachineCapacity == 1) {
            val preferenceChangedRegistrations = registrations.filter {
                it.preference != PlayPreference.SOLO
            }
            val unchangedSoloRegistrations = registrations.filter {
                it.preference == PlayPreference.SOLO
            }
            add("$destinationMachineLabel 仅能容纳一人游玩")
            if (preferenceChangedRegistrations.isNotEmpty()) {
                add("${quotedNames(preferenceChangedRegistrations)}的本次游玩偏好已改为“单人游玩”")
            }
            if (unchangedSoloRegistrations.isNotEmpty()) {
                add("${quotedNames(unchangedSoloRegistrations)}继续使用“单人游玩”")
            }
            add("玩家资料中的默认游玩偏好不会改变")
            add(
                if (registrations.size > 1) {
                    "之后转回支持共同游玩的机台时，这些登记仍会保持“单人游玩”"
                } else {
                    "之后转回支持共同游玩的机台时，这份登记仍会保持“单人游玩”"
                }
            )
        }
    }
    return createAuditLogEntry(
        category = category,
        title = "登记已转至 $destinationMachineLabel",
        detail = details.joinToString(separator = "；", postfix = "。"),
        source = source,
        timestampMillis = timestampMillis,
        publicEventType = PublicQueueEventType.REGISTRATION_UPDATED,
        affectedRegistrationKeys = affectedRegistrationKeys
    ).copy(
        playerNotices = transferNotices(
            sourceMachineLabel = sourceMachineLabel,
            destinationMachineLabel = destinationMachineLabel,
            registrations = registrations,
            releasedPartnerRegistrations = releasedPartnerRegistrations,
            destinationMachineCapacity = destinationMachineCapacity,
            source = source,
            actorKey = actorKey
        )
    )
}

/**
 * A registration that queues at both machines of a pair was reached first on the other machine
 * and moved there to play.
 */
fun createPairedPlaceArrivalAuditLog(
    category: AuditLogCategory,
    sourceMachineLabel: String,
    destinationMachineLabel: String,
    registrations: List<Registration>,
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis(),
    /** Everybody in the playing position they arrived in. */
    playing: List<Registration> = registrations
): AuditLogEntry? {
    if (registrations.isEmpty()) return null
    return createAuditLogEntry(
        category = category,
        title = "登记已自动转至 $destinationMachineLabel",
        detail = "${quotedNames(registrations)}已从 $sourceMachineLabel 自动转至 $destinationMachineLabel，" +
            "并进入游玩位置。",
        source = source,
        timestampMillis = timestampMillis,
        publicEventType = PublicQueueEventType.REGISTRATION_UPDATED,
        // The player is told when either kind of notice is wanted: the registration was moved,
        // and it is now in a playing position.
        notificationCategories = setOf(
            PublicQueueNotificationCategory.QUEUE_CHANGES,
            PublicQueueNotificationCategory.PLAYING_POSITION
        ),
        affectedRegistrationKeys = registrations.map { it.key }
    ).copy(
        playerNotices = pairedArrivalNotices(
            destinationMachineId = category.name.removePrefix("MACHINE_"),
            destinationMachineLabel = destinationMachineLabel,
            registrations = registrations,
            playing = playing
        )
    )
}

/**
 * The queue to compare a machine's new queue against when writing logs. A registration that
 * moved between the two machines of a pair is neither an exit nor a new registration: it is
 * treated as if it had already been waiting on the machine it moved to.
 */
internal fun pairedAuditBaseline(
    machineName: String,
    beforeQueues: Map<String, MachineQueue>,
    afterQueues: Map<String, MachineQueue>
): MachineQueue {
    val beforeQueue = beforeQueues[machineName] ?: return MachineQueue()
    val afterQueue = afterQueues[machineName] ?: return beforeQueue
    val beforeElsewhere = beforeQueues.filterKeys { it != machineName }.values
        .flatMap { it.allRegistrations }
        .associateBy { it.key }
    val afterKeysElsewhere = afterQueues.filterKeys { it != machineName }.values
        .flatMapTo(mutableSetOf()) { queue -> queue.allRegistrations.map { it.key } }
    val ownBeforeKeys = beforeQueue.allRegistrations.mapTo(mutableSetOf()) { it.key }
    val departedKeys = ownBeforeKeys.filterTo(mutableSetOf()) { it in afterKeysElsewhere }
    // A registration that comes back from the playing position of the other machine was
    // sent back after not showing up there. That has a log entry of its own, so here it
    // counts as already waiting where it now stands.
    val playingElsewhereBefore = beforeQueues.filterKeys { it != machineName }.values
        .flatMapTo(mutableSetOf()) { queue -> queue.playing.map { it.key } }
    val returned = afterQueue.waiting
        .filter { it.key !in ownBeforeKeys && it.key in playingElsewhereBefore }
    val returnedKeys = returned.mapTo(mutableSetOf()) { it.key }
    val arrived = afterQueue.allRegistrations
        .filter { it.key !in ownBeforeKeys && it.key !in returnedKeys }
        .mapNotNull { beforeElsewhere[it.key] }
    if (departedKeys.isEmpty() && arrived.isEmpty() && returned.isEmpty()) return beforeQueue
    val withoutDeparted = beforeQueue.removeAll(departedKeys)
    val waiting = (withoutDeparted.waiting + arrived).toMutableList()
    returned.forEach { registration ->
        waiting.add(
            afterQueue.waiting.indexOf(registration).coerceIn(0, waiting.size),
            registration
        )
    }
    return withoutDeparted.copy(waiting = waiting)
}

/**
 * Tells the player of a registration that a preview at the other machine of its pair has been
 * shown for a while, and from when on the registration may be arranged there.
 */
fun createPairedArrangementNoticeAuditLog(
    category: AuditLogCategory,
    homeMachineLabel: String,
    pairedMachineLabel: String,
    registration: Registration,
    earliestArrangementClockTime: String,
    timestampMillis: Long = System.currentTimeMillis()
): AuditLogEntry = createAuditLogEntry(
    category = category,
    title = "登记可能自动转至 $pairedMachineLabel",
    detail = "$pairedMachineLabel 能够更早安排${quotedNames(listOf(registration))}游玩，" +
        "其等待顺序中已显示预览。最早 $earliestArrangementClockTime 之后，这份登记可能从 " +
        "$homeMachineLabel 自动转至 ${pairedMachineLabel}，请合理安排时间。" +
        "可以在“更改游玩偏好”中取消。",
    source = AuditLogSource.SYSTEM_AUTOMATIC,
    timestampMillis = timestampMillis,
    publicEventType = PublicQueueEventType.REGISTRATION_UPDATED,
    affectedRegistrationKeys = listOf(registration.key)
).copy(
    playerNotices = listOf(
        pairedArrangementNotice(registration, pairedMachineLabel, earliestArrangementClockTime)
    )
)

/**
 * Records that registrations the system had arranged to another machine did not show up there
 * and went back to the machine they came from.
 */
fun createPairedArrivalReturnedAuditLog(
    category: AuditLogCategory,
    originMachineLabel: String,
    arrangedMachineLabel: String,
    registrations: List<Registration>,
    source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL,
    timestampMillis: Long = System.currentTimeMillis()
): AuditLogEntry? {
    if (registrations.isEmpty()) return null
    return createAuditLogEntry(
        category = category,
        title = "登记已回到 $originMachineLabel",
        detail = pairedArrivalReturnedDetail(
            names = quotedNames(registrations),
            originMachineLabel = originMachineLabel,
            arrangedMachineLabel = arrangedMachineLabel
        ),
        source = source,
        timestampMillis = timestampMillis,
        publicEventType = PublicQueueEventType.REGISTRATION_UPDATED,
        notificationCategories = setOf(
            PublicQueueNotificationCategory.QUEUE_CHANGES,
            PublicQueueNotificationCategory.ABSENCE
        ),
        affectedRegistrationKeys = registrations.map { it.key }
    ).copy(playerNotices = pairedReturnNotices(originMachineLabel, arrangedMachineLabel, registrations))
}

internal fun pairedArrivalReturnedDetail(
    names: String,
    originMachineLabel: String,
    arrangedMachineLabel: String
): String = "${names}自动转至 $arrangedMachineLabel 后未到场，已回到 $originMachineLabel " +
    "原来的等待顺序，未到场记录未增加。系统在 $originMachineLabel 和 $arrangedMachineLabel " +
    "之间的安排已取消，可以在“更改游玩偏好”中重新开启。"

private fun quotedNames(registrations: List<Registration>): String =
    registrations.joinToString("、") { "“${it.displayId}”" }.ifEmpty { "空" }

private fun positionNames(registrations: List<Registration>): String =
    if (registrations.isEmpty()) "空" else quotedNames(registrations)

private fun queuePreferenceLabel(registration: Registration): String =
    if (registration.fixedPartnerKey != null) {
        "与朋友共同游玩"
    } else {
        when (registration.preference) {
            PlayPreference.SOLO -> "单人游玩"
            PlayPreference.OPEN_TO_JOIN -> "允许他人加入"
        }
    }

private fun profilePreferenceAuditLabel(preference: ProfilePlayPreference): String = when (preference) {
    ProfilePlayPreference.SOLO -> "单人游玩"
    ProfilePlayPreference.OPEN_TO_JOIN -> "允许他人加入"
    ProfilePlayPreference.ASK_EVERY_TIME -> "每次询问"
}

/**
 * What the log entry and the banner “上次队列已恢复” say: the machines that had registrations,
 * by name and count. A machine without any is left out (“……的 0 份登记”).
 */
internal fun restoredQueueSummary(machineRegistrationCounts: List<Pair<String, Int>>): String {
    val restored = machineRegistrationCounts.filter { (_, count) -> count > 0 }
    if (restored.isEmpty()) return "当前没有登记。"
    return restored.joinToString(separator = "，", prefix = "已恢复 ", postfix = "。") { (machineName, count) ->
        "$machineName 的 $count 份登记"
    }
}
