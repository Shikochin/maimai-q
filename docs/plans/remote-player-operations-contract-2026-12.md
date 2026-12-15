# 玩家操作现场队列与终端操作前扫码认证：各端接口约定（实现用）

> **1.4.1 起**：这项功能改名为“使用移动设备操作队列”（开关“允许使用移动设备操作队列”；移动设备统称网页端和移动端，维护者 2026-12-15）。1.4.1 修正了扫码不能确认的问题，并开放了单独操作一份登记和补入至游玩位置；接口的变化见 [`../cloud-queue-sync.md`](../cloud-queue-sync.md) “1.4.1 的变化”，文案见 [`../copywriting-guide.md`](../copywriting-guide.md) “使用移动设备操作队列”一节。本文件保留 1.4.0 时的写法。

2026-12-14 起草，1.4.0 第 4 项。规则和画面以已定方案为准，本文件只定各端之间的接口、字段和分工，不改规则：

- 规则：[`remote-player-operations-2026-12.md`](remote-player-operations-2026-12.md)（下称“方案”）。句子见方案第七章，逐字使用。
- 示意图：`tmp/claude-work/ui-review/remote-operations-2026-12.html`，截图 `tmp/claude-work/ui-review/remote-operations/shots/m0.png`–`m8.png`（P1–P13 移动端，W1–W5 网页端，终端横幅，M1–M5 管理端）；网页端另有 `remote-operations/web/W1.jpg`–`W5.jpg`。
- 终端操作前扫码认证：路线图“1.1.0 之后 · 终端操作前扫码认证”，示意图 `docs/mockups/scan-check-in-mockup.html` 第三部分。

字段名一律 snake_case（JSON），时间一律毫秒（服务端库内仍用秒）。

---

## 甲、玩家操作现场队列

### 一、服务端保存的设置和名单（服务端自己保存，不经终端）

这项功能的开关、有效时间和名单只在服务端起作用（命令由服务端放行），所以由服务端保存，不放进终端设置。测试同步期间与其他服务端数据一样进入测试副本。

- 表 `player_queue_action_settings`（单行 id = 1）：`enabled`（默认 0，管理员开启后才可用）、`validity`、`revision`（每次保存加一）、`updated_at`。
- `validity` 取值：`HOURS_1`、`HOURS_2`（默认）、`HOURS_3`、`HOURS_5`、`TODAY`、`UNLIMITED`。
- 表 `player_queue_action_block`（不允许操作的玩家）：`profile_scope_id`、`profile_id`、`added_at`，主键前两列。玩家资料被删除时一并删除。

### 二、管理端接口（管理端应用和网页端管理端共用，鉴权与现有 `/api/queue-management/*` 相同）

1. `GET /api/queue-management/player-queue-actions` →
   ```json
   {"enabled": false, "validity": "HOURS_2", "revision": 3,
    "terminal_supported": true,
    "blocked": [{"profile_id": "…", "nickname": "北川", "qq_number": "…", "avatar": …, "added_at": 1765700000000}]}
   ```
   `terminal_supported` 为现场终端是否上报 `player_queue_actions_supported`（见第四节）；为 false 时管理端仍可保存，设置页最上方提示“现场终端尚未更新，暂不能使用这项操作。”（沿用现有句子）。`blocked` 每项的头像等字段沿用管理端玩家资料列表里同名字段的形状。
2. `PUT /api/queue-management/player-queue-actions`：`{"expected_revision": 3, "enabled": true, "validity": "HOURS_2"}` → 新的完整对象（同上）。`expected_revision` 不符时 409，`code: "SETTINGS_CHANGED"`，句子“设置已经更新，请刷新后重试。”。
3. `PUT /api/queue-management/player-queue-actions/blocked/<profile_id>`：加入名单；`DELETE` 同一路径：移出名单。都是幂等的，返回新的完整对象。玩家资料不存在时 404。
4. 管理端概览 `GET /api/queue-management/overview` 增加 `player_queue_actions: {"enabled", "validity", "terminal_supported"}`，供设置页“玩家操作现场队列”一行显示状态。
5. 管理端玩家资料（列表和详情里每份资料）增加 `player_queue_actions_blocked: bool`。

### 三、谁可以操作：服务端的判断

对已登录玩家账户（`account.profile_id`），在当前队列（`queue_snapshot` 那一份）里：

1. **registration**：这份资料此刻在队列中的登记（任何机台、等待或游玩），从 `queue_private_contact` 和快照找到。线上登记待签到（`online_registration_pending_check_in`）不算。
2. **available**（显示入口）= 设置 `enabled` 且 终端上报 `player_queue_actions_supported` 且 快照 `website_remote_enabled` 且 有第 1 条的登记。否则不显示任何入口。
3. **allowed**（可以发出）与原因 `reason`，按这个顺序取第一个：
   - `BLOCKED`：在名单中 →“管理员已停用这个账户操作现场队列的功能。”
   - `TERMINAL_OFFLINE`：终端离线（`player_terminal_online` 为假）→“现场终端离线，暂不能操作现场队列。”
   - `ON_SITE_CONFIRMATION_REQUIRED`：`validity` 不是 `UNLIMITED`，并且没有有效的在现场确认 → 提示标题“在现场扫码后可以操作”、正文“扫描现场终端上的二维码后，可以操作现场队列。”
4. **在现场确认的时间** `confirmed_at`（这份登记的，取最大值）：
   - 终端上报的这份登记的 `on_site_confirmed_at`（见第四节）；
   - 服务端自己记下的扫码确认（表 `player_on_site_confirmation`：`queue_id`（队列存储编号）、`registration_id`、`confirmed_at`），只算晚于终端上报的 `on_site_confirmation_voided_at` 的。
   服务端在这些时候写这张表：
   - 已登录玩家扫描当前的现场二维码（`POST /api/queue-mobile/on-site`），这名玩家在队列中已有（已签到或现场的）登记时，记下这份登记（第五节）；
   - 扫码签到发出 CHECK_IN（`create_on_site_check_in_command`）时，记下那份登记；
   - 扫码加入的命令被终端执行、得到 `result_registration_id` 时，按扫码时间记下那份登记。
   写入时顺带删除 `confirmed_at` 早于 48 小时前的行（最长的“当天”有效期不超过 24 小时，更早的确认不再起作用）。
5. **有效期**：`HOURS_n` 为 `confirmed_at + n 小时`；`TODAY` 为当天营业结束（终端上报的营业时间；没有设置营业时间时，为服务端营业日的结束，即场馆时区的次日 0 点），并且 `confirmed_at` 不早于当天营业开始；`UNLIMITED` 不检查。

### 四、终端上报的新内容（队列快照）

- 快照顶层：`player_queue_actions_supported: true`、`operation_confirmation_supported: true`（终端能力标记；旧终端没有，服务端按 false 处理）。
- 私有上报 `private_player_contacts` 每项增加两个可选字段：
  - `on_site_confirmed_at`：这份登记最近一次由终端得知的在现场确认的时间；
  - `on_site_confirmation_voided_at`：这份登记最近一次被记为未到场的时间。
  服务端存在 `queue_private_contact` 新增的两列里。
- 终端在这些时候把 `on_site_confirmed_at` 设为当时（方案 2.2）：
  - 在终端上用玩家资料创建这份登记（加入排队、玩家资料库、批量创建）；
  - 由现场二维码加入（`MOBILE_DEVICE_REGISTRATION` 命令）创建这份登记；
  - 终端为这份线上登记签到（“已到场”，以及扫码签到的 CHECK_IN 命令）；
  - **正常游玩一轮**：这份登记所在的游玩位置这一轮被结束、登记回到等待顺序，并且结束这一轮的是现场终端本身，或其他玩家的远程操作（`PLAYER_QUEUE_ACTION` 且操作者不是这份登记的资料）。下面几种不算：本人远程结束的、被记为未到场的、撤回至等待顺序的、管理端结束的。
- 被记为未到场时：`on_site_confirmed_at` 清空，`on_site_confirmation_voided_at` 设为当时。退出、被移除后登记不再存在，确认随之作废。

### 五、玩家端读到的状态

1. `GET /api/player-account/queue` 的 `queue` 增加：
   ```json
   "player_queue_actions": {
     "available": true,
     "allowed": false,
     "reason": "ON_SITE_CONFIRMATION_REQUIRED",
     "reason_text": "扫描现场终端上的二维码后，可以操作现场队列。",
     "confirmed_until": null,
     "operator_name": "北川",
     "registration_id": "…"
   },
   "terminal_offline_since": null,
   "terminal_offline_notice": false,
   "server_time": 1765700000000
   ```
   - `available` 为 false 时其余字段可省略，客户端不显示任何入口。
   - `confirmed_until`：有效确认到期的时间（毫秒）；`UNLIMITED` 或没有确认时为 null。
   - `operator_name`：这名玩家的资料昵称，用于“操作日志会写明由“北川”操作。”。
   - `registration_id`：本人那份登记，客户端用来判断“本人登记所在的位置”。
   - `terminal_offline_since`：终端离线时为最后一次联系的时间，否则 null。`terminal_offline_notice`：此刻是否在“登记排队开启、营业时间内”（第八节的条件），移动端据此决定是否发本机通知。`server_time`：服务端回答时的时间（毫秒），移动端用它与 `terminal_offline_since` 计算离线了多久，不受手机时钟影响（审查后补充，2026-12-15）。
2. `POST /api/queue-mobile/on-site`：新客户端在请求里加 `"accepts_on_site_confirmed": true`。已登录、这份资料在队列中已有已签到或现场登记、二维码有效时，服务端记下在现场确认，并回答
   `{"kind": "ON_SITE_CONFIRMED", "registration_id": "…", "machine_id": "A"}`（200）。只有记下确认后这名玩家此刻可以操作（第三节 `allowed` 为真）时才这样回答；功能未开启、在名单中、终端尚未上报能力标记等情况下，与不带这个字段的旧客户端一样，照旧得到原来的回答（服务端也照样记下确认）。待签到的线上登记仍按现有规则直接签到。
   移动端和网页端收到 `ON_SITE_CONFIRMED` 后回到排队页，横幅标题“已在现场确认”，正文“现在可以操作现场队列。”（新增句子，绿色成功样式）。

### 六、玩家发出操作

`POST /api/player-account/queue-actions`（需登录和 CSRF，与 `/queue-commands` 相同）：

```json
{
  "request_id": "uuid",
  "action": "FINISH_ROUND",
  "machine_id": "A",
  "expected_queue_id": "…",
  "expected_queue_revision": 12,
  "expected_machine_configuration_revision": 3,
  "expected_machine_stable_id": "…",
  "expected_playing_registration_ids": ["…"],
  "expected_waiting_positions": [["…"], ["…", "…"]],
  "registration_ids": [],
  "no_show_resolution": "MOVE_TO_TAIL"
}
```

- `action` 只有七个：`FINISH_ROUND`、`REMOVE_CURRENT_ROUND_AND_START_NEXT`、`END_ROUND_ONLY`（结束本轮的三种）、`MARK_NO_SHOW`、`REMOVE_REGISTRATIONS`、`ADVANCE_TO_WAITING_POSITION`、`RETURN_PLAYING_TO_WAITING_FRONT`。字段含义与管理端 `MANAGEMENT_QUEUE_ACTION` 完全相同（客户端照管理端的请求组装）；`no_show_resolution` 只用于 `MARK_NO_SHOW`，取值同 `NO_SHOW_RESOLUTIONS`。
- `registration_ids`：结束本轮三种为空；其余四种为所选位置的全部登记（游玩位置或一个等待位置）。
- 服务端检查，按顺序：
  1. 未登录 401 `ACCOUNT_LOGIN_REQUIRED`；CSRF。
  2. 字段校验 400。
  3. 频率：这个账户 600 秒内已创建 6 条 `PLAYER_QUEUE_ACTION` → 429 `RATE_LIMITED`“请求过于频繁，请稍后再试。”
  4. 第三节：`available` 为假 → 403 `PLAYER_QUEUE_ACTIONS_UNAVAILABLE`“当前不能操作现场队列，请刷新后查看。”；`allowed` 为假 → 403（离线为 503），`code` 为 `reason`，`error` 为对应句子。
  5. 队列和位置核对（与管理端相同的字段）不符 → 409 `QUEUE_CONTEXT_CHANGED`“现场队列已经更新，请刷新后重试。”
  6. 结束本轮三种：游玩位置为空 → 409 同第 5 条的句子；`playing_started_at` 已知且这一轮开始不满 180 秒 → 409 `ROUND_JUST_STARTED`“这一轮刚刚开始，请稍后再结束本轮。”
  7. `REMOVE_REGISTRATIONS` 包含本人的登记，或 `REMOVE_CURRENT_ROUND_AND_START_NEXT` 时本人的登记在这台机台的游玩位置 → 409 `OWN_REGISTRATION`“移除本人的登记，请使用“退出排队”。”（`FINISH_ROUND`、`END_ROUND_ONLY` 结束本人的这一轮照常可以。）
  8. `MARK_NO_SHOW` 的位置包含本人的登记 → 409 `OWN_NO_SHOW`“这个位置中有本人的登记，不能记录为未到场。”（新增句子）
  9. `ADVANCE_TO_WAITING_POSITION` 的位置包含本人的登记 → 409 `OWN_POSITION`“不能推进至本人登记所在的位置；需要时，请由其他玩家或现场终端操作。”
  10. 这台机台已有等待处理的 `PLAYER_QUEUE_ACTION` 或 `MANAGEMENT_QUEUE_ACTION` → 409“这台机台已有一项操作正在等待现场终端处理，请稍后重试。”
- 通过后写入命令，类型 **`PLAYER_QUEUE_ACTION`**，`payload` 为管理端同名字段，加上：
  - `operation_source: "WEBSITE_REMOTE"`，`operation_client`（移动端会话为 `"MOBILE"`，网页端不写）；
  - `actor_profile_id`、`actor_name`（资料昵称）、`actor_registration_id`（本人登记）；
  - `queue_revision`、`machine_configuration_revision`、`machine_stable_id`（与管理端相同）。
  回答 202 与管理端相同（`serialize_command`）。
- **30 秒作废**：`PLAYER_QUEUE_ACTION` 在 `claimed_at` 为空并且创建超过 30 秒时，由 `expire_pending_commands` 改为 REJECTED，`result_detail` 用“现场终端没有及时处理这项操作，操作未执行。请刷新后重试。”（新增句子）。已被终端取走的照旧按 600 秒。
- **发出后不再可以操作**：尚未被终端取走的 `PLAYER_QUEUE_ACTION`，在管理员关闭这项功能或把这名玩家加入名单时立即作废，终端取命令时（`GET /api/queue-terminal/commands`）也再检查一次（功能开启、不在名单中、玩家账户仍然存在），不符的不交给终端：改为 REJECTED，`result_source` 为 `PLAYER_QUEUE_ACTIONS_UNAVAILABLE`，`result_detail` 用第 4 条的“当前不能操作现场队列，请刷新后查看。”。已被终端取走的可能已经执行，照旧交由终端处理。
- 结果查询沿用 `GET /api/queue-online/commands/<command_id>`（玩家端现在查询本人命令的接口），要能读到本人发出的 `PLAYER_QUEUE_ACTION`。
- 终端尚未上报能力标记时服务端从不写这类命令。

### 七、终端执行

- `parseRemoteTerminalCommands` 识别 `PLAYER_QUEUE_ACTION`，转为与 `ManagementQueueActionCommand` 相同的内容再加操作者，交给 `decideManagementQueueAction` 判断；另外再拒绝：动作不在七个之内；推进的位置里有 `actor_registration_id`；结束本轮时这一轮开始不满 3 分钟。管理端专用的拒绝句子（“……请刷新管理端后再操作。”）改用“现场队列已经更新，请刷新后重试。”
- 执行后：
  - 操作日志来源为移动端或网页端（与现有 `RemoteQueueOperationCommand` 相同的映射），标题与终端自己做这项操作时相同，详情末尾加“由“北川”操作。”。日志条目增加 `actor_profile_id`、`actor_name` 两个字段，随日志上传；终端日志里昵称可以点按，打开玩家资料库里的这份资料。
  - 首页横幅：实心圆里是手机图标（`SmartphoneRoundIcon`），圆的颜色与终端自己的同一操作相同；标题与终端自己的同一操作相同；详情按方案第七章“终端横幅详情”。带“撤销本次操作”，显示 30 秒；撤销沿用终端现有规则。
  - 受影响玩家的通知：按方案第七章“玩家收到的通知”，把操作者写进正文（“‘北川’在移动端”／“‘北川’在网页端”）；新增“已按实际进度补记轮次”一条。
  - 第四节的在现场确认随之更新（本人远程结束的那一轮不算本人正常游玩一轮）。
- 服务端日志接口（管理端、网页端管理端读的）返回日志条目时带上 `actor_profile_id`、`actor_name`，管理端据此把详情里的昵称做成链接，点开是这份玩家资料。

### 八、离线通知

- **管理员**（网页端管理端的“现场终端离线”通知）：离线满 120 秒时发，标题“现场终端离线”，正文“滨海万达店的现场终端已离线 2 分钟。”（机厅名称取快照里的名称）。只在快照里登记排队开启（`registration_control_open`）、并且设置了营业时间时在营业时间内，才发。一次离线只发一次；恢复连接只发给收到过离线通知的会话（沿用现有的 `notified`）。
- **玩家（网页端）**：离线满 300 秒时，服务端给此刻在队列中有登记（不含待签到）的账户发网页推送，归入“机台和登记排队”一类（订阅开启了 `notify_venue` 才发），标题“现场终端离线”，正文“现场终端已离线 5 分钟。恢复连接前，排队状态不会更新，轮到游玩时也不会收到通知。”。条件同管理员。恢复连接时，只给收到过离线推送的订阅发“现场终端已恢复连接”／“排队状态已恢复更新。”。
- **玩家（移动端）**：应用有登记时本来每 15 秒读一次状态；`terminal_offline_since` 距今满 5 分钟且 `terminal_offline_notice` 为真时，发一条本机通知（同上文字，归入“机台和登记排队”，按应用里这一类的开关），每次离线（以 `terminal_offline_since` 区分）只发一次；恢复后，只在发过离线通知时发恢复通知。
- “机台和登记排队”一类的说明改为“所在机台停止、恢复使用，登记排队关闭，以及现场终端离线。”，终端、移动端、网页端、player-client 四处同步改。

---

## 乙、终端操作前扫码认证

### 九、玩家账户里的开关

- 玩家资料的账户设置增加 `terminal_operation_allowed`（默认 true），与 `terminal_editing_allowed` 走同一条路：`PROFILE_ACCOUNT_SETTING_FIELDS`、`GET /api/player-account`、`PATCH /api/player-account/profile`、同步到终端的玩家资料。终端上不能改。
- 网页端和移动端放在“允许现场终端编辑资料”下面：标题“允许现场终端操作登记”，说明“关闭后，在终端上更改游玩偏好、转至其他机台、延后游玩或退出排队前，须由本人扫码认证。”（示意图原句的“延后这份登记”已于 1.1.x 改名为“延后游玩”）。

### 十、终端何时要求认证

- 一份登记**要求认证**：它的玩家资料绑定了玩家账户，并且 `terminal_operation_allowed` 为 false。
- 终端能连上服务端（与服务端同步开启并且在线）时，在终端上点按这份登记的四个圆按钮（更改游玩偏好、转至其他机台、延后游玩、退出排队）之一，先认证；连不上时不认证，照常操作。
- 登记菜单四个圆按钮下方一行：“玩家已设置：在终端上操作这份登记前，须由本人扫码认证。”
- 固定组合：两份中任一份要求认证时，这项操作要求认证；两人中任一人确认即可。
- 位置菜单的“转至其他机台”：位置中有要求认证的登记、并且不是固定组合时，这一项置灰，原因“此位置中有须由本人扫码认证的登记，不能整体转出。请点按各份登记，分别转至其他机台。”；是固定组合时，先认证再转出。
- 位置菜单的“组成固定组合”**不要求认证**：组成前已有“双方已经明确同意组成固定组合。”的确认（实现时的决定，交接里写明）。
- 不要求认证的：这名玩家未到场、移除登记、补入至游玩位置、结束本轮，以及管理端的操作。

### 十一、认证的接口

1. 终端：`POST /api/queue-terminal/operation-confirmations`（终端的同步令牌鉴权，与其他 `/api/queue-terminal/*` 相同）
   ```json
   {"request_id": "uuid", "queue_id": "…", "machine_id": "A",
    "registration_ids": ["…"], "profile_ids": ["…"],
    "operation": "LEAVE_QUEUE",
    "display_name": "Rin", "position_label": "左侧·机台 A·位置 A2", "operation_label": "退出排队"}
   ```
   `operation` 取 `CHANGE_PREFERENCE`、`TRANSFER_MACHINE`、`POSTPONE`、`LEAVE_QUEUE`。`profile_ids` 为这项操作涉及的资料（固定组合为两份）。
   - 涉及的资料都没有关闭 `terminal_operation_allowed`（终端记录过时）→ 200 `{"status": "NOT_REQUIRED"}`，终端直接继续。
   - 否则 201 `{"confirmation_id": "…", "status": "PENDING", "link": "https://<网页端>/?operation_confirmation=<token>", "expires_at": …}`。`token` 为 `secrets.token_urlsafe(32)`，库里只存它的 sha256。有效 120 秒。
   - 网页端地址未配置 → 503，句子沿用现有的“服务端尚未配置网页端地址……”的写法。
2. 终端：`GET /api/queue-terminal/operation-confirmations/<confirmation_id>` → `{"status": "PENDING" | "CONFIRMED" | "EXPIRED" | "CANCELLED", "confirmed_by_name": "Rin"}`。终端每 1.5 秒读一次。
3. 终端：`POST /api/queue-terminal/operation-confirmations/<confirmation_id>/cancel`（关闭二维码时）。
4. 玩家：`GET /api/player-account/operation-confirmations/<token>` → `{"status", "operation", "operation_label", "display_name", "position_label", "expires_at", "can_confirm": true, "refusal": null}`。未登录 401 `ACCOUNT_LOGIN_REQUIRED`；没有这个 token 404“二维码无效或已过期，请在现场终端上重新操作。”。`can_confirm` 为假时 `refusal` 为“这项操作须由这份登记的玩家本人确认。”。
5. 玩家：`POST /api/player-account/operation-confirmations/<token>/confirm`（CSRF）→ `{"status": "CONFIRMED"}`；不是本人 403（同上句子）；已过期或已取消 410“二维码已过期，请在现场终端上重新操作。”；已确认过的再次确认照样回答 CONFIRMED。
- 这个链接的参数 `operation_confirmation` 加进 `QrLinks`（player-client）和网页端读链接的地方。

### 十二、各端画面（文字按示意图第三部分）

- **终端**二维码弹窗（按首页放大二维码的样子）：标题“使用移动设备扫码认证”；正文“‘Rin’未允许现场终端直接操作这份登记。请本人使用手机扫描二维码，确认后继续‘退出排队’。”（引号按终端现有写法用中文双引号）；二维码；下方“二维码将在 01:59 过期”倒计时；按钮“关闭”。确认后弹窗关闭，自动进入那项操作原来的第一步（退出排队即进入它的确认页）。过期后倒计时一行改为“二维码已过期。请关闭后重新点按“退出排队”。”。服务端在弹窗打开期间连不上：弹窗改为直接继续（不认证）。
- **网页端和移动端**确认页：标题“确认在现场终端操作”；三行“登记”“位置”“操作”；说明“确认后，请在现场终端继续操作。只对这一次操作有效。”；按钮“确认”“取消”；确认后显示“已确认”和“请在现场终端继续操作。”。未登录时先登录，登录后回到这一页。移动端的扫码页认出这种二维码时打开同一页。

---

## 丙、分工与检查

| 部分 | 负责 | 检查 |
| --- | --- | --- |
| 服务端（甲一至八、乙九和十一） | 子代理 | `cd cloud-server && .venv/bin/python -m unittest -q`，每条规则一条测试；`docs/cloud-queue-sync.md` 写新命令和接口 |
| 网页端和网页端管理端（甲五至八的网页端部分、乙九和十二） | 子代理 | `pnpm exec vite build`；`node scripts/export-player-client-fixtures.mjs --check` |
| 现场终端（甲四、七，乙十、十二） | 主会话 | testTerminalDebugUnitTest |
| ui-common、移动端、管理端应用 | 终端完成后 | testManagementDebugUnitTest、`:player-client:test` |
| 真实终端走通、独立审查 | 主会话 | 方案第九章第 6 条的清单 |
