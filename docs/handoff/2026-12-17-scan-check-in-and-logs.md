# 1.4.3 扫码签到、日志快照与发布交接

记录日期为 2026-12-16 至 2026-12-17，时间均为北京时间。对应[更新日志](../update.md)、[同步协议](../cloud-queue-sync.md)、[发布与部署说明](../deploy.md)和[总交接](2026-11-30-handoff.md)。

## 接手先看

- `v1.4.2` 指向 `b89e3d5`。原始发布包的服务端会使已登录玩家的扫码签到命令被现场终端跳过。机厅的两次同版本更新只改了部署内容，没有重写原标签。不要用原始 1.4.2 发布包覆盖已修复的服务端。
- `407e211` 恢复签到命令，`8c5beb7` 处理同步先后顺序、轮空、回执和相机，`2058166` 修复日志、资料记忆和部署检查。`a1961b3` 保留了机厅最初的两条补记。`c314c63` 为 1.4.3 的发布提交，已包含上述代码，后续从此提交往后开发即可。
- 服务端和网页端可独立更新。现场终端处理轮空次数变化、移动端从系统设置返回后检查相机权限等功能，需要安装新版应用。更新清单只说明可下载的版本。机厅设备当前安装的版本以设备“机厅与系统”为准。

## 一、扫码签到为何没有完成

原始 1.4.2 为了处理刚轮空时的状态差异，省掉了预期状态字段。`POST /api/queue-mobile/on-site` 返回 202 说明命令已入队。现场终端在读取命令时会先检查格式，缺少 `expected_position` 的扫码签到进不了执行阶段。旧服务端响应交给终端解析时读到 0 条命令。1.4.1、1.4.2 的相关解析和判定逻辑一致。只补 `WAITING` 仍缺少其余必需状态。

`cloud-server/app.py` 中 `expected_registration_state` 统一提供登记的预期状态，扫码签到、绑定后自动签到、管理端和玩家账户操作共用。扫码的 `QUEUE_OPERATION` 应带有 `operation=CHECK_IN`、`operation_source=WEBSITE_REMOTE`、`on_site=true` 和 `profile_identity_verified=true`。移动端还带 `operation_client=MOBILE`。

| 字段 | 签到时的值和用途 |
| --- | --- |
| `expected_position` | `WAITING`，仍在等待顺序中 |
| `expected_fixed_pair_id` | 当前固定组合编号，无组合时发送 `null` |
| `expected_absence_status` | 上传时的延后游玩状态 |
| `expected_temporary_away_skipped_turns` | 上传时的轮空次数，默认 0 |
| `expected_pending_check_in` | `true`，这份线上登记仍待签到 |

**保留的校验**  `RemoteQueueOperations.kt` 只允许玩家本人已核验的扫码签到跨过轮空次数增加这一项变化，限同一份仍待签到、当前没有延后游玩的登记。机台、位置、登记、组合及其他状态仍要匹配。管理端代签到维持原有检查。已完成的操作再次送达不会重复签到。

**同步和重试**  刚加入排队时，队列快照和 `JOIN_QUEUE` 回执都可能先到。`open_on_site_code_once` 会等另一项同步，超时后以 `REGISTRATION_SYNCING` 提示客户端沿用请求编号重试。扫码和绑定后自动签到先处理过期命令。已提交的旧命令没有批量重写或补签。默认命令领取租期 15 秒，有效期 600 秒，现场值以配置为准。发现历史超时时先看登记当前状态，仍待签到再扫当前二维码。

**同一机厅的机台和测试副本**  按登记所在机台检查是否停止使用，允许扫同一终端上其他机台的有效二维码。关闭同步或实际机台停止使用时不发签到命令。测试副本对玩家可见时仍只认测试终端的二维码。测试期间读写均留在副本。

**网页端和移动端**  `onSiteCheckIn.js` 与 `OnSiteCode.kt` 约每 1.5 秒读一次，最多 40 次，约一分钟，最后一次网络请求可能再占用请求超时时间。`APPLIED` 表示已完成，`REJECTED` 和 `CANCELLED` 显示原因。仅最后一次读到 `PENDING` 时提示等待。401、404 或到时仍无法读到有效结果时提示无法确认。扫码页切到后台、退出或重启相机后，旧预览和识别结果失效。移动端取消轮询中的多层网络重试，`ScanScreen.kt` 在从系统设置返回时重新检查权限。

## 二、操作日志和玩家资料记忆

线上复现时，公开列表最近 10 条均有 `has_layout=true`。详情返回 200，内容却是网页首页。机厅与原示例均只给列表配置了精确匹配。服务端本身已实现详情，客户端需要另取 `log.layout`。新增的三组规则覆盖了回归测试在旧示例中发现的全部 6 条遗漏路径。

| 规则 | 对应接口和核对方法 |
| --- | --- |
| `location ^~ /api/queue-logs/` | 日志详情。对列表中有画面的公开记录带上 `queue_id` 获取详情，检查 `log.layout.machines` 和各位置。子记录可用主记录画面。旧终端确实未保存画面时允许为 `null` |
| `location = /api/player-profile-memory` | 记住、读取或取消记住资料。无凭据读取应返回 401 和 JSON |
| `location ^~ /api/player-profile-memory/` | 本人登记、状态、推送订阅及订阅状态。无凭据读取 `status` 应返回 401 和 JSON |

- 滨海万达店已补齐三组转发规则。前后 `nginx -t` 通过，平滑重载后服务为 active。服务端接口授权、Cookie 与 CSRF 校验均保留。未修改其他站点的代理规则。旧示例的机厅按[部署说明](../deploy.md)检查，部署包不会自动写入 Nginx。
- 源站先恢复 JSON，部分公网旧地址还有带 `Age` 的 HTML。网页端 `fetchApiResponse.js` 对命中旧页面的 GET 只重读一次，保留原查询参数和超时信号。POST、DELETE 不会自动重复。资料查询临时失败时保留原状态。已在内存中用 3 条公开日志、真实的 `normalizeLogLayout` 和 `QueueLogDiagram.vue` 验证机台与位置可渲染，未把玩家资料留在交接文件中。
- `QueueStatusPanel.vue` 原来会每 10 秒清空已翻阅的旧日志，“我的排队”刷新也会覆盖公共日志。现在分开维护。新旧页有共同边界时保留旧页和翻页游标，断档时以最新一页的游标继续读取。队列或测试副本切换时清理旧状态。
- 网页端和移动端 `DetailSheets.kt` 用请求序号隔离快速切换登记的读取结果，保留涉及该登记的“排队状态已回溯”，继续过滤启动时的整队恢复。旧服务端不支持按登记筛选时，即使本页没有匹配项也可继续读取更早一页。

## 三、同版本处置记录与备份

| 时间 | 部署 | 部署前的备份 |
| --- | --- | --- |
| 11:16 | 原版 1.4.2，全量 | `20261216111605-1.4.2`，对应更早的 1.4.1 |
| 11:57 | `407e211`，仅服务端 | `20261216115754-1.4.2`，包含故障版本，不作为常规回退目标 |
| 12:14 | `8c5beb7`，服务端和网页端 | `20261216121451-1.4.2`，服务端已带初次签到修复 |
| 当日晚间 | 单独补齐 Nginx 转发 | `nginx-queue-before-logs-20261216.conf`，独立于部署脚本备份 |

两次同版本部署都没有更换应用更新清单。旧部署脚本按保留策略分别清理了 `20261214201326-1.3.0` 和 `20261214205116-1.3.0`。本机补丁归档在 `output/scan-1.4.2/`，服务端 `app.py` 的摘要可区分同版本部署。

| 内容 | SHA-256 |
| --- | --- |
| 原版 1.4.2 | `1dac954e527a5ad232cdae94029d654f5e623855a768ec2477e3901c7e5210c0` |
| `407e211` | `5f437ac8d84ed0591e785f034c49604e3bcde782f36ff1f43fc73fa5e0724054` |
| `8c5beb7` | `b287d323c8ce9d724a866a1736888485c89369d5c99d7a5c4f6e555dfd03cb21` |
| `maimai-q-1.4.2-server-site.tar.gz` | `c808901b382a0bb2314b3c0454f00f5c8ba2d5ddd7a2ce3b0083da989c02c9c9` |

**机厅引导页**  中午更新网页时，旧工具替换整个目录，导致 `/phone/` 短暂返回排队首页。当时从该次备份原样补回，核对本机、源站和公网摘要一致。1.4.3 的 `deploy/server_apply.py` 只保留已有的独立 `phone/index.html`，忽略符号链接和其他文件，通用包自带 `phone/` 时以包中内容为准。机厅专用副本继续保存在本机 `output/venue-phone/phone/index.html`，不进通用包。

## 四、复验记录

- 隔离副本使用与正式提交一致的业务代码。服务端 524 项通过，部署脚本 3 项通过，网页端 Node 测试 6 项通过。旧 Nginx 示例在新增的路由检查中列出 6 个缺口，修订后全部通过。两个网页端与移动端的对照数据检查通过，网页端构建通过。
- 安卓单元测试中，本地版、现场终端和管理端各 838 项，排队核心 253 项，共用界面 15 项，移动端应用 26 项。移动端客户端 129 项，默认跳过其中 1 项本机联调，单独启动临时服务后已补跑通过。联调覆盖登录、读取账户与登记、提交操作和退出登录，未连接现场摄像头。
- 服务端测试有模拟发布检查超时的输出，另有 SQLite 连接未关闭的 ResourceWarning，测试进程正常结束。服务端与现场终端共用 `android/app/src/test/resources/scan-check-in.json`。服务端用真实接口回包核对命令内容，终端用同一份数据解析、执行及检查重复操作和错误状态。复测服务端时应从完整仓库运行，保留该文件。
- 网页扫码用模拟相机检查启动时离开、进入后台后旧识别回调、当前机台码和播放失败。日志页在隔离环境模拟先打开甲再打开乙、甲的失败或成功回包延迟、后台刷新与翻页同时完成。旧回复不会覆盖乙，已翻到的旧页和游标保留。
- 实例验证只做公开读取和文件核对，没有创建玩家资料、代签或改变现场队列。没有在玩家真机或机厅设备上执行端到端扫码。日志画面核对使用真实 Vue 组件在内存中渲染，不含真机屏幕或触摸验收。

### 常用复验命令

在依赖已准备好的仓库根目录执行。正式发布仍使用 `deploy/release.sh`，由维护者在本机签名。

```bash
(cd cloud-server && .venv/bin/python -m unittest)
python3 -m unittest discover -s deploy
node --test public-site/scripts/*.test.mjs
node public-site/scripts/export-player-client-fixtures.mjs --check
node public-site/scripts/export-player-queue-action-fixtures.mjs --check
(cd public-site && pnpm build)
(cd android && sh ./gradlew -PENABLE_TERMINAL_BUILD=true -PEMBED_TERMINAL_SYNC_CONFIG=false \
  :queue-core:test :ui-common:testDebugUnitTest :app:testLocalDebugUnitTest \
  :app:testTerminalDebugUnitTest :app:testManagementDebugUnitTest \
  :player-client:test :player-app:testDebugUnitTest)
```

补跑本机联调时，先在根目录运行 `cloud-server/.venv/bin/python android/player-client/tools/live_server.py 18765`，另开终端运行 `(cd android && MAIMAI_Q_LIVE_ORIGIN=http://127.0.0.1:18765 sh ./gradlew :player-client:cleanTest :player-client:test)`。结束后关闭临时服务。只用临时数据。

### 现场验收清单

在测试终端的测试副本中操作，确认设备显示的版本和构建号，测试结束后确认网页端回到正式队列。

1. 本人线上加入，分别从网页端和移动端扫描现场二维码。核对回执为 `APPLIED`、原登记不再待签到、没有新增第二份登记。再测从绑定入口完成签到。
2. 刚加入立即扫、首次轮空后立即扫、断网恢复后重试同一请求。核实只生成一条有效签到。更换账户后不应能读取原账户的签到结果。
3. 分别检查登记所在机台停止使用、扫另一机台二维码、关闭同步、测试期间扫正式码、二维码过期。检查提示和实际队列均符合预期。
4. 拒绝相机权限后在设置中允许，返回移动端再次扫码。网页端在识别过程中返回或切到后台，旧二维码不能触发跳转。
5. 从操作日志和单份登记点开有画面的记录、子记录、历史无画面记录。翻到较早一页等待至少 10 秒，再快速切换两份登记。检查筛选、翻页、画面和回溯记录。
6. 用测试资料验证记住、本人登记、通知状态与取消记住。验收 `/phone/`、`/phone/#iphone` 和 `/phone/#android` 入口。

## 五、1.4.3 正式发布（2026-12-17）

**已完成**  [GitHub Release v1.4.3](https://github.com/tsuba-abcccc/maimai-q/releases/tag/v1.4.3) 对应 `c314c6365e3c1e90b5d8f8e758a60f722d4532ea`。版本文件在 12 月 16 日准备，维护者于次日完成签名。项目网站与路线图按实际发布时间记作 12 月 17 日，签名包、清单和标签均以发布提交为准。

| 组件 | 构建或版本 | 实际交付 |
| --- | --- | --- |
| 服务端、网页端 | 1.4.3 | 滨海万达店完成切换，机厅自有引导页保留 |
| 现场终端 | 94 | 已开放从 93 更新，发布清单和下载文件摘要一致 |
| 移动端 | 18 | 已开放从 17 更新，发布清单和下载文件摘要一致 |
| 管理端 | 85 | 正式签名安装包，需手动覆盖安装 |
| 本地版 | 89 | 正式签名安装包，按需手动覆盖安装 |

- 00:14 生成 `output/release-1.4.3/`。`apksigner verify` 和 `zipalign` 复核四个 APK，长期证书指纹与 1.4.2 一致。`SHA256SUMS-1.4.3.txt` 的 6 项均一致。检查了 426 个包内文件或 APK 条目，没有发现本店域名、服务器地址或本机签名目录。服务端、部署工具和代理示例逐项与发布提交核对。
- 09:14 部署前自动备份 `20261217091447-1.4.3`，按最近 5 份的保留策略清理旧备份 `20261215231038-1.4.0`。服务端重启和健康检查通过，站点继续提供旧页面引用的 2 个文件。核对首页、旧入口、管理端、引导页、两个 Service Worker 脚本、版本文件、所有新 JS 文件和两份更新清单。新增 3 项转发检查通过，重新下载两个在线更新包，摘要一致。再次抽取 3 条公开日志，列表加详情共 4 次读取均成功，画面可渲染。
- 09:16 发布 GitHub 版本，远端标签解析为发布提交。4 个 APK、`release.json`、部署包和校验清单共 7 个附件逐项核对 SHA-256。发布页以 `TZ=Asia/Shanghai node project-site/build.mjs` 生成。199 个文件逐一核验，公网首页、版本页、指南和手机使用页与本机构建一致。服务器解包忽略了 macOS 扩展属性，不影响已核对的文件内容。
- 发布包 `maimai-q-1.4.3.tar.gz` 的 SHA-256 为 `7162f4ecfce5a74d214a0a61004e9f768ded316661698fe1a6f814aa6a0a9dd1`。机厅服务端 `app.py` 为 `f49e2569a6ee9f11257436a431f00a8cd25937926a3dd012d2afec0b32cfcbf3`，排队首页为 `46914fc2e47dff0e2a1617c5f340cf8df71f7a51d1e54f399568fd2af739b494`。本店 `/phone/index.html` 保持 `8b021a8f6c1ad98d5ed3aae3cf52a536d949099c63e829103c49b05760287bce`。

## 六、核对与回退

生产操作前按维护者约定确认目标、影响和授权。以下命令在仓库根目录执行，`VENUE_CONFIG` 指向机厅本机配置文件。核对时使用第一组命令，不会重新部署。

```bash
(cd output/release-1.4.3 && shasum -a 256 -c SHA256SUMS-1.4.3.txt)
bash deploy/deploy.sh --config "$VENUE_CONFIG" --verify output/release-1.4.3/maimai-q-1.4.3.tar.gz
bash deploy/deploy.sh --config "$VENUE_CONFIG" --list-backups
```

**仅在需要撤回本次机厅部署时**，先确认备份仍在、没有更新的部署及需要单独保留的站点文件，再执行以下命令。执行过程会重启服务，短暂中断同步。

```bash
bash deploy/deploy.sh --config "$VENUE_CONFIG" --rollback 20261217091447-1.4.3
```

- 默认保留当前数据库。回退目标是 `8c5beb7` 的服务端与网页端、现场终端 93 和移动端 17 的更新清单，仍包含第一轮签到修复。回退清单不会降级已安装的应用。先检查现场设备版本，核对旧服务端能否接收新版终端的快照。
- 部署回退不会改 Nginx。通常保留补齐的转发规则，撤销它们会再次影响日志详情和记住资料。确需单独撤销时，对比站点文件与备份，确认没有其他改动，再恢复 `nginx-queue-before-logs-20261216.conf` 到对应站点配置，`nginx -t` 通过后 `systemctl reload nginx`。修改前后站点文件摘要分别以 `e57a84de`、`63b8d39a` 开头。
- 项目网站独立保留 `dist-previous-before-1.4.3`。如需退回，核对当前目录后先移走现有 `dist`，将此副本改回 `dist`，复核首页、版本页和下载链接。机厅部署回退不会撤回公开的 GitHub 版本。
- 现场仍需在测试终端、现场终端及移动端安装相应新版，按第四节验收。没有替玩家或工作人员操作实体设备。
