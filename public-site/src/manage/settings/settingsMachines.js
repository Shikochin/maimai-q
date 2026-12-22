// 设置 → 机台, 机台分组, 一对机台 (ManagementSettingsMachines.kt; docs/plans/management-redesign-2026-12.md,
// the machine page is mockup m_machine_edit). Each page saves only its own part through
// submitSettingsPart (settingsTab.js); stopping and resuming a machine is its own command. With the
// terminal's machine rules the pages need (LocalQueueRuleSettings.kt, QueueTerminalUi.kt).
import * as api from '../api.js'
import { DEFAULT_MACHINE_GROUP_ID, MACHINE_IDS, MAX_MACHINE_REMARK_CHARACTERS, defaultMachineRemark, parseMachineConfiguration } from '../model.js'
import { state, track } from '../store.js'
import { validMachinePairs } from './settingsDraft.js'

/** The itemId of the machine page that adds a machine. */
export const NEW_MACHINE_ITEM = 'new'

/** Kept from the old settings page and the terminal. */
export const CLOSE_REGISTRATION_FIRST =
  '关闭登记排队后才能添加、删除机台、修改游玩容量或计划游玩时间。分组、备注与机台详情仍可直接更新。'

export const MAX_MACHINE_GROUP_NAME_CHARACTERS = 12
/** queue-core QueueModels.kt. */
export const MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS = 40

export function machineLetterName(machine) {
  return `机台 ${machine.id}`
}

/** A new internal id: 32 hexadecimal digits (a UUID without dashes). */
export function newMachineInternalId() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID().replace(/-/g, '')
  return 'xxxxxxxxxxxx4xxxyxxxxxxxxxxxxxxx'.replace(/[xy]/g, (character) => {
    const random = Math.random() * 16 | 0
    return (character === 'x' ? random : (random & 0x3) | 0x8).toString(16)
  })
}

/** At most [maximum] characters counted as code points (limitSettingsCodePoints). */
export function limitSettingsCodePoints(value, maximum) {
  const characters = [...value]
  return characters.length <= maximum ? value : characters.slice(0, maximum).join('')
}

export function limitMachineGroupNameLength(value) {
  return limitSettingsCodePoints(value, MAX_MACHINE_GROUP_NAME_CHARACTERS)
}

export function normalizeMachineGroupName(value, fallbackIndex) {
  const limited = limitMachineGroupNameLength((value ?? '').trim())
  return limited.trim() ? limited : `分组 ${fallbackIndex + 1}`
}

export function limitMachineRemarkLength(value) {
  return limitSettingsCodePoints(value, MAX_MACHINE_REMARK_CHARACTERS)
}

/** Char.isISOControl characters taken out of typed text. */
export function withoutControlCharacters(value) {
  return value.replace(/[\u0000-\u001f\u007f-\u009f]/g, '')
}

/** MachineGameType.supportsServerConfiguration. */
export function supportsServerConfiguration(gameType) {
  return gameType === 'MAIMAI_DX' || gameType === 'CHUNITHM' || gameType === 'ONGEKI'
}

const GAME_TYPE_LABELS = {
  MAIMAI_DX: '舞萌 DX', CHUNITHM: '中二节奏', ONGEKI: 'Ongeki', DANCE_CUBE: '舞立方', TAIKO_NO_TATSUJIN: '太鼓达人', OTHER: '其他'
}
const SERVER_LABELS = {
  CHINA: '中国', INTERNATIONAL: '国际', JAPAN: '日本', DABING: '大饼', RINNET: 'RinNET', OTHER: '其他', HIDDEN: '隐藏'
}

export function machineGameTypeLabel(gameType) {
  return GAME_TYPE_LABELS[gameType] || GAME_TYPE_LABELS.MAIMAI_DX
}

export function machineServerLabel(server) {
  return SERVER_LABELS[server] || SERVER_LABELS.HIDDEN
}

function machineGameTypeDisplayName(configuration) {
  return configuration.gameType === 'OTHER' ? configuration.customGameType : machineGameTypeLabel(configuration.gameType)
}

/** The game and its server as the pair settings name them: 舞萌 DX（中国）. */
export function pairedMachineKindLabel(configuration) {
  const type = machineGameTypeDisplayName(configuration)
  let server = null
  if (supportsServerConfiguration(configuration.gameType) && configuration.server !== 'HIDDEN') {
    server = configuration.server === 'OTHER'
      ? (configuration.customServer.trim() ? configuration.customServer : null)
      : machineServerLabel(configuration.server)
  }
  return server === null ? type : `${type}（${server}）`
}

/** The old page's 添加机台: the next letter, its default configuration, a new stable id. */
export function newManagementMachine(overview) {
  const next = MACHINE_IDS[overview.machines.length]
  if (!next) return null
  const configuration = { ...parseMachineConfiguration({}), remark: defaultMachineRemark(next) }
  const settings = overview.terminalSettings
  const groupId = settings.machineGroups.some((group) => group.id === settings.defaultMachineGroupId)
    ? settings.defaultMachineGroupId
    : settings.machineGroups[0]?.id ?? DEFAULT_MACHINE_GROUP_ID
  return {
    id: next,
    name: `${configuration.remark}·机台 ${next}`,
    stableId: newMachineInternalId(),
    groupId,
    capacity: configuration.capacity,
    operational: true,
    stopReason: null,
    stopReasonDetail: null,
    configuration,
    registrationCount: 0,
    playingStartedAtMillis: null,
    playing: [],
    waitingPositions: [],
    waiting: [],
    pairedMachineId: null,
    newRegistrationWaitMinutes: null,
    pairedWaitingPositions: []
  }
}

/** The machine this one is paired with, when [capacity] would end the pair. */
export function brokenPairPartner(overview, machine, capacity) {
  const paired = overview.terminalSettings.pairedMachineQueue
  const stableId = machine.stableId
  if (!paired || !stableId) return null
  const pair = validMachinePairs(paired.pairs, overview.machines).find(([first, second]) => stableId === first || stableId === second)
  if (!pair) return null
  const partnerId = pair[0] === stableId ? pair[1] : pair[0]
  const partner = overview.machines.find((item) => item.stableId === partnerId)
  return partner && partner.configuration.capacity !== capacity ? partner : null
}

export function gameTypeValue(configuration) {
  return configuration.gameType === 'OTHER'
    ? configuration.customGameType.trim() || machineGameTypeLabel('OTHER')
    : machineGameTypeLabel(configuration.gameType)
}

export function serverValue(configuration) {
  return configuration.server === 'OTHER'
    ? configuration.customServer.trim() || machineServerLabel('OTHER')
    : machineServerLabel(configuration.server)
}

/**
 * The row 游戏版本. The terminal uploads a version only while it is shown (game_version is null
 * otherwise), so with 显示 off a version the terminal keeps cannot be told from none: the row says
 * 不显示, the terminal's word for it, rather than 未填写. A version typed on this page is named with it.
 */
export function gameVersionValue(configuration) {
  const version = configuration.gameVersion.trim()
  if (configuration.showGameVersion) return version || '未填写'
  return version ? `${version}·不显示` : '不显示'
}

export const STOP_REASONS = [
  ['NOT_POWERED_ON', '机台未开机'],
  ['NETWORK_DISCONNECTED', '机台断网'],
  ['MAINTENANCE', '机台维护'],
  ['OTHER', '其他原因']
]

export function stopReasonText(reason, detail) {
  if (reason == null) return '原因未记录'
  if (reason === 'OTHER') return detail && detail.trim() ? detail : '其他原因'
  return STOP_REASONS.find(([value]) => value === reason)?.[1] ?? reason
}

/** 停止使用 or 恢复正常使用 [machine], its own command. */
export function sendMachineStatus(machine, operational, reason, detail) {
  const current = state.overview
  if (!current) return
  track(
    {
      operation: operational ? '恢复正常使用' : '停止使用',
      subject: machine.name,
      success: operational ? `${machine.name} 已恢复正常使用。` : `${machine.name} 已停止使用。`
    },
    [machine.id],
    null,
    () => api.updateMachineStatus({
      expectedQueueId: current.queueId,
      expectedPolicyRevision: current.terminalPolicy.revision,
      expectedMachineConfigurationRevision: current.machineConfigurationRevision,
      machine,
      operational,
      stopReason: reason,
      stopReasonDetail: detail,
      reason: operational ? '管理端恢复机台' : '管理端停止机台'
    })
  )
}

/** The pairs whose two machines [groupOf] puts in different groups, as [firstMachine, secondMachine]. */
export function pairsAcrossGroups(overview, groupOf) {
  const paired = overview.terminalSettings.pairedMachineQueue
  if (!paired?.enabled) return []
  const byStableId = new Map(overview.machines.filter((machine) => machine.stableId != null).map((machine) => [machine.stableId, machine]))
  return validMachinePairs(paired.pairs, overview.machines).flatMap(([first, second]) => {
    const a = byStableId.get(first)
    const b = byStableId.get(second)
    return a && b && groupOf(a) !== groupOf(b) ? [[a, b]] : []
  })
}
