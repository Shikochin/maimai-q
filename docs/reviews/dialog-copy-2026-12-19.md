# 弹窗标题、说明与按钮（2026-12-19）

**文案审校记录**　适用于现场终端、管理端、移动设备以及共用这些弹窗的本地版。依据[现行文案规范](../copywriting-guide.md#各类文字的写法)、[用词与句式](copy-usage-2026-12.md)和[界面规范](../ui-guide.md)。本次只修订文案、读屏名称和文案所引用的名单与位置，不改动布局、操作图标、步骤、分组及排队规则。

**已写入应用**　管理端的标题和正文按维护者确认的方案修订。问号、按钮用词和下列其他调整经复核后采用。本记录不替代现行规范。第 3 节列出主要对照，第 7 节可按设备查找弹窗，第 8 节记录验证范围。

## 1. “下一组登记”指谁

管理端原文为“机台 A 的下一组登记将进入游玩位置。”一份登记可以单独进入游玩位置。两份登记同时进入，也不能据此判断这两名玩家已经组成固定组合。

[管理端应用](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueTab.kt#L658)和[管理端网页](../../public-site/src/manage/queue/queueTab.js#L179)优先采用现场终端标出的登记，再排除暂不能进入游玩位置的登记。缺少标记时，才查找所有登记都可以进入游玩位置的首个等待位置。因此也不能把“下一组登记”一律换成“位置 A1 中的登记”。

**已确认**　管理端标题用“进入游玩位置？”，正文注明登记昵称和游玩位置编号。沿用现有的机台名称，保留机台备注。例如机台名为“右侧·机台 A”时，不能只凭标题判断是哪台机台。

| 实际情况 | 标题 | 正文示例 |
| --- | --- | --- |
| 一份登记 | 进入游玩位置？ | “北川”的登记将进入游玩位置 A。 |
| 两份登记 | 进入游玩位置？ | “北川”和“小林”的登记将进入游玩位置 A。 |
| 没有符合条件的登记 | 进入游玩位置 | 当前没有可以进入游玩位置的登记。 |
| 确认前，参与下一轮的登记已变化 | 沿用现有的变动提示 | 不再用先前的昵称询问是否确认。 |

下列三处原先都提到“下一组”，各自需要说明的内容不同。

- **管理端开始下一轮**　列出确认页实际核对的登记。机台另有备注时，正文保留完整名称，例如 `“北川”的登记将进入 右侧·机台 A 的游玩位置 A。`
- **结束本轮**　现场终端和玩家的移动设备保留下一轮预览，正文不重复名单。管理端没有预览，正文列出登记昵称。如果下一轮的登记不能用一个完整的等待位置表示，就不在正文中给出单个位置编号。
- **退出排队或转至其他机台**　一份登记离开游玩位置时，说明系统不会自动补入其他登记。不能确定该位置是否还留有另一份登记时，使用条件句“如果游玩位置空出，需要手动开始下一轮。”

## 2. 标题要不要问号，按钮能否只写“确认”

**保留问号。** 已定规范要求确认标题使用问句。最终确认可以直接用操作名提问，省去开头的“确认”“是否”和结尾的“吗”。例如，菜单项为“暂缓一次”，点按后出现“暂缓一次？”。结果提示沿用“将暂缓一次”，实际跳过后才能说“本次机会已跳过”。

**主按钮可以只写“确认”。** 判断时看玩家在提交前是否还需要从按钮上辨认操作。以下三种场合分开处理。

| 场合 | 标题 | 主按钮 | 判断依据 |
| --- | --- | --- | --- |
| 只有一项操作，标题和对象就在按钮附近 | 进入游玩位置？ | 确认 | 管理端已列明登记昵称和目标位置。 |
| 需要再次核对整组处理、目标机台或固定组合 | 整组轮空一次？ | 确认整组轮空一次 | 最后一步仍能核对范围。同理，转至机台时保留目标。 |
| 会移除登记、清空数据、替换设置或同时执行两项操作 | 关闭登记排队？ | 清空并关闭登记排队 | 按钮写明后果。没有登记时用“关闭登记排队”。 |

标题与主按钮之间若有多段说明、警告或必须勾选的同意项，主按钮保留动作。移动设备上可能看不到标题，仍须知道点按后会发生什么。同一项操作在不同阶段的写法见下表。

| 看到的内容 | 标题 | 按钮 |
| --- | --- | --- |
| 选择延后游玩的方式 | 延后游玩 | 暂缓一次、轮空一次、暂时离开 |
| 确认一份登记的处理方式 | 暂缓一次？ | 确认暂缓一次 |
| 已经设置，尚未跳过 | 将暂缓一次 | 如可取消，使用“取消暂缓一次” |
| 查看未能执行的原因 | 暂不能线上加入排队 | 关闭 |
| 查看已经发生的结果 | 已在排队 | 查看我的排队、为他人创建线上登记 |
| 核对现场终端发起的操作 | 确认在现场终端操作 | 确认、取消。手机只完成认证，仍须回到现场终端继续操作。 |

保留“现场确认”等既定名词。标题中的“确认”仅用于重复提问时，才省去这个词。操作有专属图标的地方沿用原图标。读屏名称、可见标题、说明中引用的按钮名一并核对。

## 3. 首页与常用操作

下表列出逐项复核的处理方式。表中的“确认”仅适用于上节所述的简短确认。需要选择操作者、核对授权或确认影响范围时，保留完整动作。

| 原写法 | 修订后标题 | 按钮或正文的处理 |
| --- | --- | --- |
| [确认进入游玩位置 A？](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21994) | 进入游玩位置？ | 现场终端保留预览、位置编号及特殊情况提醒。管理端按第 1 节列明登记。 |
| [移除登记？／移除这份登记？](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueuePositionSheet.kt#L161) | 移除这份登记？ | 确认移除。选择本人操作后若实际退出排队，说明操作日志会记为“退出排队”。 |
| 移除这组登记？ | 保留 | 确认移除。正文列明哪两份登记，避免与只撤回一份混淆。 |
| 退出排队？ | 保留 | 确认退出。说明这份登记失效，已有固定组合时说明另一份登记的去向。 |
| [确认暂缓一次？、确认轮空一次？、确认暂时离开？](../../public-site/src/queue/queueActionAvailability.js#L306) | 暂缓一次？、轮空一次？、暂时离开？ | 说明各自何时生效、等待顺序和轮空次数。保留达到移除条件时的提醒。 |
| 确认整组暂缓一次？等 | 整组暂缓一次？、整组轮空一次？、整组暂时离开？ | 两份登记都会改变时保留“整组”，不把来自同一等待位置的登记一律当成固定组合。 |
| [第 2 次未到场／记录这组玩家未到场](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueFlows.kt#L1001) | 保留选择页的标题或次数信息 | 这是选择处理方式的步骤。选定后再问“移至队尾？”“移除这份登记？”等。 |
| [确认未到场？](../../android/app/src/main/java/com/abcccc/maimaiqueue/PairedMachineQueueNotices.kt#L345) | 回到 机台 B？ | 保留“确认回到 机台 B”。正文说清恢复原来的等待顺序、未到场记录不增加。按实际结果显示，不能承诺另一份登记一定离开游玩位置。 |
| [结束本轮游玩](../../public-site/src/manage/queue/EndRoundSheet.vue#L91) | 保留 | 此处有多个操作。保留“结束本轮并开始下一轮”“仅结束本轮”“移除本轮玩家的登记并开始下一轮”的区别。 |
| 仅结束本轮？ | 保留 | 确认仅结束本轮。说明游玩位置将保持空缺，如何开始下一轮。 |
| 移除本轮玩家的登记并开始下一轮？ | 保留 | 确认移除并开始下一轮。不能省去“移除”或“开始下一轮”。 |
| [推进至此位置？](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22820) | 保留 | 确认并补记轮次。正文列明目标位置，说明会补记已完成的游玩轮次。 |
| 撤回这份登记？／撤回至等待顺序？ | 撤回至等待顺序？ | 确认撤回。正文区分一份和两份登记，分别说明返回队首、另一份留在游玩位置或解除固定组合。 |
| [补入至游玩位置？](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21571) | 保留 | 终端“确认共同游玩”改为“确认补入”，与管理端和移动设备一致。现场已经在共同游玩，操作补入的是登记。 |
| [确认调整等待顺序？／确认调整队列位置？](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L26488) | 调整等待顺序？／移动这个等待位置？ | 前者以登记为对象，后者移动整个等待位置。保留同意项和“保持原有顺序”。不把“保持原有顺序”改成退出调整。 |
| 转至 机台 B？ | 保留 | 确认转至 机台 B。保留机台备注、转入后预计等待和影响固定组合的条件。 |

## 4. 说明文字应当回答什么

### 临近闭店

实际有四种后续操作。[现场终端](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L9483)可能进入登记流程、选中机台或提交登记。[线上登记网页](../../public-site/src/queue/QueueStatusPanel.vue#L2962)和[玩家应用](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/OnlineJoinScreen.kt#L191)也区分选择和提交。[扫码登记网页](../../public-site/src/queue/MobileRegistrationFlow.vue#L343)会提交。

保留警告标题“可能无法在闭店前游玩”，正文列出已知的预计等待时间、闭店时间和可改选的机台。原按钮“仍然继续”未说明点按后的操作。

| 点按后 | 主按钮 | 说明 |
| --- | --- | --- |
| 继续选择玩家资料 | 继续选择玩家资料 | 不问是否创建登记。 |
| 已选玩家资料，继续核对登记内容 | 继续 | 进入登记确认页，不提前询问是否创建登记。 |
| 只选中机台，不提交 | 选择 机台 A | 需要时说明可以改选其他机台。 |
| 提交登记 | 创建登记 | 保留已确认的“是否仍要创建登记？” |

### 补入至游玩位置

> **补入至游玩位置？**
>
> 如果“北川”和“小林”已在共同游玩，但屏幕上的游玩位置 A 中只有“北川”的登记，可将“小林”的登记从首个等待位置补入游玩位置 A。
>
> 补入后，“小林”的本次游玩偏好将改为“允许他人加入”。

上例取自现场终端。最后一句只在这名玩家的本次游玩偏好确实会改变时出现。管理端和玩家的移动设备说明补入条件及两份登记补入后的本次游玩偏好。涉及固定组合时，保留解除组合和另一份登记的去向。各端按钮均为“确认补入”。

### 放弃修改

未保存的内容会丢失时，标题用“放弃未保存的修改？”，主按钮用“放弃修改”，另一项用“继续编辑”。若退出会保留草稿，就不能使用这个标题。浏览器原生确认框只能控制正文时，可直接写“离开后，未保存的修改将丢失。是否离开？”，不承诺能修改系统按钮。

## 5. 取消、返回、关闭和其他动作

| 用词 | 适用条件 | 项目中的例子 |
| --- | --- | --- |
| 取消 | 放弃这次尚未执行的操作 | 在“退出排队？”中放弃退出操作 |
| 返回 | 回到上一步，仍可重新选择 | 从轮空的确认页返回延后游玩方式列表 |
| 关闭 | 收起说明、详情，或结束已经保存的编辑 | 更改游玩偏好时点按选项即保存，结束时用“关闭” |
| 我知道了 | 只需知悉限制，没有其他可选操作 | 尚无可进入游玩位置的登记 |
| 保持原有顺序 | 仅撤销这一次拖动 | 仍可继续调整等待顺序 |
| 继续编辑、保留原标记、稍后选择 | 离开弹窗后会发生的事容易误解 | 与放弃修改、更换标记、选用本机或服务端的设置相对应 |

[界面规范的相关建议](../ui-guide.md#L134)将退出弹窗统称为“取消”。这条建议适用于放弃尚未执行的操作。已生效的偏好用“关闭”，不能让玩家误以为会撤销更改。

## 6. 其余弹窗与复核结论

| 范围 | 标题、说明与按钮 |
| --- | --- |
| 组成固定组合 | 选择登记时用“选择现有登记”。已经可以提交时用“组成固定组合？”，保留双方同意、等待顺序变化等条件。无法提交时直接说明原因。 |
| 为朋友加入排队 | 现有资料与临时登记分开处理。确认标题写出创建登记和组成固定组合两项操作，正文指出与谁组成固定组合。 |
| 认领临时登记 | 原文没有说明关联的对象。标题改为 `关联“北川”的玩家资料？`，说明中列出临时登记的昵称。 |
| 登记与资料 | “退出排队？”针对一份登记。“删除玩家资料？”涉及玩家资料。“解除玩家账户绑定？”涉及账户与资料的关系。保留三种名称和各自的后果。 |
| 账户与设备 | “退出登录？”与“在所有设备上退出登录？”分开。取消记住时分别用“取消记住这份玩家资料？”和“在所有设备上取消记住这份玩家资料？”。 |
| 标记登记 | 标题用 `更换“我的排队”标记？`。说明中列出更换前后的登记，取消时用“保留原标记”。 |
| 扫码、签到与认证 | 保留“扫码签到”“绑定玩家账户”和“确认在现场终端操作”的区别。等待扫码、失败、已完成等结果直接说明现状，不使用确认问句。 |
| 停止使用机台 | 现场终端用“选择停止使用原因”，选定预设原因后立即生效，选择“其他原因”后还要确认。管理端须先选原因，再点按“确认停止使用”。恢复时提问“恢复使用 机台 A？”。 |
| 机台与计时 | 保留“重新开始游玩计时？”“重新开始待签到计时？”“重新开始全部计时？”的区别。删除机台与清空该机台的全部登记分开提问，后者注明登记数量。 |
| 登记排队 | 关闭时说明全部机台的登记会被清空。现场终端根据登记数区分按钮。管理端依据所见队列提示，不把尚未执行的操作写成结果。 |
| 设置与同步 | 选择采用哪一份设置时，按钮写出来源。替换、重新绑定和接管同步身份分别指出受影响的设备或设置。只读的同步状态不使用问句。 |
| 测试同步 | 首次询问“开始测试同步？”。现场正在使用时，说明影响，再问“仍要开始测试同步？”。进行中保留状态和“结束测试同步”“继续测试”两种操作。 |
| 操作日志 | 保留 `“北川”的登记日志`。撤销待执行的操作时写明操作名，回溯排队状态时写明目标时间。日期选择、筛选和详情采用名词或动宾短语。 |
| 提示、详情和更新 | 机台详情、功能说明、资料保存失败、返回首页倒计时和应用更新分别保留对象、原因、剩余时间或可执行的操作。浏览器复制地址时区分管理端网页和排队网页。 |

**复核时的取舍**

1. 单独确认“进入游玩位置？”时，管理端只有名单和目标位置，主按钮用“确认”。现场终端有提醒和预览，保留带位置编号的动作。只有一份登记也可能有多段说明，例如轮空次数或自动移除条件，此时保留动作名。
2. 管理端结束本轮没有下一轮预览，正文直接写出将进入游玩位置的登记。移动设备和现场终端有预览，仅当名单与整个等待位置完全相符时才标出该位置。等待位置中的部分登记可能会被跳过。
3. 记录未到场时要看操作来源。现场终端和管理端留空游玩位置时，需要手动开始下一轮。移动设备由玩家操作时，系统可能尝试开始下一轮。保留“移至队尾”后可能立即重新进入游玩位置的提醒。
4. 确认标题不重复问两遍。正文注明适用条件、对象和后果。保留临近闭店的警告标题和提交时的问句，选择机台时不提前询问是否创建登记。
5. 累计轮空 3 次时，确认页不再同时预告“移至队尾”和“自动移除”。轮空一次和暂时离开期间的轮空次数合并计算。只有再次轮到时仍设置了“轮空一次”或“暂时离开”，系统才会因此移除登记。游玩一轮后清零。现有的提醒时点不变。
6. 核对正文中的主语。玩家决定退出排队，登记移至队尾或回到队首。由本人移除自己的登记时，说明操作日志会记为“退出排队”。从“仅结束本轮？”等二次确认回到上一层用“返回”。

## 7. 按端核对入口

下表按源码中的弹窗调用点列出。一个入口可以显示多个步骤，管理端网页也会为同一操作的拒绝提示另开入口。因此合计 143 处，不能据此推算弹窗种数。链接指向本次核对时的源码。

| 范围 | 入口 |
| --- | --- |
| 现场终端和本地版（56） | [选择机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/JoinFlowScreens.kt#L922)、[选择本机或服务端的设置](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L12896)、[另一机台上的预览](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L15412)、[首页提示详情](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L15516)、[机台详情](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L16860) |
|  | [认领时选择本次游玩偏好](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L19909)、[与朋友共同游玩](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L20315)、[登记菜单和更改游玩偏好](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L20748)、[补入至游玩位置](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21570)、[结束本轮及二次确认](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21689) |
|  | [选择要签到的线上登记](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21909)、[临近闭店](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21964)、[进入游玩位置](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L21993)、[选择要转至的机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22047)、[转至其他机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22132) |
|  | [位置菜单](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22458)、[撤回整个位置](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22742)、[撤回一份登记](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22779)、[推进至此位置](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22819)、[解除固定组合](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22885) |
|  | [自动转至另一机台后未到场](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L22957)、[单人未到场](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L23002)、[整组未到场](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L23108)、[延后游玩](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L23446)、[移除登记及选择操作者](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L23713) |
|  | [退出排队、放弃修改等共用确认](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L23932)、[准备创建账户二维码](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24011)、[创建玩家资料](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24043)、[无法创建账户二维码](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24112)、[使用移动设备扫码认证](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24184) |
|  | [绑定玩家账户](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24239)、[扫码签到](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24323)、[等待签到](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24356)、[绑定失败](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24379)、[即将返回首页](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24407) |
|  | [补全玩家资料](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24477)、[使用移动设备登记](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24607)、[使用移动设备扫码](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24650)、[玩家资料保存失败](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24689)、[恢复上次队列或开始新队列](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24710) |
|  | [关闭登记排队](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24841)、[更多](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L24887)、[机厅与系统](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L25093)、[机厅与终端](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L25316)、[更新记录](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L25649) |
|  | [与服务端同步状态](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L25697)、[报告机台停止使用](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L25917)、[选择停用原因](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L25966)、[编辑登记的机台选择](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L26062)、[拖动登记](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L26487) |
|  | [拖动等待位置](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L26575)、[添加一对机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L28032)、[确认设为一对机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L28112)、[允许后方的登记越过](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L28209)、[自动在两台机台之间安排登记](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt#L28257) |
|  | [测试同步](../../android/app/src/main/java/com/abcccc/maimaiqueue/TestSyncUi.kt#L206) |
| 管理端应用（27） | [撤销待执行操作](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementCommandQueue.kt#L166)、[已有登记的玩家资料](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementCreateRegistration.kt#L194)、[操作日志日期](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementLogsTab.kt#L402)、[选择不允许操作的玩家](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementPlayerQueueActions.kt#L455)、[删除玩家资料](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementProfilesTab.kt#L390) |
|  | [在所有设备上退出登录](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementProfilesTab.kt#L413)、[在所有设备上取消记住](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementProfilesTab.kt#L431)、[解除玩家账户绑定](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementProfilesTab.kt#L449)、[机台菜单与计时、清空、停用、恢复](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueMachineSheets.kt#L67)、[结束本轮](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueMachineSheets.kt#L386) |
|  | [进入游玩位置](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueMachineSheets.kt#L458)、[无法操作的原因](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueMachineSheets.kt#L488)、[位置菜单和子步骤](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueuePositionSheet.kt#L104)、[操作说明](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueSheets.kt#L142)、[队列已更新](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueSheets.kt#L158) |
|  | [登记菜单和子步骤](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueSheets.kt#L273)、[详情与回溯入口](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementRollback.kt#L153)、[回溯排队状态](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementRollback.kt#L408)、[游戏类型](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L249)、[游戏服务器](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L278) |
|  | [游戏版本](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L299)、[恢复使用](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L322)、[删除机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L331)、[停止使用](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L503)、[机台分组](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L683) |
|  | [添加一对机台](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsMachines.kt#L823)、[关闭登记排队](../../android/app/src/main/java/com/abcccc/maimaiqueue/ManagementSettingsTab.kt#L364) |
| 玩家应用（14） | [退出登录](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/MainActivity.kt#L600)、[登记、位置、机台和日志详情](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/DetailSheets.kt#L581)、[加入排队](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/JoinSheets.kt#L29)、[允许后台运行](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/JoinSheets.kt#L64)、[操作日志详情](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/LogsTab.kt#L198) |
|  | [线上登记临近闭店](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/OnlineJoinScreen.kt#L359)、[本人的登记操作](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/OwnActionSheets.kt#L389)、[使用移动设备操作队列](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/QueueOperationSheets.kt#L468)、[扫码登记临近闭店](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/ScanJoin.kt#L596)、[扫码结果及现场终端操作认证](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/ScanScreen.kt#L181) |
|  | [功能说明](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/Sheets.kt#L91)、[绑定玩家账户](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/Sheets.kt#L163)、[取消记住玩家资料](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/Sheets.kt#L176)、[更新应用](../../android/player-app/src/main/kotlin/com/abcccc/maimaiqueue/player/app/ui/UpdatePromptSheet.kt#L20) |
| 共用组件（1） | [操作日志筛选](../../android/ui-common/src/main/java/com/abcccc/maimaiqueue/phone/LogFilterChip.kt#L71) |
| 管理端网页（29） | [撤销待执行操作](../../public-site/src/manage/commands/CommandsPage.vue#L103)、[操作说明](../../public-site/src/manage/components/ExplanationSheet.vue#L14)、[操作日志日期](../../public-site/src/manage/logs/LogsTab.vue#L364)、[操作日志筛选](../../public-site/src/manage/logs/LogsTab.vue#L373)、[回溯排队状态](../../public-site/src/manage/logs/RollbackConfirmSheet.vue#L60) |
|  | [操作日志详情](../../public-site/src/manage/logs/RollbackSheets.vue#L108)、[删除玩家资料](../../public-site/src/manage/profiles/ProfilePage.vue#L211)、[在所有设备上退出登录](../../public-site/src/manage/profiles/ProfilePage.vue#L219)、[在所有设备上取消记住](../../public-site/src/manage/profiles/ProfilePage.vue#L226)、[解除玩家账户绑定](../../public-site/src/manage/profiles/ProfilePage.vue#L233) |
|  | [已有登记的玩家资料](../../public-site/src/manage/queue/CreateStepProfile.vue#L102)、[无法结束本轮](../../public-site/src/manage/queue/EndRoundSheet.vue#L69)、[结束本轮](../../public-site/src/manage/queue/EndRoundSheet.vue#L74)、[无法进入游玩位置](../../public-site/src/manage/queue/EnterPlayingSheet.vue#L44)、[进入游玩位置](../../public-site/src/manage/queue/EnterPlayingSheet.vue#L49) |
|  | [机台菜单和子步骤](../../public-site/src/manage/queue/MachineSheet.vue#L200)、[位置菜单和子步骤](../../public-site/src/manage/queue/PositionSheet.vue#L173)、[队列已更新](../../public-site/src/manage/queue/QueueSheetChanged.vue#L14)、[登记菜单和子步骤](../../public-site/src/manage/queue/RegistrationSheet.vue#L178)、[添加一对机台](../../public-site/src/manage/settings/AddPairSheet.vue#L42) |
|  | [机台分组](../../public-site/src/manage/settings/GroupsPage.vue#L162)、[游戏类型](../../public-site/src/manage/settings/MachinePage.vue#L231)、[游戏服务器](../../public-site/src/manage/settings/MachinePage.vue#L246)、[游戏版本](../../public-site/src/manage/settings/MachinePage.vue#L261)、[恢复使用](../../public-site/src/manage/settings/MachinePage.vue#L276) |
|  | [删除机台](../../public-site/src/manage/settings/MachinePage.vue#L282)、[选择不允许操作的玩家](../../public-site/src/manage/settings/PlayerQueueActionsBlockedPage.vue#L103)、[关闭登记排队](../../public-site/src/manage/settings/SettingsTab.vue#L162)、[停止使用](../../public-site/src/manage/settings/StopMachineSheet.vue#L35) |
| 排队网页（13） | [绑定玩家账户](../../public-site/src/queue/KeptBindingGuide.vue#L16)、[扫码登记临近闭店](../../public-site/src/queue/MobileRegistrationFlow.vue#L1660)、[两台机台之间的安排与越过说明](../../public-site/src/queue/PairedQueueIntroduction.vue#L69)、[取消记住玩家资料](../../public-site/src/queue/PlayerAccountDialog.vue#L986)、[使用移动设备操作队列](../../public-site/src/queue/PlayerQueueActionDialog.vue#L92) |
|  | [操作日志详情](../../public-site/src/queue/QueueLogEntryDialog.vue#L28)、[登记、位置、机台和日志详情](../../public-site/src/queue/QueueStatusPanel.vue#L5435)、[扫码或受限原因](../../public-site/src/queue/QueueStatusPanel.vue#L5605)、[本人的登记操作](../../public-site/src/queue/QueueStatusPanel.vue#L5627)、[线上登记临近闭店](../../public-site/src/queue/QueueStatusPanel.vue#L5646) |
|  | [暂不能线上加入排队](../../public-site/src/queue/QueueStatusPanel.vue#L5656)、[已在排队](../../public-site/src/queue/QueueStatusPanel.vue#L5665)、[更换“我的排队”标记](../../public-site/src/queue/QueueStatusPanel.vue#L5680) |
| 浏览器原生弹窗（3） | [复制管理端网页地址](../../public-site/src/manage/settings/InstallPage.vue#L25)、[离开未保存的页面](../../public-site/src/queue/PlayerAccountDialog.vue#L565)、[复制排队网页地址](../../public-site/src/queue/QueueInstallPage.vue#L20) |

日期和时间选择器、系统权限等由系统绘制的部分仅核对应用提供的文字。下拉菜单和弹窗的共用外框不重复计入。项目网站和手册另议。

## 8. 验证范围

- 在工作区副本中运行 Android 现场终端、管理端、本地版、玩家应用、共用界面、玩家客户端和排队核心的单元测试。共 2,963 项，2,962 项通过，跳过 1 项需要连接实际服务端的测试。
- 网页端 15 项测试和生产构建通过。重新生成并校验网页端与 Android 玩家客户端的文案对照数据。另做 29 次组件渲染检查，覆盖单份和两份登记、跨等待位置、尚未签到、机台备注、无可进入的登记、临近闭店、累计轮空次数和读屏名称引用等情况。
- 未在真机上检查长昵称换行、按钮宽度、读屏播报和现场扫码。未连接生产服务端，未发布或部署。
