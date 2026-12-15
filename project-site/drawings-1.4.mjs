// The screens 1.4.0 adds or changes, drawn with the parts of drawings.mjs after the released code:
// the website's home page (QueueStatusPanel.vue, ui.css .q-top … .q-sub-acts), the position dialog
// with the players' operations (PlayerQueuePositionActions.vue, playerQueueActions.js), the login
// page that keeps a profile (PlayerAccountDialog.vue, keptProfile.js), the visual operation log
// (QueueLogRow.vue, QueueLogDiagram.vue, ui.css .lv-*), and the terminal's banner after a player's
// operation and its 扫码认证 dialog (QueueTerminalUi.kt, PlayerQueueActions.kt,
// TerminalOperationConfirmation.kt). Phone pages are 390 wide, the terminal's dialog 500.
import { C, T, R, L, I, svg, qr, width, AV } from './drawings.mjs'

const W = 390
// The website's own colours (public-site/src/queue/ui.css).
const Q = {
  muted: '#6E6E73', tert: '#8E8E93', sep: '#D2D2D7', line: '#E5E5EA', dis: '#E8E8ED', soft: '#EAF3FF', blueLine: '#B9D7FF',
  position: '#F9F9FB', warn: '#9A5B00', warnBg: '#FFF4E5', online: '#087F73', onlineBg: '#E8F7F4', onlineLine: '#BFE6DF',
  success: '#248A4B', successBg: '#EAF8EF', noshow: '#C9342C', noshowBg: '#FFEFEE', absence: '#B85C00', absenceBg: '#FFF1DC',
  red: '#FF3B30', redSoft: '#FFF3F2', radio: '#C7C7CC'
}
const mid = (x, cy, s, size, o = {}) => T(x, cy, s, size, { ...o, a: 'middle' })
const page = (h, body, fill = C.card) => svg(W, h, R(0, 0, W, h, 0, fill) + body)
const dialog = (w, h, body) => svg(w, h, R(0, 0, w, h, 20, C.card) + body)
const back = () => I('back', 25, 24, 18, C.blue, 2) + T(40, 24, '返回', 15, { w: 500, c: C.blue })
const chev = (x, cy, c = Q.tert, size = 14) => I('chev', x, cy, size, c, 2)
const avatar = (cx, cy, r, s, fill = C.blue) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${fill}"/>` + mid(cx, cy, s, r * 0.8, { w: 600, c: '#fff' })
const primary = (x, y, w, s) => R(x, y, w, 52, 12, C.blue) + mid(x + w / 2, y + 26, s, 15, { w: 600, c: '#fff' })
const secondary = (x, y, w, s) => R(x + .5, y + .5, w - 1, 51, 12, C.card, Q.blueLine) + mid(x + w / 2, y + 26, s, 15, { w: 600, c: C.blue })
// Icons of OperationIcon.vue and OperationIcons.kt that drawings.mjs does not have: path data on a
// 24 grid, with circles where the product draws one.
const PATHS = {
  'return-to-waiting': ['M11 6h10M11 12h10M11 18h10M2.5 12h5.5M6 9.5L8.5 12L6 14.5'],
  'advance-to-position': ['M5.5 5.8v12.4a.8.8 0 0 0 1.25.66l8.6-6.2a.8.8 0 0 0 0-1.32L6.75 5.14A.8.8 0 0 0 5.5 5.8zM18.5 5v14'],
  'no-show': ['M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2.4M17.2 10.2a2.4 2.4 0 1 1 3.3 2.2c-.7.3-1.1.9-1.1 1.6v.5M19.4 18.3v.1', [9, 8, 3.4]],
  info: ['M12 11v5.5', [12, 12, 9], [12, 7.8, .6, true]]
}
const J = (name, cx, cy, size, c = C.blue, sw = 2) => `<g transform="translate(${cx - size / 2} ${cy - size / 2}) scale(${size / 24})" fill="none" stroke="${c}" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round">${
  PATHS[name].map((p) => (typeof p === 'string' ? `<path d="${p}"/>` : `<circle cx="${p[0]}" cy="${p[1]}" r="${p[2]}"${p[3] ? ` fill="${c}"` : ''}/>`)).join('')}</g>`
const icon = (name, cx, cy, size, c, sw) => (PATHS[name] ? J : I)(name, cx, cy, size, c, sw)
// A line of words broken where the browser breaks it: no line starts with a closing mark.
function wrap(s, size, max) {
  const out = []; let line = ''
  for (const ch of s) {
    if (line && width(line + ch, size) > max && !/[，。、；：”）]/.test(ch)) { out.push(line); line = '' }
    line += ch
  }
  return [...out, line]
}
const lines = (x, cy, list, size, lh, o) => list.map((l, i) => T(x, cy + i * lh, l, size, o)).join('')

// --- the website's home page (1.4.0) ---------------------------------------------------------
// .q-top: 14 padding; the row is 44 high (the account button); the count 13px; the big button 52
// high 12 below it; its sentence 12px; 加入排队 and 操作日志 44 high 10 below; 12 padding under.
function homeTop(checkIn) {
  const note = checkIn ? wrap('须在 21:32 前、轮到游玩之前扫描现场终端上的二维码完成签到。', 12, 354) : ['到店后用于加入排队或签到。']
  const subY = 177.5 + (note.length - 1) * 18
  return T(16, 36, '示例机厅', 22, { w: 600 }) +
    `<circle cx="302" cy="36" r="20" fill="${Q.soft}"/>` + J('info', 302, 36, 22, C.blue) + avatar(352, 36, 18, 'M') +
    T(16, 70, '2 台机台·当前共 9 份登记', 13, { c: Q.muted }) +
    R(16, 91.5, 358, 52, 14, C.blue) + (() => {
      const s = checkIn ? '扫码签到' : '扫描终端上的二维码'; const w = 22 + 8 + width(s, 17); const x = 195 - w / 2
      return I(checkIn ? 'checkin' : 'scan', x + 11, 117.5, 22, '#fff', 2) + T(x + 30, 117.5, s, 17, { w: 600, c: '#fff' })
    })() +
    lines(18, 158.5, note, 12, 18, { c: Q.muted }) +
    R(16.5, subY + .5, 174, 43, 12, Q.onlineBg, Q.onlineLine) + (() => { const x = 103.25 - (17 + 5 + width('加入排队', 15)) / 2; return I('plus', x + 8.5, subY + 22, 17, Q.online, 2.2) + T(x + 22, subY + 22, '加入排队', 15, { w: 600, c: Q.online }) })() +
    R(199, subY, 175, 44, 12, Q.soft) + (() => { const x = 286.5 - (17 + 5 + width('操作日志', 15)) / 2; return I('log', x + 8.5, subY + 22, 17, C.blue, 2) + T(x + 22, subY + 22, '操作日志', 15, { w: 600, c: C.blue }) })()
}
// A registration tile in a position (1.2.0's tile, unchanged).
const tile = (x, y, w, name, state, o = {}) => R(x + .5, y + .5, w - 1, 55, 10, o.fill || C.card, o.self ? C.blue : 'none', o.self ? 1.5 : 1) + T(x + 10, y + 19, name, 15, { w: 600 }) + T(x + 10, y + 40, state, 12, { c: Q.muted }) + chev(x + w - 14, y + 28, o.self ? C.blue : Q.tert, 13)
// .q-machine has 14 padding since 1.4.0, and 12 between its heading and the first position.
function machine(y) {
  const place = (py, title, right, tiles, play) => R(26.5, py + .5, 337, 91, 14, play ? Q.soft : Q.position, play ? Q.blueLine : Q.sep) +
    T(38, py + 18, title, 12, { w: 600, c: play ? C.blue : Q.muted }) + T(336, py + 18, right, 12, { c: Q.muted, a: 'end' }) + chev(348, py + 18, Q.tert, 11) +
    tiles.map(([name, state], i) => tile(34 + i * 166, py + 30, tiles.length > 1 ? 160 : 160, name, state, { fill: play ? '#F7FAFF' : C.card })).join('')
  return R(12.5, y + .5, 365, 381, 16, C.card, Q.line) +
    T(26, y + 28, '左侧·', 18, { c: Q.muted }) + T(26 + width('左侧·', 18), y + 28, '机台 A', 18, { w: 600 }) + chev(26 + width('左侧·机台 A', 18) + 12, y + 29, C.text, 16) +
    T(26, y + 52, '2 个等待位置·4 份登记', 12, { c: Q.muted }) +
    T(364, y + 26, '新登记预计等待', 12, { c: Q.muted, a: 'end' }) + T(364, y + 50, '约 37 分钟', 16, { w: 600, a: 'end' }) +
    place(y + 74, '游玩位置 A', '已游玩 6 分钟', [['小雨', '单人游玩']], true) +
    place(y + 176, '位置 A1', '约 9 分钟后游玩', [['Rin', '允许他人加入'], ['Kai', '允许他人加入']]) +
    place(y + 278, '位置 A2', '约 23 分钟后游玩', [['南枝', '单人游玩']])
}
const mineCard = (y) => R(12.5, y + .5, 365, 71, 14, Q.soft, Q.blueLine) + T(26, y + 20, '我的排队', 11, { w: 500, c: C.blue }) + T(26, y + 44, 'Mika', 17, { w: 600 }) +
  T(344, y + 24, '约 9 分钟后游玩', 15, { w: 600, c: C.blue, a: 'end' }) + T(344, y + 45, '右侧·机台 B·位置 B1', 12, { c: Q.muted, a: 'end' }) + chev(359, y + 34, C.blue, 16)
const home = () => page(720, homeTop(false) + mineCard(234) + machine(320), C.page)
const homeCheckIn = () => page(234 + (wrap('须在 21:32 前、轮到游玩之前扫描现场终端上的二维码完成签到。', 12, 354).length - 1) * 18, homeTop(true), C.page)

// --- the position dialog with the players' operations (mockup W1) ----------------------------
// .q-dialog on a phone: 12 from the screen's edges, 18 inside; the parts are .pq-* of
// PlayerQueuePositionActions.vue.
function panel(y, h, title, text, act, actIcon) {
  const bw = 16 + 6 + width(act, 14) + 24
  return R(18, y, 330, h, 12, C.page) + T(30, y + 21, title, 13, { w: 600 }) +
    lines(30, y + 42, text, 13, 19, { c: Q.muted }) +
    R(336 - bw, y + h / 2 - 20 + 10, bw, 40, 10, C.card) + icon(actIcon, 336 - bw + 20, y + h / 2 + 10, 16, Q.red) + T(336 - bw + 34, y + h / 2 + 10, act, 14, { w: 600, c: Q.red })
}
const position = () => dialog(366, 540,
  T(18, 40, '游玩位置 A', 22, { w: 600 }) + T(18, 69, '已游玩 14 分钟', 14, { c: Q.muted }) +
  R(18, 86, width('1 个登记', 12) + 16, 23, 7, '#F2F2F4') + T(26, 97.5, '1 个登记', 12, { w: 500, c: Q.muted }) +
  R(18, 131, 330, 52, 12, C.blue) + I('end', 195 - (18 + 8 + width('结束本轮', 15)) / 2 + 9, 157, 18, '#fff') + T(195 - (18 + 8 + width('结束本轮', 15)) / 2 + 26, 157, '结束本轮', 15, { w: 600, c: '#fff' }) +
  T(18, 207, '此位置中的登记', 12, { w: 600, c: Q.muted }) +
  I('remove', 348 - width('移除登记', 13) - 11, 207, 14, Q.red, 2) + T(348, 207, '移除登记', 13, { w: 600, c: Q.red, a: 'end' }) +
  R(18.5, 224.5, 329, 63, 14, C.card, Q.sep) + T(32, 246, '小雨', 15, { w: 600 }) + T(32, 268, '单人游玩', 13, { c: Q.muted }) + chev(330, 256, Q.tert, 16) +
  panel(298, 100, '屏幕记录与现场不一致时', ['将这份登记撤回等待顺', '序，游玩位置 A 会保持空', '缺。'], '撤回至等待顺序', 'return-to-waiting') +
  panel(409, 83, '玩家不在现场时', ['由在场的其他玩家报告这', '名玩家未到场。'], '这名玩家未到场', 'no-show') +
  mid(183, 516, '关闭', 14, { w: 500, c: C.blue }))

// --- the terminal's banner after a player's operation (plan 4.5) -------------------------------
// HomeFeedbackBanner: 64 high, 14 round, 16 in front, the 32 round icon (the phone of 使用移动设备),
// the title in the tone's colour, the machine, the sentence, 撤销本次操作 and the close button.
function banner(y, tone, title, machineName, detail) {
  const accent = tone === 'ok' ? Q.success : Q.noshow; const bg = tone === 'ok' ? Q.successBg : Q.noshowBg
  let x = 16 + 16
  let s = R(16.5, y + .5, 899, 63, 14, bg, tone === 'ok' ? '#C7E5D2' : '#F2C6C2') + `<circle cx="${x + 16}" cy="${y + 32}" r="16" fill="${accent}"/>` +
    R(x + 10, y + 21, 12, 22, 2.6, '#fff') + R(x + 12, y + 24.5, 8, 14, .8, accent)
  x += 32 + 12; s += T(x, y + 32, title, 15, { w: 600, c: accent }); x += width(title, 15) + 10
  s += T(x, y + 33, machineName, 12, { c: C.sec }); x += width(machineName, 12) + 12
  s += T(x, y + 32, detail, 15)
  s += T(916 - 4 - 48 - 12, y + 32, '撤销本次操作', 14, { w: 600, c: C.blue, a: 'end' }) + I('close', 916 - 4 - 24, y + 32, 20, C.ter, 2)
  return s
}
const remoteBanner = () => svg(932, 172, R(0, 0, 932, 172, 0, C.page) +
  banner(16, 'ok', '本轮已结束，下一轮已开始', '左侧·机台 A', '“Kai”在网页端结束了本轮，现在由“Rin”进入游玩位置 A。') +
  banner(92, 'warn', '登记已移除', '右侧·机台 B', '“Kai”在移动端移除了“Noa”的登记。'))

// --- the terminal asks the player first (TerminalOperationConfirmation.kt) -------------------------
const confirmDialog = () => dialog(500, 462,
  T(24, 40, '使用移动设备扫码认证', 22, { w: 600 }) +
  lines(24, 74, ['“Mika”未允许现场终端直接操作这份登记。请本人使用手机扫描二维', '码，确认后继续“退出排队”。'], 14, 20, { c: C.sec }) +
  R(138, 114, 224, 224, 0, C.card) + qr(146, 122, 208, 29) +
  mid(250, 356, '二维码将在 01:52 过期', 11, { c: C.ter }) +
  R(24.5, 386.5, 451, 51, 12, C.card, C.softline) + mid(250, 412, '关闭', 15, { w: 600, c: C.blue }))

// --- 登录玩家账户 with a profile that has no account (W1) ---------------------------------------
const keep = () => page(560,
  back() + T(16, 70, '登录玩家账户', 22, { w: 600 }) +
  T(16, 108, '登录 QQ', 13, { w: 600, c: Q.muted }) +
  R(16, 122, 358, 46, 12, C.page) + T(30, 145, '45678901', 17, { w: 600 }) + T(360, 145, '更换 QQ', 14, { c: C.blue, a: 'end' }) +
  R(16, 180, 358, 104, 12, Q.warnBg) + T(28, 201, '这个 QQ 仅绑定了本地玩家资料', 15, { w: 600, c: Q.warn }) +
  lines(28, 225, wrap('可以先在此设备上记住这份资料，查看本人的登记并接收排队通知。修改资料或更改登记前，需要在现场终端绑定玩家账户。', 13, 334), 13, 19.5, { c: Q.muted }) +
  R(16.5, 296.5, 357, 67, 16, C.card, Q.sep) + avatar(52, 330, 22, '北', AV[1]) + T(86, 320, '北川', 17, { w: 600 }) + T(86, 342, '玩家编号 451907', 13, { c: Q.muted }) +
  L(0, 412, W, 412, Q.line) + primary(16, 424, 358, '在此设备上记住这份资料') + secondary(16, 484, 358, '扫描现场终端上的二维码'))

// --- the visual operation log (W1 of the two mockups) ------------------------------------------
// .lv-row: 10 padding; the time 38 wide, the icon 20, then the title (15, line 21), the name tiles
// (13, 6 below), and 机台·来源 (12, 4 below); a consequence indented under a line of its own.
const TILE = { plain: [C.page, C.text], play: [Q.soft, C.blue], noshow: [Q.noshowBg, Q.noshow], removed: [Q.redSoft, Q.red], postponed: [Q.absenceBg, Q.absence], ended: [Q.dis, Q.tert] }
function tiles(x, y, list) {
  let s = ''
  for (const [name, kind, self] of list) {
    const w = width(name, 13) + 16; const [bg, c] = TILE[kind]
    s += R(x, y, w, 23, 6, bg, self ? C.blue : null, self ? 1.5 : 1) + T(x + 8, y + 11.5, name, 13, { w: 500, c })
    if (kind === 'removed') s += L(x + 7, y + 12.5, x + w - 7, y + 12.5, Q.red)
    x += w + 5
  }
  return s
}
function logRow(y, time, ic, title, names, meta, o = {}) {
  let s = T(16, y + 20.5, time, 12, { w: 500, c: Q.tert }) + icon(ic, 72, y + 20.5, 17, C.text) + T(90, y + 20.5, title, 15, { w: 600 }) + tiles(90, y + 37, names)
  let my = y + 37 + 23
  if (o.sub) {
    s += R(90, my + 8, 2, 45, 0, Q.line) + T(101, my + 17, o.sub[0], 13, { w: 600, c: Q.muted }) + tiles(101, my + 30, o.sub[1])
    my += 53
  }
  s += T(90, my + 12.5, meta, 12, { c: Q.tert })
  if (o.mine) s += R(90 + width(meta, 12) + 8, my + 4, width('与我有关', 11) + 12, 17, 6, Q.soft) + T(96 + width(meta, 12) + 8, my + 12.5, '与我有关', 11, { w: 600, c: C.blue })
  const h = my + 21 + 10 - y
  return [s + chev(366, y + h / 2, Q.radio, 14) + L(16, y + h, 374, y + h, Q.line), h]
}
function chips(y, label, list) {
  let x = 16; let s = T(16, y, label, 12, { w: 600, c: Q.muted })
  list.forEach((name, i) => { const w = width(name, 13) + 24; s += R(x, y + 14, w, 32, 16, i ? C.page : Q.soft) + T(x + 12, y + 30, name, 13, { w: i ? 400 : 600, c: i ? C.text : C.blue }); x += w + 6 })
  return s
}
function log() {
  let s = back() + I('log', 27, 70, 22, C.text, 2) + T(44, 70, '操作日志', 22, { w: 600 }) +
    lines(16, 104, ['仅显示与公开排队状态有关的变动，不包含联系方式或玩', '家资料。'], 14, 21, { c: Q.muted }) +
    `<clipPath id="lgc"><rect x="0" y="0" width="${W}" height="2000"/></clipPath><g clip-path="url(#lgc)">` +
    chips(152, '机台', ['全部', '机台 A', '机台 B']) + chips(214, '类别', ['全部', '加入和离开', '游玩位置', '延后游玩和未到场', '转至和调整']) +
    chips(276, '来源', ['全部', '现场终端', '移动端', '网页端', '管理端', '系统']) + '</g>' +
    T(16, 348, '今天', 12, { w: 600, c: Q.muted })
  let y = 358
  for (const r of [
    ['22:47', 'transfer', '转至 右侧·机台 B', [['Kai', 'plain']], '左侧·机台 A·移动端'],
    ['22:46', 'no-show', '记录未到场并移至队尾', [['北川', 'noshow']], '右侧·机台 B·现场终端'],
    ['22:44', 'remove', '移除登记', [['阿杰', 'removed']], '左侧·机台 A·管理端'],
    ['22:43', 'postpone', '暂缓一次', [['Mika', 'postponed', true]], '左侧·机台 A·移动端', { mine: true }],
    ['22:42', 'end', '结束本轮', [['小雨', 'ended'], ['Rin', 'play']], '左侧·机台 A·网页端', { sub: ['自动清除未到场记录', [['小雨', 'plain']]] }]
  ]) { const [part, h] = logRow(y, ...r); s += part; y += h }
  return page(y + 8, s)
}
// Opening one: the whole sentence, then 这项操作刚完成时 and the machine's positions.
function ptile(x, y, w, name, state, kind) {
  const bg = kind === 'noshow' ? Q.noshowBg : 'rgba(255,255,255,.9)'
  return R(x, y, w, 47, 10, bg) + T(x + 8, y + 15, name, 15, { w: 500 }) + T(x + 8, y + 34, state, 12, { w: kind === 'noshow' ? 500 : 400, c: kind === 'noshow' ? Q.noshow : Q.muted })
}
function pos(y, label, from, list, play) {
  let s = R(20.5, y + .5, 325, 52, 12, play ? Q.soft : Q.position, play ? Q.blueLine : Q.sep) +
    T(28, y + (from ? 19 : 26.5), label, 12, { w: 600, c: play ? C.blue : Q.muted }) + (from ? T(28, y + 36, from, 11, { w: 500, c: C.blue }) : '')
  const w = Math.min(150, (325 - 6 - 88 - 5 * list.length) / list.length)
  list.forEach(([name, state, kind], i) => { s += ptile(20 + 3 + 88 + 5 + i * (w + 5), y + 3, w, name, state, kind) })
  return s
}
const logEntry = () => dialog(366, 410,
  J('no-show', 32, 36, 20, C.text) + T(50, 36, '记录未到场并移至队尾', 20, { w: 600 }) +
  T(20, 63, '今天 22:46·右侧·机台 B·现场终端', 13, { c: Q.muted }) +
  lines(20, 91, ['“北川”本次未到场，记录已更新并移至队尾；游玩', '位置保持当前状态。'], 14, 21, { c: Q.muted }) +
  T(20, 146, '这项操作刚完成时', 12, { w: 600, c: Q.muted }) + L(20 + width('这项操作刚完成时', 12) + 10, 146, 346, 146, Q.line) +
  T(20, 174, '右侧·机台 B', 15, { w: 600 }) +
  pos(190, '游玩位置 B', '', [['Noa', '允许他人加入'], ['阿澈', '允许他人加入']], true) +
  pos(249, '位置 B1', '', [['Yuki', '单人游玩']]) +
  pos(308, '位置 B2', '原 B1', [['北川', '未到场 1 次', 'noshow']]) +
  mid(183, 388, '关闭', 14, { w: 500, c: C.blue }))

export const drawings = {
  'w14-home': home(), 'w14-home-checkin': homeCheckIn(), 'w14-position': position(), 't14-banner': remoteBanner(),
  't14-confirm': confirmDialog(), 'w14-keep': keep(), 'w14-log': log(), 'w14-log-entry': logEntry()
}
