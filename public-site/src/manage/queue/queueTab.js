// The helpers of 排队登记 (the top-level management* functions of ManagementQueueTab.kt, the
// prefix dropped, parameters in the Kotlin order), shared by the tab, its sheets and its pages.
// Data are the objects of parseOverview (model.js). Overloads: the one taking the overview first
// keeps the plain name, the other ends in Of. Kotlin pairs are arrays, data classes plain objects.
// Also here, because the tab's helpers need them: the sentences of PairedMachineQueueNotices.kt
// about an announced move between the two machines of a pair.
import { clock } from '../format.js'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { fixedPartner } from './queueSheets.js'
import { formatWaitAmount } from './queueTexts.js'
import { settingsAccess } from '../settings/settingsTab.js'

/** MANAGEMENT_QUEUE_NO_EDIT_REASON: why every queue operation is grey without the right to change the queue. */
export { QUEUE_NO_EDIT_REASON }

/**
 * Where a closed 登记排队 can be opened again: 设置 only offers the switch when the terminal has
 * been taken over and the token may control registration (settingsAccess).
 */
export function registrationReopenPlace(overview) {
  return settingsAccess(overview).can(overview.capabilities.registrationControl)
    ? '可在现场终端或管理端的“设置”中开启。'
    : '请在现场终端开启。'
}

/** Why 创建登记 is grey, or an empty string. */
export function createRegistrationReason(overview) {
  if (!overview.capabilities.queueEditAll) return QUEUE_NO_EDIT_REASON
  if (!overview.registrationOpen) return `登记排队已关闭。${registrationReopenPlace(overview)}`
  if (!overview.machines.some((machine) => machine.operational)) return '当前没有正常使用的机台。'
  return ''
}

// --- names of positions ------------------------------------------------------------------------

/** 游玩位置 A, or 位置 A2 for the waiting position numbered [index] (from 1). */
export function positionNameOf(machine, index) {
  return index === null || index === undefined ? `游玩位置 ${machine.id}` : `位置 ${machine.id}${index}`
}

/**
 * [machine]'s own waiting position [index] named as the terminal's home screen numbers it, the
 * previews of the other machine of a pair counted (位置 B4 where the machine's own order has it third).
 */
export function positionName(overview, machine, index) {
  if (index === null || index === undefined) return positionNameOf(machine, null)
  const number = shownPositions(overview, machine).find((position) => position.ownIndex === index)?.number ?? index
  return positionNameOf(machine, number)
}

/** Where [registration] stands, named as the terminal's home screen names it (its shownPositionNames). */
export function registrationPositionName(overview, machine, registration) {
  const id = registration.registrationId
  if (machine.playing.some((item) => item.registrationId === id)) return positionNameOf(machine, null)
  const number = shownPositions(overview, machine)
    .find((position) => position.registrations.some((item) => item.registrationId === id))?.number ??
    machine.waitingPositions.find((position) => position.registrations.some((item) => item.registrationId === id))?.index ??
    null
  return positionNameOf(machine, number)
}

// --- the small line of a tile and the tags of a menu -------------------------------------------

/**
 * The small line of a tile, in the player app's order (QueueSnapshot.registrationLabel); [names]
 * the nicknames of the venue's registrations by id (registrationNames), for 将越过“…”;
 * [arrangement] 可能转至 B3, which stands in place of the rest (arrangementNotice).
 */
export function tileLine(registration, names, arrangement = null) {
  if (registration.pendingCheckIn) return '线上登记·待签到'
  if (registration.temporarilyAway) return '暂时离开'
  if (registration.skipsOneTurn) return '将轮空一次'
  if (registration.deferredOnce) return '将暂缓一次'
  if (arrangement !== null && arrangement !== undefined) return arrangement
  return passingTileText(registration, names) ?? plainTileLine(registration)
}

/**
 * The tags of a registration's menu after its kind and QQ: its state as its tile says it, and who
 * it plays with ([partnerTag], see partnerTag), which takes the place of the play preference or
 * 固定组合 as on the terminal; a state such as 将暂缓一次 keeps its own tag before it.
 */
export function menuTags(registration, names, arrangement, partnerTag) {
  // The menu says what the last no-show did, as the terminal's menu does (2026-12-21).
  const tile = tileLine(registration, names, arrangement)
  const state = tile === plainTileLine(registration) && registration.noShowCount > 0 ? noShowResultLabel(registration) : tile
  if (partnerTag === null || partnerTag === undefined) return [state]
  const plain = registration.noShowCount === 0 && state === plainTileLine(registration)
  return plain ? [partnerTag] : [state, partnerTag]
}

/**
 * Who [registration] plays with, as the terminal's registration menu tags it: its fixed partner,
 * the registration playing beside it, the one sharing its waiting position, or the one expected
 * to play with it (共同游玩预览). As the terminal (registrationPlayArrangement), the waiting
 * position is the machine's own. Null without one.
 */
export function partnerTag(overview, machine, registration) {
  const id = registration.registrationId
  const everyone = [...machine.playing, ...machine.waiting]
  const partner = fixedPartner(registration, everyone)
  if (partner) return `与“${partner.displayId}”共同游玩`
  if (registration.position === 'PLAYING') {
    const other = machine.playing.find((item) => item.registrationId !== id)
    return other ? `正在与“${other.displayId}”共同游玩` : null
  }
  const position = machine.waitingPositions.find((candidate) => candidate.registrations.some((item) => item.registrationId === id))
  if (!position) return null
  const sharing = position.registrations.find((item) => item.registrationId !== id)
  if (sharing) return `将与“${sharing.displayId}”共同游玩`
  // The registration expected to play with it may be playing now (it plays again after its round).
  const previewId = commonPlayPreviewId(position.commonPlayPreview)
  const preview = previewId ? everyone.find((item) => item.registrationId === previewId) : null
  return preview ? `预计与“${preview.displayId}”共同游玩` : null
}

/** 未到场 N 次，上次为暂缓一次 (or 移至队尾), as the terminal's registration menu says it. */
export function noShowResultLabel(registration) {
  return `未到场 ${registration.noShowCount} 次，上次为${registration.lastNoShowActionWasDefer ? '暂缓一次' : '移至队尾'}`
}

/** The rest of the order: an earlier no-show, then 固定组合, then the play preference. */
function plainTileLine(registration) {
  if (registration.noShowCount > 0) return `未到场 ${registration.noShowCount} 次`
  if (registration.fixedPair) return '固定组合'
  return preferenceLabel(registration.preference)
}

/**
 * 将越过“小王”, or 将越过“小王”等 2 份登记, for a waiting registration that will pass others (the
 * player app's registrationPassingText and SoloPassCopy.tileText); null otherwise.
 */
export function passingTileText(registration, names) {
  if (!registration.passingOver.length || registration.position === 'PLAYING') return null
  const first = names[registration.passingOver[0]]
  if (!first) return null
  const count = registration.passingOver.length
  return count > 1 ? `将越过“${first}”等 ${count} 份登记` : `将越过“${first}”`
}

/** The nicknames of every registration of the venue: an object, registration id → nickname. */
export function registrationNames(overview) {
  const names = {}
  overview.machines.forEach((machine) => {
    ;[...machine.playing, ...machine.waiting].forEach((registration) => { names[registration.registrationId] = registration.displayId })
  })
  return names
}

/**
 * What letting others pass means for [registrationId] now, from the passes the server's queue
 * shows (the player app's SoloPassCopy.statesByRegistrationId), as a SoloPassingState:
 * { kind: 'playing', front, passer } who passes it in the playing position, { kind: 'scheduled',
 * front, passer } who will pass it, or { kind: 'enabled' } only that it is turned on.
 */
export function passingState(overview, registrationId) {
  let playing = null
  let scheduled = null
  overview.machines.forEach((machine) => {
    const groups = [[true, machine.playing], ...machine.waitingPositions.map((position) => [false, position.registrations])]
    groups.forEach(([isPlaying, registrations]) => {
      registrations.forEach((registration) => {
        const front = registrations.find((item) => item !== registration)
        if (!front) return
        if (registration.passingOver.includes(registrationId)) {
          if (isPlaying && playing === null) {
            playing = { kind: 'playing', front: front.displayId, passer: registration.displayId }
          } else if (!isPlaying && scheduled === null) {
            scheduled = { kind: 'scheduled', front: front.displayId, passer: registration.displayId }
          }
        }
      })
    })
  })
  return playing ?? scheduled ?? { kind: 'enabled' }
}

/** Whether the registration is postponed in one of the three ways. */
export function postponed(registration) {
  return registration.temporarilyAway || registration.skipsOneTurn || registration.deferredOnce
}

// --- the terminal's rules for who plays next, as far as the overview tells them ----------------

/** Whether [registration] can enter a playing position now (the terminal's canEnterPlayingPosition). */
export function canEnterPlaying(registration) {
  return !registration.pendingCheckIn && !postponed(registration)
}

/**
 * Who enters the playing position of [machine] next, in waiting order; empty when nobody can.
 * The terminal's own group where the server forwards it (registration.nextGroup), less the
 * pending online registrations it also marks, which cannot enter. From a server that does not
 * forward it: the first waiting position whose registrations can all enter (the terminal's
 * firstAvailableWaitingPositionIndex).
 */
export function nextWaitingGroup(machine) {
  const waiting = machine.waiting
  if (waiting.some((registration) => registration.nextGroup !== null && registration.nextGroup !== undefined)) {
    return waiting.filter((registration) => registration.nextGroup === true && canEnterPlaying(registration))
  }
  const position = machine.waitingPositions.find((candidate) =>
    candidate.registrations.length > 0 && candidate.registrations.every(canEnterPlaying))
  return position ? position.registrations : []
}

/**
 * Whether [registration] of [machine] may be recorded as absent (the terminal's canMarkNoShow):
 * it can enter a playing position, and it plays now or is in the group that enters next.
 */
export function canMarkNoShow(machine, registration) {
  if (!canEnterPlaying(registration)) return false
  if (machine.playing.some((item) => item.registrationId === registration.registrationId)) return true
  return nextWaitingGroup(machine).some((item) => item.registrationId === registration.registrationId)
}

/**
 * Why the 未到场 button on removing [registrations] of [machine] cannot be used, or empty when it
 * can (the terminal's noShowUnavailableReason): the machine is stopped, a registration is
 * postponed or still to check in, or it is not their turn yet.
 */
export function removalNoShowReason(machine, registrations) {
  if (!machine.operational) return QUEUE_MACHINE_STOPPED_REASON
  const own = noShowUnavailableReason(registrations)
  if (own) return own
  if (registrations.length && registrations.every((registration) => canMarkNoShow(machine, registration))) return ''
  return registrations.length > 1
    ? '现在还未轮到这个位置中的玩家游玩，不能记录为未到场。'
    : '现在还未轮到这名玩家游玩，不能记录为未到场。'
}

/**
 * Why [registrations] cannot be recorded as absent because of their own state, in the
 * terminal's words (unavailableNoShowExplanation); empty when nothing stands in the way.
 */
export function noShowUnavailableReason(registrations) {
  const subject = registrations.length > 1 ? '这组登记' : '这份登记'
  const away = registrations.some((registration) => registration.temporarilyAway)
  const deferred = registrations.some((registration) => registration.deferredOnce)
  const skips = registrations.some((registration) => registration.skipsOneTurn)
  if (registrations.some((registration) => registration.pendingCheckIn)) {
    return `${registrations.length > 1 ? subject : '这份线上登记'}尚未完成现场签到，不会进入游玩位置，不能记录为未到场。`
  }
  if ([away, deferred, skips].filter(Boolean).length > 1) {
    return '这组登记中有暂缓一次、轮空一次或暂时离开的登记，本次不会进入游玩位置，不能记录为未到场。'
  }
  if (away) return `${subject}处于暂时离开状态，本次不会进入游玩位置，不能记录为未到场。`
  if (skips) return `${subject}将轮空一次，本次会移至队尾，不能记录为未到场。`
  if (deferred) return `${subject}将暂缓一次，本次机会会被跳过，不能记录为未到场。`
  return ''
}

/**
 * Whether 推进至此位置 is offered for the waiting position [index] of [machine] holding
 * [registrations] (the terminal's canAdvanceToPlaying): a machine for two whose round has gone
 * past 20 minutes, a position after the first that is not the group entering next, and whose
 * registrations can all enter.
 */
export function canAdvanceTo(machine, index, registrations, nowMillis) {
  if (index === null || index === undefined || !registrations.length || machine.capacity !== 2) return false
  const played = playedMinutes(machine, nowMillis)
  if (played === null) return false
  const next = new Set(nextWaitingGroup(machine).map((registration) => registration.registrationId))
  const ids = new Set(registrations.map((registration) => registration.registrationId))
  const sameAsNext = ids.size === next.size && [...ids].every((id) => next.has(id))
  return played > 20 &&
    machine.waitingPositions[0]?.index !== index &&
    !sameAsNext &&
    registrations.every(canEnterPlaying)
}

function sameIds(first, second) {
  return first.length === second.length && first.every((id, index) => id === second[index])
}

/**
 * The position of [machine] that still holds exactly [pinned] (ids), in that order: the playing
 * position ([playing]) while its registrations are those, or the waiting position that holds
 * them (wherever it now stands), as { index, registrations }. Null when none does: the sheet must
 * not act on whoever is there now.
 */
export function pinnedPosition(machine, playing, pinned) {
  if (playing) {
    return sameIds(machine.playing.map((registration) => registration.registrationId), pinned)
      ? { index: null, registrations: machine.playing }
      : null
  }
  if (!pinned.length) return null
  const position = machine.waitingPositions.find((candidate) =>
    sameIds(candidate.registrations.map((registration) => registration.registrationId), pinned))
  return position ? { index: position.index, registrations: position.registrations } : null
}

/**
 * What a round sheet was opened on: who plays and who enters next, { playing, entering } (ids).
 * 结束本轮 and 进入游玩位置 act only while both are as they were (the terminal's
 * RoundPlan.applyTo refuses an older plan); compare with sameRoundPin.
 */
export function roundPin(machine) {
  return {
    playing: machine.playing.map((registration) => registration.registrationId),
    entering: nextWaitingGroup(machine).map((registration) => registration.registrationId)
  }
}

/** Whether two round pins are equal (the Kotlin data class's equality). */
export function sameRoundPin(first, second) {
  return Boolean(first && second) && sameIds(first.playing, second.playing) && sameIds(first.entering, second.entering)
}

/** The tile's background and the colour of its small line, [background, colour]: teal online, orange postponed. */
export function tileColors(registration) {
  if (registration.pendingCheckIn) return ['var(--onlineBg)', 'var(--online)']
  if (postponed(registration)) return ['var(--absenceBg)', 'var(--absence)']
  // An earlier no-show: the player app's warning tone, red small line on the plain tile.
  if (registration.noShowCount > 0) return ['rgba(255,255,255,.88)', 'var(--noshow)']
  return ['rgba(255,255,255,.88)', 'var(--text2)']
}

export function preferenceLabel(preference) {
  if (preference === 'SOLO') return '单人游玩'
  if (preference === 'ASK_EVERY_TIME') return '每次询问'
  return '允许他人加入'
}

/**
 * The terminal's playing time: 刚刚开始 (also while the start is not known), or 已游玩 N 分钟;
 * null while nobody plays or the machine is stopped.
 */
export function playingTime(machine, nowMillis) {
  if (!machine.playing.length || !machine.operational) return null
  const minutes = playedMinutes(machine, nowMillis)
  return minutes === null || minutes === 0 ? '刚刚开始' : `已游玩 ${minutes} 分钟`
}

/** Whole minutes of the current round, or null without a round or a known start. */
export function playedMinutes(machine, nowMillis) {
  if (!machine.playing.length) return null
  const started = machine.playingStartedAtMillis
  if (started === null || started === undefined) return null
  return Math.max(0, Math.trunc((nowMillis - started) / 60000))
}

/** N 个等待位置·M 份登记, 当前空闲, with （已停止使用） on a stopped machine. */
export function machineSummary(machine) {
  const summary = `${machine.waitingPositions.filter((position) => position.registrations.length).length} 个等待位置·${machine.registrationCount} 份登记`
  if (!machine.operational) return `${summary}（已停止使用）`
  return machine.registrationCount > 0 ? summary : '当前空闲'
}

/** The short wait under a position's name: 约 9 分钟, 最快约 9 分钟, 很快可以游玩. */
export function positionShortWait(machine, registrations, estimatedWaitMinutes, estimatedWaitUncertain) {
  if (!machine.operational) return null
  if (registrations.some((registration) => registration.temporarilyAway)) return null
  if (estimatedWaitMinutes === null || estimatedWaitMinutes === undefined) return null
  if (estimatedWaitMinutes <= 0 && estimatedWaitUncertain) return '可能很快可以游玩'
  if (estimatedWaitMinutes <= 0) return '很快可以游玩'
  return formatWaitAmount(estimatedWaitMinutes, estimatedWaitUncertain)
}

/**
 * [wait] as the narrow label column of a position (PositionRow) shows it: broken between words,
 * never inside one. A wait in hours and minutes takes two lines (约 1 小时 / 20 分钟), as does
 * 可能很快可以游玩 (可能很快 / 可以游玩); a number keeps to its unit (a no-break space).
 */
export function labelColumnWait(wait) {
  return wait.replace(/(\d+ 小时) (\d+ 分钟)/g, '$1\n$2')
    .replace('可能很快可以游玩', '可能很快\n可以游玩')
    .replace(/(\d+) (小时|分钟)/g, '$1 $2')
}

export function stopReasonLabel(reason, detail) {
  switch (reason ? reason.toUpperCase() : null) {
    case null: return '原因未记录'
    case 'NOT_POWERED_ON': return '机台未开机'
    case 'NETWORK_DISCONNECTED': return '机台断网'
    case 'MAINTENANCE': return '机台维护'
    case 'OTHER': return detail?.trim() || '其他原因'
    default: return '原因未记录'
  }
}

/** “小林”, or “Rin”和“Mika”. */
export function quotedNames(registrations) {
  return registrations.map((registration) => `“${registration.displayId}”`).join('和')
}

/** At most [limit] characters counted as code points, as the terminal counts them. */
export function limitCodePoints(value, limit) {
  const characters = [...value]
  return characters.length <= limit ? value : characters.slice(0, limit).join('')
}

// --- the two machines of a pair, as the terminal's home screen shows them ----------------------

/*
 * The pair's waiting order (paired_waiting_positions) and a registration's announced move
 * (paired_arrangement_announced, paired_arrangement_not_before), as the overview forwards them
 * from the terminal's upload. A machine without the pair's order shows its own order.
 */
export function pairedWaitingPositions(machine) {
  return machine.pairedWaitingPositions
}

export function arrangementAnnounced(registration) {
  return registration.pairedArrangementAnnounced
}

export function arrangementNotBefore(registration) {
  return registration.pairedArrangementNotBeforeMillis
}

/**
 * The registration_id of a position's common_play_preview: the overview sends an object,
 * {registration_id, display_id} (also accepted as its JSON text); an id alone is taken as it is.
 */
export function commonPlayPreviewId(value) {
  if (value === null || value === undefined) return null
  if (typeof value === 'object') {
    const id = value.registration_id
    return id === null || id === undefined || String(id) === '' ? null : String(id)
  }
  const text = String(value).trim()
  if (!text) return null
  if (!text.startsWith('{')) return text
  try {
    const id = JSON.parse(text)?.registration_id
    return id === null || id === undefined || String(id) === '' ? null : String(id)
  } catch {
    return null
  }
}

/** [machine]'s waiting order as the terminal's home screen shows it (see shownPositionsOf). */
export function shownPositions(overview, machine) {
  const partner = machine.pairedMachineId ? overview.machines.find((item) => item.id === machine.pairedMachineId) || null : null
  return shownPositionsOf(machine, partner, pairedWaitingPositions(machine))
}

/**
 * [machine]'s waiting order as the terminal's home screen shows it, a list of ShownPosition
 * { number, registrations, pairedPreviews, commonPlayPreview, estimatedWaitMinutes,
 * estimatedWaitUncertain, ownIndex }: its own positions, or, where the terminal expects
 * registrations of [partner] to play here first, [paired], numbered with their grey previews
 * (the player app's applyPairedWaitingPositions). Data that does not add up is not shown
 * half-way: the machine keeps its own order. [ownIndex] is the machine's own waiting position of
 * [registrations], which operations name; null for none.
 */
export function shownPositionsOf(machine, partner, paired) {
  // The registration a position expects to play with may be playing now, as on the terminal
  // (it plays again after its round), so the playing positions are looked in too.
  const everyone = new Map(
    [...machine.playing, ...machine.waiting, ...(partner?.playing || []), ...(partner?.waiting || [])]
      .map((registration) => [registration.registrationId, registration])
  )
  const own = machine.waitingPositions.map((position) => {
    const previewId = commonPlayPreviewId(position.commonPlayPreview)
    return {
      number: position.index,
      registrations: position.registrations,
      pairedPreviews: [],
      commonPlayPreview: previewId ? everyone.get(previewId) || null : null,
      estimatedWaitMinutes: position.estimatedWaitMinutes,
      estimatedWaitUncertain: position.estimatedWaitUncertain,
      ownIndex: position.index
    }
  })
  if (!partner || partner.id !== machine.pairedMachineId || !paired || !paired.length) return own
  const ownById = new Map(machine.waiting.map((registration) => [registration.registrationId, registration]))
  const partnerById = new Map(partner.waiting.map((registration) => [registration.registrationId, registration]))
  let ownCount = 0
  let previewCount = 0
  const shown = []
  for (let index = 0; index < paired.length; index += 1) {
    const position = paired[index]
    const registrations = []
    const previews = []
    for (const entry of position.entries) {
      if (entry.pairedPlacePreview) {
        const preview = partnerById.get(entry.registrationId)
        if (!preview) return own
        // A registration that gave up its place for this round holds none at this machine.
        if (preview.skipsPairedMachineThisRound) return own
        previews.push(preview)
      } else {
        const registration = ownById.get(entry.registrationId)
        if (!registration) return own
        registrations.push(registration)
      }
    }
    if (!registrations.length && !previews.length) return own
    ownCount += registrations.length
    previewCount += previews.length
    const ids = new Set(registrations.map((registration) => registration.registrationId))
    const ownPosition = machine.waitingPositions.find((candidate) => {
      if (!ids.size) return false
      const candidateIds = new Set(candidate.registrations.map((registration) => registration.registrationId))
      return candidateIds.size === ids.size && [...ids].every((id) => candidateIds.has(id))
    })
    shown.push({
      number: index + 1,
      registrations,
      pairedPreviews: previews,
      commonPlayPreview: position.commonPlayPreviewId ? everyone.get(position.commonPlayPreviewId) || null : null,
      estimatedWaitMinutes: position.estimatedWaitMinutes,
      estimatedWaitUncertain: position.estimatedWaitMinutes !== null && position.estimatedWaitMinutes !== undefined && position.estimatedWaitUncertain,
      ownIndex: ownPosition ? ownPosition.index : null
    })
  }
  if (ownCount !== ownById.size || previewCount === 0) return own
  return shown
}

/** Where the other machine of a pair shows [registrationId]'s preview, such as B3; null without one. */
export function pairedPreviewPosition(overview, registrationId) {
  for (const machine of overview.machines) {
    const position = shownPositions(overview, machine)
      .find((candidate) => candidate.pairedPreviews.some((preview) => preview.registrationId === registrationId))
    if (position) return `${machine.id}${position.number}`
  }
  return null
}

/** 可能转至 B3 on the tile of [registration] (see arrangementNoticeOf), from the overview. */
export function arrangementNotice(overview, machine, registration) {
  return arrangementNoticeOf(
    machine,
    registration,
    arrangementAnnounced(registration),
    () => pairedPreviewPosition(overview, registration.registrationId)
  )
}

/**
 * 可能转至 B3 for a waiting [registration] of [machine] that a preview at the other machine of the
 * pair announces as possibly moved there ([announced]), naming the preview's position
 * ([previewPosition], a function), otherwise the machine (the terminal's registrationTileNotices);
 * null for any other. It is not said of a pending online registration or a postponed one, whose
 * own state comes first.
 */
export function arrangementNoticeOf(machine, registration, announced, previewPosition) {
  const partnerId = machine.pairedMachineId
  if (!partnerId) return null
  if (!announced || !registration.alsoQueuesAtPairedMachine || registration.skipsPairedMachineThisRound) return null
  if (registration.pendingCheckIn || postponed(registration)) return null
  if (!machine.waiting.some((item) => item.registrationId === registration.registrationId)) return null
  return pairedMachineArrangementTileNotice(previewPosition() ?? `机台 ${partnerId}`)
}

/** The small line of a grey preview of the other machine: 暂停安排 while its count is held, else its play preference. */
export function pairedPreviewLine(preview, announced = arrangementAnnounced(preview), notBeforeMillis = arrangementNotBefore(preview)) {
  if (announced && (notBeforeMillis === null || notBeforeMillis === undefined)) return PAIRED_PREVIEW_PAUSED_TILE_STATE
  if (preview.fixedPair) return '固定组合'
  return preferenceLabel(preview.preference)
}

/**
 * The move a preview at the other machine announces, as the terminal's registration menu words
 * it (a PairedMachineArrangementAnnouncement): { kind: 'notBefore', clockTime } from a time on,
 * { kind: 'anyMoment' } once that time has passed, or { kind: 'held' } while a round runs long
 * (no time then). Null when nothing is announced.
 */
export function arrangementAnnouncement(announced, notBeforeMillis, nowMillis) {
  if (!announced) return null
  if (notBeforeMillis === null || notBeforeMillis === undefined) return { kind: 'held' }
  if (notBeforeMillis <= nowMillis) return { kind: 'anyMoment' }
  return { kind: 'notBefore', clockTime: clock(notBeforeMillis) }
}

/**
 * The terminal's line in a registration's menu while the system may arrange it between the two
 * machines (pairedMachineArrangementStatusText): { before, highlighted, after, plain }, the
 * announcement in [highlighted] (set in blue). Null when it is not allowed, for a 临时登记, or
 * when the machine has no pair.
 */
export function pairedStatus(overview, machine, registration, nowMillis) {
  if (!registration.alsoQueuesAtPairedMachine || registration.registrationType === 'TEMPORARY') return null
  const partnerId = machine.pairedMachineId
  if (!partnerId) return null
  return pairedMachineArrangementStatusText(
    overview.machines.find((item) => item.id === partnerId)?.name || `机台 ${partnerId}`,
    registration.skipsPairedMachineThisRound,
    arrangementAnnouncement(arrangementAnnounced(registration), arrangementNotBefore(registration), nowMillis),
    pairedPreviewPosition(overview, registration.registrationId)
  )
}

// --- PairedMachineQueueNotices.kt: an announced move between the two machines of a pair --------

/** The small line of a grey preview whose count is paused, in place of its play preference. */
export const PAIRED_PREVIEW_PAUSED_TILE_STATE = '暂停安排'

/** Why nothing is arranged for now, said where a paused preview is explained. */
export const PAIRED_ARRANGEMENT_PAUSED_REASON = '其中一台机台本轮游玩时间较长，系统暂停在两台机台之间安排登记'

/** Said of a registration that the system leaves at its machine until it has played. */
const NOT_BEFORE_A_ROUND = '这份登记游玩一轮之前，不会被安排到另一机台。'

/**
 * The small line under a registration on the queue screen while a preview at the other machine
 * announces a move. It stands in place of the play preference and is set in colour.
 */
export function pairedMachineArrangementTileNotice(pairedMachineName) {
  return `可能转至 ${pairedMachineName}`
}

/**
 * The sentence that tells of a preview announcing a move, as a registration's own entry shows
 * it; null while nothing is announced. [previewPosition] the position at which the other machine
 * shows the preview, such as B1, named when known; otherwise the machine is named.
 */
export function pairedMachineArrangementAnnouncementSentence(pairedMachineName, announcement, previewPosition = null) {
  const previewShown = previewPosition
    ? `${pairedMachineName} 的位置 ${previewPosition} 已显示这份登记的预览`
    : `${pairedMachineName} 的等待顺序中已显示这份登记的预览`
  // A machine name is set off by a space (docs/copywriting-guide.md); 该位置 is not.
  const destination = previewPosition ? '该位置' : ` ${pairedMachineName}`
  if (!announcement) return null
  if (announcement.kind === 'notBefore') {
    return `${previewShown}，最早 ${announcement.clockTime} 之后，这份登记可能自动转至${destination}，请合理安排时间。`
  }
  if (announcement.kind === 'anyMoment') return `${previewShown}，这份登记随时可能自动转至${destination}，请合理安排时间。`
  // Paused: the preview stays shown and says why nothing is arranged for now.
  return `${previewShown}。${PAIRED_ARRANGEMENT_PAUSED_REASON}，恢复后继续计时。`
}

/**
 * The line a registration's menu shows while the box is on, in three parts so that the sentence
 * about a running announcement can be set in colour: { before, highlighted (null while there is
 * none), after, plain }.
 */
export function pairedMachineArrangementStatusText(pairedMachineName, waitsForNextRound, announcement = null, previewPosition = null) {
  const allowed = `已允许系统在当前机台和 ${pairedMachineName} 之间安排登记。`
  const cancel = '可以在“更改游玩偏好”中取消。'
  const announced = pairedMachineArrangementAnnouncementSentence(pairedMachineName, announcement, previewPosition)
  let parts
  if (waitsForNextRound) {
    parts = { before: allowed + NOT_BEFORE_A_ROUND, highlighted: null, after: cancel }
  } else if (announced !== null) {
    parts = { before: allowed, highlighted: announced, after: cancel }
  } else {
    parts = {
      before: `${allowed}${pairedMachineName} 能够更早安排这份登记游玩时，其等待顺序中会显示预览。`,
      highlighted: null,
      after: cancel
    }
  }
  return { ...parts, plain: parts.before + (parts.highlighted || '') + parts.after }
}
