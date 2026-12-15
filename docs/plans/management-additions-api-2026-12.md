# 管理端新增：各端之间的接口约定（2026-12-13）

方案见 [management-additions-2026-12.md](management-additions-2026-12.md)（一至六章已通过）。本文把方案落到机厅实例服务端（`cloud-server/app.py`）、现场终端（`android/app`，终端变体）、管理端应用（`android/app`，管理端变体）和网页端管理端（网页端项目的 `/manage/`）之间的接口上。各端按这里实现。服务端先做，字段名以本文为准；实现中如需改动，先改本文，再告诉其他各端。

通用约定：

- 时间一律用毫秒（与现有 `serialize_command` 相同）。
- 中文提示由服务端或终端写好，客户端照样显示。
- 新字段都是可选的。旧终端不发、旧客户端不读，都不能出错。
- 公开的排队数据（`queue_snapshot.payload`，网页端和移动端读取的那份）不放任何新的私有内容。私有内容像 `handled_command_ids` 一样，单独存放。

## 一、命令的来源

现有命令的载荷里有 `operation_source`，移动端另有 `operation_client`。来源的写法如下：

| 来源 | `operation_source` | `operation_client` | 显示 |
| --- | --- | --- | --- |
| 管理端应用 | `MANAGEMENT_APP` | 无 | 管理端 |
| 网页端管理端 | `MANAGEMENT_APP` | `WEB` | 网页端管理端 |
| 网页端（玩家本人） | `WEBSITE_REMOTE` | 无 | 网页端 |
| 移动端（玩家本人） | `WEBSITE_REMOTE` | `MOBILE` | 移动端 |
| QQ Bot | `QQ_BOT` | 无 | QQ Bot |
| 移动设备登记 | 按现有 | 按现有 | 移动设备 |

- **服务端**：经网页端管理端的登录凭证创建的命令，载荷加 `operation_client: "WEB"`，并在 `terminal_command` 新列 `management_session_id` 记下登录凭证的编号，用于通知。
- **终端**：执行管理端命令时，`operation_client == "WEB"` 记为新的日志来源 `MANAGEMENT_WEB`（显示“网页端管理端”），否则照旧记为 `MANAGEMENT_APP`。
- **日志来源筛选**：服务端、管理端、网页端、移动端都加上 `MANAGEMENT_WEB`（网页端管理端），排在“管理端”之后。

## 二、命令队列（方案第一章）

### 状态

`terminal_command.status` 新增 `CANCELLED`，`result_source` 新增 `MANAGEMENT_CANCEL`，`result_detail` 写“已由管理端撤销。”。列表里每条命令的 `state` 按下面的规则得出：

| `state` | 条件 | 显示 |
| --- | --- | --- |
| `WAITING` | `PENDING`，且从未被领取（`claimed_at IS NULL`） | 等待现场终端取走 |
| `CLAIMED` | `PENDING`，已被领取 | 现场终端正在处理 |
| `APPLIED` | 已执行 | 现场终端已执行 |
| `REJECTED` | 终端拒绝 | 现场终端未执行：{原因} |
| `TIMED_OUT` | `REJECTED`，且 `result_source` 为服务端超时 | 现场终端未在时限内执行 |
| `CANCELLED` | 已撤销 | 已撤销 |

领取后 15 秒没有结果、重新交给终端的命令，仍算 `CLAIMED`：终端可能已经执行，只是结果没送到，所以不能撤销。

### `GET /api/queue-management/commands`

列出当前终端的命令。参数 `recent_seconds` 默认 600，最大 3600。

```json
{
  "waiting": [Command, ...],
  "recent": [Command, ...],
  "server_time": 1765600000000
}
```

- `waiting` 是 `WAITING` 和 `CLAIMED` 的命令，按创建时间先后排列。
- `recent` 是最近 `recent_seconds` 内完成的命令，新的在前，最多 50 条。

```json
Command = {
  "command_id": "…", "type": "MANAGEMENT_QUEUE_ACTION", "state": "WAITING",
  "title": "暂缓一次", "subject": "小林·位置 A3",
  "source_label": "管理端", "created_at": 0, "completed_at": null,
  "result_detail": null, "cancellable": true, "sent_here": true
}
```

- `title`：操作名，与管理端发出时横幅上的写法相同。
- `subject`：对象。服务端按最新排队数据，用登记编号找到昵称和位置；找不到时写机台名，再不行留空。
- `cancellable`：只有 `WAITING`，且来源是管理端（含网页端管理端）时为真。
- `sent_here`：命令由当前这台设备发出。网页端看 `management_session_id` 是否等于本次请求的登录凭证；应用用令牌访问，管理端应用发出的命令都算。
- 只读的命令（下文的 `ROLLBACK_PREVIEW`）不列出。

### `POST /api/queue-management/commands/<id>/cancel`

在一个事务里执行：`UPDATE … SET status='CANCELLED' … WHERE command_id=? AND status='PENDING' AND claimed_at IS NULL AND 来源是管理端`。

- 成功：200，返回该命令（`state: CANCELLED`）。
- 已被领取：409，`code: "COMMAND_ALREADY_CLAIMED"`，`error: "现场终端已开始处理，无法撤销。"`。
- 已经完成：409，`code: "COMMAND_FINISHED"`，带上命令本身。
- 不是管理端发出的：403，`code: "COMMAND_NOT_CANCELLABLE"`，`error: "只能撤销管理端发出的操作。"`。
- 网页端用登录凭证访问时要带校验码（见第三章）。

终端为已撤销的命令回报结果时，服务端照现有“不是等待中的命令”的处理，不改动它。`GET /api/queue-management/commands/<id>` 把 `CANCELLED` 当作已经完成。

### 排队状态里的提示

概览（`GET /api/queue-management/overview`）加 `pending_command_count`，即 `WAITING` 加 `CLAIMED` 的数量，只读命令不算。客户端用它决定是否显示“N 项操作等待现场终端执行”。

## 三、网页端管理端的登录（方案第二章，决定 2、3）

新表 `management_web_session`：

- `id_hash`：凭证的 sha256，主键；
- `csrf_token`、`created_at`、`expires_at`、`remember`、`last_seen_at`、`user_agent`（截取前 200 字）。

接口：

- `POST /api/queue-management/session`
  - 请求：`{token, remember}`。令牌按 `authorize_management` 的方式比较。
  - 成功：200 `{csrf_token, expires_at, remember}`，设置 Cookie：`mq_manage=<32 字节随机，base64url>; HttpOnly; Secure; SameSite=Strict; Path=/api/queue-management`。勾选保持时加 `Max-Age=2592000`，服务端 30 天到期；不勾选时不设 Max-Age（关闭浏览器即失效），服务端 12 小时到期。
  - 同一 IP 15 分钟内失败 5 次：429，`error: "登录失败次数过多，请 15 分钟后再试。"`。IP 的取法与现有玩家登录限速相同。
  - 令牌不对：401，沿用“管理端认证失败，请核对管理令牌。”。
- `GET /api/queue-management/session`：有效时 200 `{csrf_token, expires_at, remember}`，否则 401。页面刷新后用它取回校验码。
- `DELETE /api/queue-management/session`：要带校验码。删除这条凭证和它的推送订阅，清除 Cookie。

鉴权：`authorize_management` 先认 `Authorization: Bearer`（应用）；没有时认 Cookie。

- 用 Cookie 时，除 GET 以外的请求都要带请求头 `X-CSRF-Token`，与凭证的 `csrf_token` 比较（`hmac.compare_digest`）；不符时 403 `"页面已过期，请重新载入。"`。
- 过期的凭证一律 401，提示“登录已过期，请重新登录。”。
- 不做多个管理员账户（决定 3）。

## 四、终端状态与连接记录（方案第三章甲组：终端状态）

终端每次上传（含 30 秒一次的心跳）在请求体里另加私有的 `terminal_status`，服务端单独存放，不进公开数据：

```json
"terminal_status": {
  "battery_percent": 76, "charging": true,
  "app_version": "1.3.0", "app_build": 90,
  "device_model": "iPlay_20", "android_version": "12",
  "last_sync_error": null, "size_level": 1,
  "terminal_name": "收银台旁", "captured_at": 0
}
```

`last_sync_error` 是终端最近一次同步失败时屏幕上显示的原因，同步成功后为 null。

服务端：

- 新表 `terminal_status`（一行）存最新内容。
- 新表 `terminal_connection` 存离线记录 `(offline_from, offline_until)`。终端的任何请求（上传、取命令、回报结果）都记下 `last_contact_at`。超过 90 秒没有联系即算离线，离线开始时间记为最后一次联系的时间；恢复联系时补上结束时间。离线的判断与现有的在线判定（90 秒）一致，可以在每次请求时顺带检查，也可以由第七章的定时检查完成。
- 离线记录保留 30 天。

概览加：

```json
"terminal_status": {
  "online": true, "last_contact_at": 0, "last_successful_sync_at": 0,
  "battery_percent": 76, "charging": true, "app_version": "1.3.0", "app_build": 90,
  "device_model": "iPlay_20", "android_version": "12", "last_sync_error": null,
  "size_level": 1, "terminal_name": "收银台旁", "venue_name": "滨海万达店",
  "today_offline_count": 1, "today_offline_minutes": 3,
  "today_offline": [{"from": 0, "until": 0}]
}
```

“今天”按机厅时区（`Asia/Shanghai`）的自然日计算。

## 五、新的终端命令（方案第三章甲组、第六章）

服务端负责校验、存入 `terminal_command` 并转交终端，终端执行后回报。回报格式不变（`APPLIED`／`REJECTED` 和 `detail`），另加可选的 `result_payload`：JSON 对象，序列化后不超过 64 KB，存在新列 `result_payload`，由 `serialize_command` 原样返回。

| 命令 `type` | 载荷 | 终端做什么 | 管理接口 |
| --- | --- | --- | --- |
| `UPDATE_VENUE_NAMES` | `{venue_name?, terminal_name?}`，都是 1–30 字，去掉首尾空格 | 改机厅名称和/或终端名称，像在终端上修改一样同步 | `PATCH /api/queue-management/terminal-names` |
| `SET_TERMINAL_SIZE` | `{size_level}`，0 到终端级数减 1 | `TerminalSizePreference.set(level)` | `PATCH /api/queue-management/terminal-size` |
| `CHECK_FOR_UPDATE` | `{}` | 立即检查更新；有新版本时显示与平时相同的提示，不自动安装 | `POST /api/queue-management/terminal-update-check` |
| `CREATE_PLAYER_PROFILE` | `{profile_id, nickname, gender, default_preference, qq_number, qq_visibility?}`，`profile_id` 由服务端生成 UUID；`qq_number` 必填（与终端“创建玩家资料”相同，缺少时服务端和终端都拒绝：“请输入 QQ 号。”，2026-12-14 起） | 按终端“创建玩家资料”的规则创建；QQ 号已属于其他资料时拒绝，原因写明 | `POST /api/queue-management/profiles` |
| `UPDATE_PLAYER_PROFILE`（已有） | 新增可选的 `qq_number`（不能清除：终端的玩家资料要求填写 QQ 号；资料原来没有 QQ 号时可以不填） | 改 QQ 号，规则同终端；冲突时拒绝 | `PATCH /api/queue-management/profiles/<id>` 新增 `qq_number` |
| `UNBIND_PLAYER_ACCOUNT` | `{profile_id}` | 按终端现有的解除绑定做；执行后服务端在回报处作废该账户的会话 | `POST /api/queue-management/profiles/<id>/unbind-account` |
| （只在服务端） | — | — | `POST /api/queue-management/profiles/<id>/sign-out-everywhere`：作废该玩家账户的全部网页端、移动端会话，返回 `{"ok": true, "revoked_count": N}` |
| `MANAGEMENT_QUEUE_ACTION`（已有）加动作 `BATCH_CREATE_TEMPORARY_REGISTRATIONS` | `{machine_id, count}`，1 到这台机台还能创建的份数 | 与终端“批量创建登记”相同：一次创建，昵称随机生成（与终端相同），不会只创建一半 | `POST /api/queue-management/terminal-actions`，请求体与其他队列动作相同（`expected_*`、`registration_ids: []`、`reason`），另加 `count` |
| `ROLLBACK_PREVIEW` | `{queue_id, event_id}` | 只读：算出回溯后的变化，放进 `result_payload`（见第六章），不改队列 | `POST /api/queue-management/rollback-previews` |
| `ROLLBACK_APPLY` | `{queue_id, event_id, expected_latest_event_id}` | 核对后回溯（见第六章） | `POST /api/queue-management/rollbacks` |

- 发出这些命令的接口都按第一章写来源，返回命令编号。客户端照现有方式（`GET /api/queue-management/commands/<id>`）等待结果。
- 终端不认识的命令类型照旧拒绝，原因写“现场终端版本过旧，请先更新现场终端。”。

## 六、回溯排队状态（方案第六章）

### 终端保存什么

- 终端每追加一条与排队有关的日志，就记下追加之后的完整排队状态。格式用 `LocalQueueStateRepository.encodeState`，以日志编号为键，存在终端本机，重启后仍在。
- 只保存当前队列、本次开启登记排队之后的状态。关闭登记排队、开始新队列时全部删除。
- 总数超过 500 条时删去最早的。界面上不写这个上限。

### 终端上报

终端在上传中另加私有的：

```json
"rollback": {"queue_id": "…", "available_since": 0, "latest_event_id": "…"}
```

- `available_since` 是保存的最早一条状态对应的日志时间。没有保存的状态时为 null。
- 服务端单独存放，概览原样加 `rollback`。
- 管理端把本队列中时间不早于 `available_since` 的日志标为可以回溯（显示“›”）。

### `ROLLBACK_PREVIEW` 的结果

终端拒绝的原因：

- 登记排队未开启：“登记排队未开启，无法回溯。”
- 这条日志没有保存当时的状态：“现场终端没有保存这项操作时的排队状态，无法回溯。”
- 队列不一致：“现场终端已开始新的队列，无法回溯。”

执行成功时 `result_payload` 为：

```json
{
  "event_id": "…", "event_time": 0, "event_title": "登记已创建", "event_source": "ON_SITE_TERMINAL",
  "latest_event_id": "…",
  "undone": [{"event_id": "…", "time": 0, "title": "登记已移除", "subject": "“阿杰”", "source": "MANAGEMENT_APP", "machine_name": "左侧·机台 A"}],
  "changes": [{"registration_id": "…", "name": "机台甲玩家", "kind": "TO_PLAYING", "text": "回到游玩位置 A"}],
  "kept_after": [{"registration_id": "…", "name": "Kai", "machine_name": "左侧·机台 A"}],
  "not_restored": [{"name": "…", "reason": "这份登记因未签到已被自动移除，本次回溯不会将其恢复。"}]
}
```

- `kind` 取值：`RESTORED`（恢复登记）、`TO_PLAYING`、`FROM_PLAYING`、`MOVED`（位置变化）、`STATE`（暂缓一次、轮空、暂时离开、签到、固定组合、游玩偏好等变化）。
- `text` 由终端写好，例如“游玩位置 A → 位置 A1”“恢复登记·位置 A4”“不再暂缓一次”。
- `undone` 按时间从新到旧排列，最多 50 条，超出时另给 `undone_more`（数量）。

### `ROLLBACK_APPLY`

终端执行前核对：

1. 登记排队开启。
2. 当前队列编号等于 `queue_id`。
3. 最新一条日志编号等于 `expected_latest_event_id`。否则拒绝：“排队状态在确认期间有新的变动，本次回溯未执行。请重新查看回溯后的变化。”
4. 保存的状态还在。

通过后：

- 恢复到该日志之后的状态。机台是否停止使用和登记排队开关不变。因未签到而自动移除的登记不恢复。
- 已游玩时间恢复为当时的时间，回溯跨过终端重启后的“上次队列已恢复”时也一样（终端恢复队列时本来就保留已游玩时间；维护者 2026-12-14：“保留当时的时间”）。只有此后机台停止又恢复、或机台状态与当时不同的机台，从回溯时重新计时，与恢复机台时相同。已游玩时间改变的玩家在回溯后的变化中列出“已游玩时间改为从 HH:MM 起计算”。
- 回溯点之后创建、现在仍在的登记，按创建顺序接在所在机台等待顺序的最后（决定 7 甲）。
- 追加日志“排队状态已回溯”，内容为“已回溯到 HH:MM 的排队状态，撤回此后的 N 项操作。”，事件类型 `QUEUE_RESTORED`，来源按第一章。
- 位置或状态有变化的玩家按现有通知方式收到“排队状态已由管理端回溯到 HH:MM，这份登记当前在{位置}。”。
- 回报 `APPLIED`，`detail` 写“排队状态已回溯到 HH:MM。”。

## 七、网页端管理端的通知（决定 6）

- 新表 `management_push_subscription`：`(session_id_hash, endpoint, p256dh, auth, terminal_offline, command_failed, created_at)`。与玩家的订阅分开存放；退出登录或凭证过期时删除。
- 接口（都要带校验码）：
  - `PUT /api/queue-management/push-subscription`：`{subscription, terminal_offline, command_failed}`，新建或更新。
  - `DELETE /api/queue-management/push-subscription`。
  - `GET` 返回当前的开关状态。
  - VAPID 公钥沿用网页端已有的接口。
- **现场终端离线**：服务端定时检查（与第四章的离线判断相同），终端在线和离线之间切换时，给开启了这一项的订阅各发一次。
  - 离线：标题“现场终端离线”，正文“现场终端已与服务器断开连接，排队状态暂时不会更新。”
  - 恢复：标题“现场终端已恢复连接”，正文“现场终端已重新连接服务器。”
- **操作未执行**：命令变为 `REJECTED`（终端拒绝或超时）、且 `management_session_id` 对应的凭证开启了这一项时，给该凭证的订阅发：标题“操作未执行”，正文“{title}·{subject}：{原因}”。测试同步中查看测试数据时发出的命令（1.4.0 起）在测试副本中，同样只发给发出它的凭证，标题为“操作未执行（测试同步）”。

## 八、操作日志（方案第三章甲组：往日日志、终端本机记录）

- **往日**：`GET /api/queue-management/logs` 新增参数 `date=YYYY-MM-DD`（机厅时区），列出那一天所有队列的日志，不论属于哪个队列编号；带 `date` 时不带 `queue_id`；不带 `date` 时照旧列出当前队列。服务端保留 30 天内的日志（现在按每个队列的条数上限删除，改为再加上按天数删除），概览加 `log_dates`：有日志的日期，新的在前，最多 30 个。
- **终端本机记录**：终端把设置修改、玩家资料修改和系统记录另放在上传里的 `private_events`（格式与 `events` 相同，另加 `kind`：`SETTINGS`／`PLAYER_PROFILE`／`SYSTEM`）。
  - 服务端存进 `queue_event`，加列 `visibility = 'MANAGEMENT'`。
  - 公开的日志接口和玩家的通知都不读这些条目。
  - 标题和内容不得含 QQ 号、密码等联系方式和凭证，终端上传前去掉。
- **来源筛选**：不为本机记录另加筛选项。本机记录的来源是现场终端或系统自动，按原有来源筛选即可。

## 九、各端分工与测试

- **服务端**：第一至八章的接口、表和迁移；`test_app.py` 为每条规则写测试。重点：撤销与领取同时发生、登录过期、校验码、限速、只读命令不进列表、回报 `result_payload` 的大小限制、公开日志不含 `MANAGEMENT` 条目、往日日志的日期边界。
- **现场终端**：第一章的来源，第四章的上报，第五章的执行，第六章的保存、预览和回溯，第八章的本机记录；单元测试覆盖回溯的各种情况（之后新建的登记、因未签到而移除的、固定组合、两台机台之间的安排、核对失败）。
- **管理端应用、网页端管理端**：界面按示意图（`management-additions-2026-12.html` A1～A3、B1～B6、C1～C7，`management-rollback-2026-12.html` R1～R6）。

## 管理端应用实现时补充的约定（2026-12-14）

- 撤销、退出登录等请求被拒绝时，错误响应带 `code`（例如 `COMMAND_ALREADY_CLAIMED`），管理端按 `code` 判断，按 `error` 显示。
- 修改 QQ 号：`PATCH /api/queue-management/profiles/<id>` 只发生了变化的字段 `{qq_number?, qq_visibility?}`。绑定了玩家账户的资料，终端照现有规则拒绝修改 QQ 号（“这份资料已绑定玩家账户，QQ 只能在玩家账户中修改。”），管理端把 QQ 号设为不可编辑，显示范围仍可修改。

## 服务端实现时的调整（2026-12-14）

服务端（`cloud-server/app.py`）按第一至八章实现，以下几处与上文不同或上文没有写到，各端以此为准。

1. **终端名称最长 24 字**：`UPDATE_VENUE_NAMES` 的 `terminal_name` 为 1–24 字（终端上传时服务端只接受 24 字以内的终端名称，更长的名称会让之后的每次同步失败）；`venue_name` 为 1–40 字（功能审查后由 30 字改为 40 字，见文末）。超出时 400“终端名称必须为 1 至 24 个字符。”／“机厅名称必须为 1 至 40 个字符。”。管理端的名称上限对终端名称要用 24。
2. **旧终端先拒绝**：旧终端把不认识的命令丢掉、不回报，管理端会白等 10 分钟。所以第五章的新命令、批量创建临时登记和修改 QQ 号，只在终端最近一次上传带有 `terminal_status` 时接受，否则 409 `TERMINAL_NOT_UPDATED`“现场终端尚未更新，暂不能使用这项操作。”；回溯另要求上传带 `rollback`。概览 `capabilities` 新增：`COMMAND_QUEUE`、`VENUE_NAMES_EDIT`、`TERMINAL_SIZE_EDIT`、`TERMINAL_UPDATE_CHECK`、`PROFILE_CREATE`、`PROFILE_QQ_EDIT`、`PLAYER_ACCOUNT_UNBIND`、`BATCH_TEMPORARY_REGISTRATIONS`、`QUEUE_ROLLBACK`（按上面的条件）和 `PLAYER_ACCOUNT_SIGN_OUT`（总为真）。
3. **界面大小的级数**：`terminal_status` 可另带 `size_level_count`（终端界面大小的级数）。带了时服务端拒绝超出的 `size_level`（400“界面大小无效。”），没带时只检查 0–50。概览的 `terminal_status` 也带这一项。
4. **`UPDATE_PLAYER_PROFILE` 的 `qq_number`**：管理端发出的命令里写资料应有的 QQ 号（没改时是原号码；资料已有 QQ 号时不能改为空，服务端（400）和终端都拒绝：“请输入 QQ 号。”；资料原来没有 QQ 号时可以不带或带空值，载荷中为空字符串，2026-12-14 起），终端与原号码比较判断是否修改。服务端先拒绝：已绑定玩家账户（409“这份资料已绑定玩家账户，QQ 只能在玩家账户中修改。”）、号码已属于其他资料（409“这个 QQ 已绑定另一份玩家资料。”，与终端同句）。
5. **撤销与领取**：`terminal_command` 新列 `first_claimed_at` 记第一次领取的时间，接管或租约到期清空 `claimed_at` 后仍保留。撤销的条件和列表的 `CLAIMED` 都按它判断，对应上文“重新交给终端的仍算 `CLAIMED`，不能撤销”。撤销成功时返回与列表相同的 Command，另带 `ok`、`status`；已完成时 409 `COMMAND_FINISHED` 的 `error` 为“这项操作已经处理完毕，无法撤销。”。
6. **命令列表**：Command 另带 `status`（原始状态）。`source_label` 无法判断时为“其他来源”。`subject` 中的位置按登记所在机台自己的等待顺序编号（位置 A1），不计入另一机台的预览。新命令的 `title`：保存机厅与终端名称、保存界面大小、让现场终端检查更新、创建玩家资料、解除玩家账户绑定、回溯排队状态（`subject` 为“撤回 N 项操作”，N 是服务端日志中该条之后的操作数）、创建 N 份临时登记。
7. **登录**：`GET /session` 没有 Cookie 时 401 `MANAGEMENT_LOGIN_REQUIRED`“请先登录管理端。”；凭证无效或过期时 401 `MANAGEMENT_SESSION_EXPIRED`“登录已过期，请重新登录。”，并清除 Cookie；校验码不符时 403 `CSRF_TOKEN_INVALID`。第 5 次失败仍回 401，此后 15 分钟内回 429 `AUTH_RATE_LIMITED`（带 `retry_after` 秒）。成功的响应带 `ok: true`，`expires_at` 为毫秒。更换管理令牌后，原有的网页端登录全部失效（凭证表另存 `token_check`，不存令牌本身）。
8. **通知订阅**：`/push-subscription` 只供网页端管理端（Cookie 登录）使用，用令牌访问时 403 `MANAGEMENT_WEB_ONLY`“只有网页端管理端可以开启这项通知。”；服务端未配置推送时 `PUT` 回 503 `PUSH_NOT_CONFIGURED`。`GET` 返回 `{subscribed, endpoint, terminal_offline, command_failed, push_configured}`。每个登录凭证一个订阅，同一浏览器换了凭证时旧的删除。推送内容为 JSON `{title, body, kind, command_id, url, sent_at}`，`kind` 为 `TERMINAL_OFFLINE`／`TERMINAL_ONLINE`／`COMMAND_FAILED`，`url` 是公开网页端的 `/manage/`。“操作未执行”在终端拒绝时立即发出，超时的由定时检查发出，每条命令只发一次；没有对象时正文为“{title}：{原因}”；回溯的读取（`ROLLBACK_PREVIEW`）被拒绝或超时都不发。两种通知只发给用当前管理令牌登录的浏览器；更换管理令牌后，定时检查删除旧令牌的登录和它们的订阅。
9. **退出登录与解除绑定**：`sign-out-everywhere` 返回 `{"ok": true, "profile_id", "revoked_count", "detail"}`；资料未绑定玩家账户时 409“这份玩家资料尚未绑定玩家账户。”（`unbind-account` 相同）。终端对 `UNBIND_PLAYER_ACCOUNT` 回报 `APPLIED` 时，服务端作废该账户、全部会话和推送订阅，并把服务端的资料标为未绑定。
10. **日志**：带 `date` 时不看 `queue_id`；管理端日志接口的每条日志另带 `queue_id`、`visibility`、`kind`（公开日志接口不带，也不认 `date`）。服务端旧版本留下的测试数据（队列编号以 `test:` 开头）不列出，也不进 `log_dates`。30 天的删除按日志的 `occurred_at`，由服务端的定时检查完成，日志的玩家通知和接收记录一并删除；上传中早于 30 天的日志（公开的和终端本机记录）不再存入，已删除的日志不会因终端再次上传而重新出现。格式正确但服务端无法计算的日期（例如 9999-12-31）回 400“date 日期超出可以查询的范围。”。
11. **`private_events`**：每条须是 `recent_events` 能接受的格式（`type` 用现有的事件类型，例如 `OTHER`），`kind` 为三种之一；读不了的条目跳过，不影响本次同步；`player_notices` 一律丢弃。每个队列另按条数上限保留（与公开日志分开计数）。
12. **回溯命令**：服务端先查：上传带 `rollback`、登记排队开启、`queue_id` 为当前队列、这条日志在当前队列中且不早于 `available_since`，不符时用第六章终端的拒绝原因；服务端没有这条日志时 404“没有找到这条操作日志。”。`expected_latest_event_id` 由终端核对，服务端不核对（服务端看到的可能比终端旧）。同一时间只能有一项等待中的同类命令（第五章的名称、界面大小、检查更新也一样，409“已有一项相同的操作正在等待现场终端处理。”）；回溯的读取例外，见文末。读取即使已被终端领取也可以撤销（`POST /commands/<id>/cancel`）。终端关闭“与服务端同步”时，等待中的新命令（第五章各命令、`ROLLBACK_PREVIEW`、`ROLLBACK_APPLY`）与原有命令一样立即以“与服务端同步已关闭，这次操作没有执行。”拒绝。
13. **离线记录**：按终端的最后一次联系（任何请求）判断，与概览原有的 `terminal.online`（按最后一次成功上传）分开。`today_offline` 列出与今天有重叠的离线记录（`from` 可能早于今天零点），`today_offline_minutes` 只计今天的部分，向上取整。离线期间无人检查、终端回来时才发现的离线也记下，但不发通知。服务进程启动后 90 秒内开始的离线记录不发“离线”（这段离线是服务端自己停机造成的），结束时也不发“恢复”；发过“离线”的记录（`notified = 1`）结束时一定发“恢复”，不论离服务进程启动多久。
14. **`CREATE_PLAYER_PROFILE`**：`qq_visibility` 缺省为 `TERMINAL_ONLY`。（原写“没有 QQ 号时载荷不带 `qq_number`”，2026-12-14 改为 QQ 号必填，见第五章；缺少或为空时服务端 400“请输入 QQ 号。”。）同昵称或同 QQ 的创建正在等待时 409“同一名玩家的玩家资料正在等待现场终端创建。”；连同等待中的创建达到 500 份时 409“玩家资料已达到 500 份的上限，请先删除不再使用的玩家资料。”。
15. **批量创建临时登记**：`count` 只能用于这个动作（其他动作带了 400“只有批量创建临时登记可以指定份数。”），不能同时带登记、名称或玩家资料。服务端按最新排队数据拒绝：登记排队未开启、机台停止使用、已有 20 份登记、超出还能创建的份数（409“{机台名称} 最多还能创建 N 份登记。”）。
16. **定时检查与配置**：每个服务进程有一个后台线程，每 `QUEUE_MANAGEMENT_CHECK_INTERVAL_SECONDS` 秒（默认 15，0 为不运行）检查离线、超时命令的通知、过期的登录和 30 天前的日志；读概览、命令列表时也顺带检查离线。网页端登录 Cookie 的 Secure 由 `QUEUE_MANAGEMENT_COOKIE_SECURE` 控制（默认同 `QUEUE_PLAYER_COOKIE_SECURE`）。日志保留时间由 `QUEUE_LOG_RETENTION_SECONDS` 控制（默认 30 天，0 为不删除）。服务启动时，正在进行的测试同步所用的数据库副本按与正式数据库相同的方式升级。

## 功能审查后的调整（2026-12-14）

- **机厅名称最长 40 字**：终端（`MAX_VENUE_NAME_CHARACTERS`）和服务端的上传本来就接受 40 字，第五章和“服务端实现时的调整”第 1 条写的 30 字改为 40 字；终端名称仍为 24 字。名称页只校验改动了的那一项。
- **“今天”的日志**：管理端的日志默认读 `date=今天`（当天所有队列），不再只读当前队列；`log_dates` 里的今天也列出。能回溯的条目：属于当前队列（条目的 `queue_id`）、公开条目、时间不早于 `available_since`，不论在哪一天的列表里。
- **终端本机记录只存一次**：服务端存 `private_events` 时，同一个 `event_id` 已经存过（不论在哪个队列下）就跳过，避免新队列开始后重复出现。
- **回溯的读取**：只读的 `ROLLBACK_PREVIEW` 不再因“已有一项相同的操作正在等待”而拒绝：新的读取把还没有结果的旧读取标为 `CANCELLED`（读取不改变排队状态，旧的结果作废即可）。管理端放弃等待或关闭弹窗时，也撤销自己发出的读取。
- **终端尚未更新时**：管理端按概览的 `capabilities` 决定新功能是否可用，不可用时置灰并说明“现场终端尚未更新，暂不能使用这项操作。”。
- **管理端修改账户设置**（服务端实现）：终端对管理端的 `UPDATE_PLAYER_PROFILE` 回报 `APPLIED` 时，服务端只写回这次请求实际修改的“允许现场终端编辑资料”“公开到访的机厅”，不会用命令发出时的旧值覆盖玩家在此期间于玩家账户中的修改。
