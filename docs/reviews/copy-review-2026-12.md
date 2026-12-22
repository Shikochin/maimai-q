# 文案审校与修改记录（2026-12-17）

## 本轮意见

1. 清除误入用户文案的开发说明、设计理由及对玩家的推测。修订应用界面和提示，保留历史版本说明。项目网站、指南、功能介绍文章和玩家手册保留原文，另行讨论。D03 按原文保留。
2. 网页端和移动端统称“移动设备”。QQ 显示范围统一为“仅现场终端显示”和“在所有设备上显示”。两端均可查看或修改时，不单列网页端。具体途径不同的操作保留端名。
3. A04 仅说明“不限”免除现场确认。A05 至 A07 区分暂缓的设置与实际跳过。A09 写清累计轮空次数及自动移除时点。A08 已修正，复现及验收步骤见[交接文档](../handoff/2026-12-17-scan-check-in-and-logs.md)。
4. 修改前先写 Markdown 文档，复述主要内容并征询意见。试改时同步记下例句和依据，遇到新选择及时讨论。

## 本轮处理

已将内容取舍、标点、移动设备、QQ 显示范围和暂缓时点写入[文案规范](../copywriting-guide.md)，同步修订界面、通知、操作日志和服务端提示。软件统一称“应用”，包括项目网站和玩家手册。相邻的条件和结果使用逗号连接，有多种情况的说明分项列出。保留原有接口取值和旧日志标题的识别规则。

在临时副本中，安卓各构建版本和共享模块的单元测试共通过 2,967 项。未指定联调服务端，跳过 1 项在线测试。服务端 524 项、QQ Bot 94 项、网页端 7 项测试均通过。网页端构建及两组跨端对照数据校验通过。未进行真机联调。

移动设备报告未到场时，删除“不会自动安排下一组”的说明。如果登记移至队尾后立即重新进入游玩位置，操作结果同时说明这两步。现场终端直接操作时仍使用原说明。未修改排队规则。

## 文案对照

| 场景 | 原文或原文节选 | 草稿 | 依据 |
| --- | --- | --- | --- |
| 同步失败 | 连接超时。；资料与命令同步：服务器拒绝了请求。 | 连接超时。资料与命令同步：服务端拒绝了请求。 | 两条提示各自成句，句号后不再加分号。 |
| 初次设置 | 不会改变既有排队规则 | 删除该项 | 这句话在交代变更范围，无法帮助首次设置的用户完成操作。 |
| QQ Bot 状态 | QQ Bot 正在重构，将随新版本恢复。 | QQ Bot 暂不可用。 | 只说明当前状态。恢复时间未确定。 |
| 管理端的“不限” | 正在排队的玩家都可以操作，不需要在现场确认。 | 不需要在现场确认。 | “不限”只免除现场确认，其他资格条件仍适用。 |
| 现场终端编辑资料 | QQ 始终只能在网页修改。 | 如需修改 QQ 号，请在移动设备上登录玩家账户。 | 两端均有入口。应指明修改对象和登录条件。 |
| 手册中解释拖动（待议） | 这是正常设计。它只撤销刚才的拖动，你仍可调整其他登记。 | 点按“保持原有顺序”只会取消这次拖动。仍可继续调整其他登记。 | 用户需要知道操作影响的范围，以及如何退出调整。 |
| 网站介绍本地版 | 从家里带一台平板到机厅就可以开始排卡。 | 保留原文。 | 维护者确认的例外。 |

项目网站和手册的修改建议见[交接文档](../handoff/2026-12-17-scan-check-in-and-logs.md)，本轮不采用这些改写。B11 只说明设备记住资料的期限。B13 中软件通称已确定，管理端网页入口的正式名称另议。

## 单独处理或尚未核对的内容

- **文章与现行规则**　项目网站和手册保留原文。宣传文案与使用说明的写法分开讨论，例句按页面提供。软件通称为“应用”，排队系统的同步对象为“服务端”，机台资料中的区服写“游戏服务器”。
- **术语边界**　“管理端”和“网页端管理端”的称呼、旧日志和 QQ Bot 的兼容用词仍需单独决定。审校表中的建议未全部写入草稿。

## 本次补充修订

- [文案规范](../copywriting-guide.md)和[用词与句式建议](copy-usage-2026-12.md)区分“服务端”和“游戏服务器”。现场终端、管理端、移动设备、QQ Bot 和服务端的提示及相应测试同步修订。保留历史版本说明及接口字段。
- [交接文档](../handoff/2026-12-17-scan-check-in-and-logs.md)记录 A08 的操作路径、两种结果和后续讨论项。甲、乙在同一游玩位置时，选择一次“整组移至队尾”即可复现。甲返回原机台，乙可能留在队尾，也可能立即重新进入游玩位置。
- 项目网站和玩家手册已恢复原文。下面的文件清单保留首次审校范围。

## 首次审校涉及的文件

[审查对照表](copy-audit-2026-12.md)按问题分类。以下清单包含首次审校涉及的 137 个文件（含后续决定保留原文的网站和手册），含审校记录、测试断言和跨端文案对照数据。

| 目录 | 文件 |
| --- | --- |
| `.` | `README.md` |
| `android/app/src/main/java/com/abcccc/maimaiqueue` | `AuditLogVisuals.kt`、`AuditLogs.kt`、`ManagementApi.kt`、`ManagementPlayerQueueActions.kt`、`ManagementProfileCreate.kt`、`ManagementProfilesTab.kt`、`ManagementQueueActions.kt`、`ManagementQueueFlows.kt`、`ManagementQueueMachineSheets.kt`、`ManagementQueuePositionSheet.kt`、`ManagementQueueSheets.kt`、`ManagementRollback.kt`、`ManagementSettingsMachines.kt`、`ManagementSettingsTab.kt`、`ManagementSettingsTerminal.kt`、`OnlineCheckInCopy.kt`、`PairedMachineQueueNotices.kt`、`PlayerNotices.kt`、`PlayerQueueActions.kt`、`QueueHomeFeedback.kt`、`QueueTerminalUi.kt`、`SoloPassingTexts.kt`、`TerminalOperationConfirmation.kt`、`TerminalRollback.kt`、`TestSync.kt`、`TestSyncUi.kt` |
| `android/app/src/test/java/com/abcccc/maimaiqueue` | `AuditLogsTest.kt`、`ManagementAdditionsTest.kt`、`ManagementOverviewTest.kt`、`PairedMachineQueueNoticesTest.kt`、`PlayerNoticesTest.kt`、`PlayerQueueActionNoticesTest.kt`、`QueueHomeFeedbackTest.kt`、`TerminalRollbackTest.kt`、`VersionListTest.kt` |
| `android/app/src/test/resources` | `log-title-fixtures.json` |
| `android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/reminders` | `ReminderService.kt` |
| `android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui` | `AccountScreens.kt`、`AppState.kt`、`FirstUseScreens.kt`、`ProfilePages.kt`、`ProfileTab.kt`、`QueueOperationSheets.kt`、`QueueScreen.kt`、`ScanJoin.kt`、`Sheets.kt` |
| `android/player-app/src/test/kotlin/com/abcccc/maimaiqueue/player/app/ui` | `KeptEndedCardTest.kt` |
| `android/player-client/src/main/kotlin/com/abcccc/maimaiqueue/player` | `OnlineCheckIn.kt`、`PairedQueueCopy.kt`、`PlayerQueueActions.kt`、`QueueActions.kt`、`QueueSnapshot.kt`、`SoloPassCopy.kt` |
| `android/player-client/src/test/resources` | `player-queue-action-fixtures.json`、`queue-page-fixtures.json`、`web-parity-fixtures.json` |
| `android/ui-common/src/main/java/com/abcccc/maimaiqueue` | `LogFilters.kt` |
| `cloud-server` | `app.py`、`test_app.py` |
| `docs` | `cloud-queue-sync.md`、`copywriting-guide.md`、`user-manual.md` |
| `docs/handoff` | `2026-12-17-scan-check-in-and-logs.md` |
| `docs/reviews` | `copy-audit-2026-12.md`、`copy-review-2026-12.md`、`copy-usage-2026-12.md` |
| `project-site` | `build.mjs`、`drawings-1.2.mjs`、`drawings-phone.mjs`、`drawings.mjs` |
| `project-site/content/guide` | `01-start.md`、`03-join-terminal.md`、`04-join-phone.md`、`05-online.md`、`06-playing.md`、`07-postpone.md`、`08-together.md`、`09-two-machines.md`、`10-manage.md`、`11-fix.md`、`12-profile.md`、`13-phone.md`、`15-faq.md` |
| `project-site/content/posts` | `0.10.2-local.md`、`0.12.0-web-account.md`、`1.0.0-fixed-pair.md`、`1.0.0-paired-machines.md`、`1.0.0-postpone.md`、`1.0.0-solo-pass.md`、`1.0.0-wait-estimate.md`、`1.0.1-registration-log.md`、`1.0.1-registration-menu.md`、`1.1.0-player-account.md`、`1.1.0-scan-check-in.md`、`1.1.0-scan-to-join.md`、`1.1.1-recommended-order.md`、`1.4.0-management.md`、`1.4.0-operate-queue.md`、`1.4.0-remembered-profile.md` |
| `public-site/src/manage/logs` | `RollbackConfirmSheet.vue`、`RollbackSheets.vue`、`rollbackFlow.js` |
| `public-site/src/manage` | `model.js` |
| `public-site/src/manage/profiles` | `CreateProfilePage.vue`、`ProfileFieldPage.vue`、`ProfilePage.vue`、`profilesTab.js` |
| `public-site/src/manage/queue` | `EndRoundSheet.vue`、`PositionSheet.vue`、`QueueNotices.vue`、`queueTexts.js` |
| `public-site/src/manage/queue/flows` | `NoShowChoices.vue`、`NoShowConfirm.vue`、`PostponeChoices.vue`、`PostponeConfirm.vue` |
| `public-site/src/manage/queue/registration` | `RenameContent.vue` |
| `public-site/src/manage/settings` | `GroupsPage.vue`、`PolicyPage.vue`、`TerminalNamesPage.vue`、`notifications.js`、`playerQueueActions.js` |
| `public-site/src/queue` | `MobileProfileCreationFlow.vue`、`MobileProfileSettings.vue`、`MobileRegistrationFlow.vue`、`PlayerAccountDialog.vue`、`PlayerQueueActionDialog.vue`、`PushSwitch.vue`、`QueueStatusPanel.vue`、`QueueVenuePage.vue`、`keptProfile.js`、`notificationKinds.js`、`pairedQueueCopy.js`、`playerQueueActions.js`、`queueActionAvailability.js`、`queueSnapshot.js`、`soloPassCopy.js` |
