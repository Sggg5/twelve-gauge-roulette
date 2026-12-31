# 十二号轮盘（Twelve Gauge Roulette）— PICO OS 6 原生版

在 **PICO OS 6** 上原生运行的全中文 3D 霰弹轮盘赌游戏。
灵感来自《Buckshot Roulette（恶魔轮盘）》以及社区 VR Mod [`PrathamesR/buckshot-roulette-vr`](https://github.com/PrathamesR/buckshot-roulette-vr)，但**没有移植 Godot 代码，也没有使用任何原游戏模型或贴图**：全部规则引擎、3D 场景与道具模型、空间 UI、音效与震动均基于 **PICO Spatial SDK 6.3（Kotlin + Compose Spatial UI + ECS）** 重新实现，所有 3D 模型均由代码程序化建模。

- **应用名称**：十二号轮盘
- **包名**：`com.atian.gaugeroulette`
- **渲染模式**：PICO Spatial **Full Stage（Full Space 大空间）**，`stage.style = "3"`，`stage.id = "GaugeRouletteStage"`
- **技术栈**：Kotlin 2.1.20、AGP 8.13.2、Spatial BOM `6.3.4`（Compose Spatial UI `SpatialView` + `AttachmentPanelComponent` + ECS 3D 实体）、`minSdk/targetSdk/compileSdk = 35`、`arm64-v8a`
- **VibeLab 提交自检**：见 [`docs/VIBELAB_SUBMISSION.md`](docs/VIBELAB_SUBMISSION.md)（对齐 [PICO VibeLab Android Spatial 提交要求](https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/)，含专属 3D 分层应用图标说明）

---

## 1. 玩法规则

标题页可以直接**切换五种玩法**（原版《Buckshot Roulette》只有「单人对庄家」与「联机对战」，这里把联机思路改造成了可在同一台头显上玩的本地模式）：

| 玩法 | 说明 | 规则差异 |
|------|------|----------|
| **对决**（经典） | 单人对庄家 | 三局两胜；第 1/2/3 局双方 2/4/5 点生命，装填 2+2 / 2+3 / 3+3，开局各 2/3/4 件道具 |
| **双人同机** | 两人共用一台头显轮流操作 | 三局两胜；双方 3/4/5 点生命、装填同经典，各 3/3/4 件道具；轮到谁就由谁操作，界面会自动把左右面板对调并提示「把头显交给对方」 |
| **无尽生存** | 与庄家比谁命长 | **没有单局结算**：生命锁死不回补，弹仓打空就补货并给双方各 1 件道具，谁先倒下谁输 |
| **道具乱斗** | 开局满道具 | 三局两胜；双方开局各拿 **4 件**随机道具（道具池含「遥控器」），弹仓与生命曲线同经典 |
| **绝命一发** | 每枪必换手 · 压迫递增 | 三局两胜；双方 3/3/4 点生命，开局仅 1/1/2 发实弹 + 3/2/3 发空包、各 2/2/3 件道具；**空包弹打自己也不再保留回合**，每开一枪强制换手；弹仓每打空一次，下一批额外追加 1 发实弹（最多 +3） |

> 「遥控器」是原作**联机模式专属**道具（remote：打乱回合顺序）。本作把它做成了通用道具：使用后行动顺序反转，**换手之后枪仍在你手里**（等于多拿一次行动权）。经典「对决」模式按原作设定不含它，其余模式都会出现。

**目标**：除「无尽生存」外均为**三局两胜**——清空对方生命值赢下本局，率先赢下 **2 局**即赢得整场；「无尽生存」则是一命到底，谁先倒下谁输，弹仓打空会不断补货。

- **实弹（红壳）**：命中扣血。对庄家打出实弹后行动权交给对方；对自己打出实弹也会受伤并交出回合。
- **空包弹（蓝壳）**：经典规则下对自己开枪**不会掉血且保留回合**（核心博弈点）；对庄家打空包弹则换手。**「绝命一发」例外**：无论打谁、无论弹种，每枪都强制换手，且庄家 AI 绝不对自己开枪。
- 弹仓打空后自动重新装填。每局配置如下：

| 局数 | 双方生命 | 每次装填 | 开局每人道具 |
|------|----------|----------|--------------|
| 第 1 局 | 2 | 2 实弹 + 2 空包弹 | 2 件 |
| 第 2 局 | 4 | 2 实弹 + 3 空包弹 | 3 件 |
| 第 3 局 | 5 | 3 实弹 + 3 空包弹 | 4 件 |

### 十种道具

每人最多持有 8 件道具（超出的不再发放）：

| 道具 | 中文说明 | 规则细节 |
|------|----------|----------|
| **放大镜** | 查看当前这发是实弹还是空包弹 | 结果写入右侧「弹仓情报」第 1 发 |
| **啤酒** | 退出当前这发，不击发 | 弹壳退出一发，情报顺延；若退空会重新装填 |
| **香烟** | 恢复 1 点生命 | 满血时禁用（不消耗道具） |
| **手锯** | 本回合下一发实弹造成 2 点伤害 | 枪管 3D 视觉同步锯短；打实弹后失效，打空包弹对自己开枪可保留增益 |
| **手铐** | 跳过对方的下一个回合 | 对方已被铐住时不可重复使用 |
| **逆变器** | 把当前这发的弹种反转 | 实弹 ↔ 空包弹，已探明的情报同步翻转 |
| **过期药** | 五五开：恢复 1 点或失去 1 点生命 | 若因此把生命扣到 0，会直接输掉本局 |
| **一次性电话** | 得知从当前数起第 2 发的弹种 | 显示在「弹仓情报」；只剩 1 发时会直接告知第 1 发 |
| **肾上腺素** | 随机偷取对方一件道具并立即使用 | 对方无道具时禁用；偷到香烟若满血等情况会失效（道具仍被抢走） |
| **遥控器**（联机/生存/乱斗模式） | 打乱行动顺序：你再拿一次行动权 | 原作联机模式专属道具；使用后本回合结束时不换手，枪仍在手里 |

### 庄家 AI

庄家不是纯随机开枪，它会：
- 统计剩余实弹/空包弹与实弹率，概率高时打你、概率低时赌自己；
- 主动使用放大镜、一次性电话获取弹种情报；已知当前是空包弹时会用逆变器转实弹打你、或用啤酒退弹、或对自己开枪保回合；
- 已知是实弹或高概率实弹时先手锯枪管、扣手铐锁你；
- 残血时用香烟回血或赌过期药，局势胶着时扎肾上腺素抢你的道具。

---

## 2. 画面布局与操作方式

坐下后，整个地下俱乐部会**自动对齐到你的头显实时位置与水平视线方向**（双眼位于场景局部高度 `1.36m`，桌面高度 `0.82m`，庄家与霰弹枪位于正前方，头顶微抬即可看到霓虹招牌）。

### 空间 2D 面板（中文 UI）
- **中央面板**：标题页展示五张玩法卡片（对决 / 双人同机 / 无尽生存 / 道具乱斗两列排布，「绝命一发」单独跨整行）、当前玩法说明与「坐下 · 开始对决」；局末弹出「进入第 X 局」；整场结束按玩法显示比分或补货次数与「再来一场」。**模态出现时左右/顶部面板自动收起**，保证单一视觉焦点。
- **左侧面板（对手·庄家）**：庄家生命、本局比分、当前装填与剩余实弹/空包数、手铐/锯枪状态提示，以及两个大按钮「轰向庄家」「对准自己」和底部的「重新对齐视线」校准按钮。
- **右侧面板（你·玩家）**：你的生命、弹仓情报（实弹率、放大镜/电话情报）、2 列道具卡片（点击即可使用）。
- **顶部战况实录**：左侧显示「第 N/3 局 · 比分」，右侧状态胶囊（你的回合 / 庄家行动 / 本局结束），下方滚动最近 3 条中文战况日志。
- **桌面红色 / 白色大按钮及上方悬浮标签**：分别对应「轰向庄家」和「对准自己」，标签本身也可点击。

### UI 设计体系（对齐 PICO OS 6）
界面按 PICO 官方设计体系重做，遵循 SDK `com.pico.spatial.ui.design` 的规范：
- **配色**：使用 PICO 语义色——品牌蓝 `#0079FF`（可交互主操作）、错误红 `#FF3543`、警告黄 `#FFBC00`、通过绿 `#9BFF44`；中性色使用「面板底 → 卡片 → 卡片高亮」三级表面 + 12%/14% 白色细分隔线，**取消早期版本给每块面板描金边的做法**。
- **字号**：采用官方 Display / Headline / Title / Label / Body 五级字阶，并按空间面板的物理换算（`1m = 1250dp`）整体放大约 1.3 倍——正文 21sp ≈ 17mm 物理高度，与官方 14–16dmm 的正文字高一致；行高统一 125%（官方排版规范），中文小字不使用 Bold 以免笔画粘连。
- **面板容器**：`AttachmentPanelStyle` + `Material.None` + 28dp 圆角 + 1.5dp 淡描边。**不要用 `Material.Regular/Thick`**——PICO 的磨砂玻璃是浅色玻璃，在暗场俱乐部里会与浅色文字撞色。
- **交互反馈**：按钮使用 PICO `PicoIndication` 提供悬停/按压反馈；状态用胶囊（Chip 风格），分区用细分隔线，信息用次级表面卡片。


### 手柄 / 手势交互
- **面板按钮**：用手柄射线指向按钮，**扣扳机**点击；支持凝视交互时可用凝视确认。
- **3D 实体直接交互**（支持空间射线点选，实体带碰撞与可交互组件）：
  - 桌上的红钮 / 白钮（或庄家本体）→ 直接射击；
  - 桌上的道具模型（香烟盒、手铐、放大镜、啤酒罐等）→ 直接使用对应槽位道具；
  - 射线点击动作会产生手柄震动反馈。
- **视角校准**：如果转头后或重新进入空间导致牌桌偏离正前方，点击左侧底部的 **「重新对齐视线」** 即可重新把桌面摆正到当前水平视线正前方（忽略抬头/低头俯仰角以防眩晕）。

### 音效与反馈
- 程序化合成音效：上膛泵动声、实弹枪响、空包弹咔哒声、装填弹壳声、道具专属音效（放大镜、啤酒、香烟、手锯、手铐、逆变器、过期药、电话、肾上腺素）以及胜/负结算音。
- 实弹开火伴随枪口火光与点光源爆闪、后坐力、抛壳与退壳泵动动画、房间主灯瞬时压暗、庄家被击头部后仰；玩家受伤时红光闪烁并伴随双手柄震动。
- 若耳机/手柄插着串流且手柄扳机被桌面物体压住，可能会误触开局按钮——把手柄拿离桌面或点校准按钮即可，不影响后续对局。

---

## 3. 目录结构

```text
app/
├── src/main/
│   ├── AndroidManifest.xml                 # Spatial Stage / Full Space 配置
│   └── java/com/atian/gaugeroulette/
│       ├── Main.kt                         # 应用入口（注册 Stage）
│       ├── platform/
│       │   ├── LaunchActivity.kt           # SpatialLaunchActivity（交给系统 Stage 托管）
│       │   └── DebugBridge.kt              # debug 调试广播桥（仅 debug 构建注册接收器）
│       ├── content/
│       │   └── HomeStage.kt                # Compose 主场景：空间面板编排、回合协程、音效/震动调度
│       ├── game/
│       │   ├── Models.kt                   # 弹种、10 种道具、5 种玩法、阶段、不可变快照 GameState
│       │   ├── GameEngine.kt               # 纯 Kotlin 规则引擎（无 Android 依赖）
│       │   └── DealerAI.kt                 # 庄家决策 AI
│       ├── scene/
│       │   ├── Primitives.kt               # 程序化几何体、材质缓存（MatCache 全部 toGlobal）、交互组件封装
│       │   ├── RoomAndDealer.kt             # 房间、霓虹招牌框、吊灯、灯光、红/白按钮、庄家、霰弹枪建模
│       │   ├── ItemModels.kt                # 10 种道具 + 弹壳微缩 3D 模型
│       │   └── SceneController.kt           # worldRoot 对齐、道具/弹壳同步、射击与道具动画
│       ├── sound/
│       │   └── SoundManager.kt              # 程序化 PCM 音效合成与播放
│       └── ui/
│           └── GamePanels.kt               # 全部中文空间面板（基于 BasicText 的自封装 Text）
└── src/debug/                              # 仅 debug 包生效的广播接收器 DebugActionReceiver

app/src/test/java/com/atian/gaugeroulette/
├── GameEngineTest.kt      # 经典规则 JVM 单元测试（含 300 局随机策略不变量压测）
└── GameModeTest.kt        # 五玩法单元测试（配置、遥控器、生存补货/胜负、双人同机文案、绝命一发强制换手与实弹递增、40 局混合随机整场压测）
```

> 调研期参考的 `reference/buckshot-roulette-vr/`、真机调试截图与日志（`.artifacts/`）以及本机工作区数据（`.workbuddy/`）均已在 `.gitignore` 中排除，不随源码发布。

---

## 4. 构建、测试与安装到 PICO 真机

环境要求：JDK 17、Android SDK 35（`local.properties` 配置 `sdk.dir`）、与 PICO OS 6 匹配的 PICO Spatial SDK 6.3 仓库配置。

在 Git Bash 中（Windows 下若默认 `JAVA_HOME` 不是 JDK 17，请先指向 JDK 17）：

```bash
# 1. 运行规则引擎单元测试 + 打包 debug APK
export JAVA_HOME="F:\\00.剪辑相关\\iw3\\k73.com_3DSubtitler\\BDSup2Sub-UHD\\jdk-17"
./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain

# 2. 安装并授权到已连接的设备
adb -s <设备序列号或IP:端口> install -r -g app/build/outputs/apk/debug/app-debug.apk

# 3. 启动游戏（推荐使用 am start，见下方说明）
adb -s <设备> shell am force-stop com.picovr.picostreamassistant
adb -s <设备> shell am start -n com.atian.gaugeroulette/.platform.LaunchActivity
```

### 真机调试踩坑与注意事项（重要）
1. **用 `am start` 启动而不是 `pico-cli app launch`**：`LaunchActivity` 继承 `SpatialLaunchActivity`，把 Stage 交给 `com.pico.spatial.runtime` 托管后自身很快结束生命周期，导致 `pico-cli app launch` 等不到本包 Activity 一直 resume 而在 120 秒后误报启动超时。
2. **PC 串流助手抢占前台**：本机开着 PICO Connect / 串流助手时，头显里的 `com.picovr.picostreamassistant`（常驻应用，会自动重启）可能随时拉起 `RemoteDisplayActivity` / `StreamingGameActivity` 把游戏从 Full Space 顶掉。测试或游玩前执行 `adb shell am force-stop com.picovr.picostreamassistant`，并避免用手柄点系统 Dock 上的串流图标。
3. **桌面扳机误触**：放在桌上的手柄若扳机被压着（日志里出现 `trigger value=0.847`），其射线落在「开始对决」按钮上会自动开局。拿开手柄或将手柄平放按键不接触桌面即可。
4. **头显跟踪跳变**：进出系统空间或串流切换后，HMD 世界坐标可能整体重定位。若发现牌桌不在正前方，点一次「桌面不正？点此正对视线」即可恢复。
5. **空间面板尺寸与窗口上限（PICO OS 6 实测关键约束）**：
   - `panelSize(w, h)` 两参数重载接收的是 **`Dp`**，不能直接把米数传进去（`0.5` 会被当成 `0.5.dp` ≈ 1px）；米制尺寸应调用三参数 `panelSize(w, h, LengthUnit.Meters)`，或采用本项目 `MeterSpatialPanel` 的做法：不传 `size`（WRAP_CONTENT 自适应）+ 根内容 `requiredSize(wDp, hDp)`。
   - **每个 `AttachmentPanelComponent` 背后的 Android 窗口（DecorView）最大只有 `2560 × 1440 px`**。在 density=2.0、`1m = 1250.dp`（即 `1m ≈ 2500px`）下，相当于**物理最大 `1.024m 宽 × 0.576m 高`**。一旦内容像素尺寸超过这个窗口，内容会在窗口内被居中（负坐标偏移），导致顶部标题、底部边框或右侧文字被整体裁掉！因此本项目所有面板宽度均 ≤ 0.98m、高度均 ≤ 0.56m。
   - 文字统一用 `androidx.compose.foundation.text.BasicText` 自封装（避免 PICO `Text` 默认样式差异），`lineHeight = fontSize × 1.25`，保证中文字形上下不被裁切。
6. **空间面板必须离玩家足够远**：面板锚点距离玩家 **不足约 1.2m 时会被空间 UI 的近裁剪面整体切掉**（组件、View、锚点状态都正常，但画面上完全看不到）。真机实测：`z=-0.98m` 的中央结算面板不渲染，挪到 `z=-1.32m` 后立刻正常。所有面板距离均已 ≥1.2m。
7. **模态弹窗需要独占焦点**：中央面板与左右面板距离接近时会在画面上互相重叠（2D 面板按距离排序，侧面板更近会压住弹窗）。现在的做法是：弹窗出现时用 `setPanelVisible` 收起左/右/顶三块面板。

---

## 5. Debug 自动化测试接口（仅 debug 包）

为了方便远程回归测试，debug 源集里注册了一个导出广播接收器（release 包不包含）：

```bash
adb -s <设备> shell am broadcast \
  -a com.atian.gaugeroulette.DEBUG_ACTION \
  --es action "<命令>" \
  -p com.atian.gaugeroulette
```

支持的 `<命令>`：
- `start`：在标题页开局、在局末进入下一局、在整场结束后重新开始一场；
- `shoot_dealer`：对准庄家开枪；
- `shoot_self`：对准自己开枪；
- `item:<0-7>`：使用当前道具栏中指定下标的道具（越界或不可用时忽略）；
- `mode:<DUEL|VERSUS|ENDLESS|CHAOS|SUDDEN>`：切换玩法（等价于在标题页点选玩法卡）；
- `recenter`：立即按当前头显位姿重新对齐牌桌与空间面板；
- `cam:default`：把场景摆到默认站位（头显未佩戴、没有跟踪数据时用于截图/调试）。

测试时可配合 logcat 标签观察内部状态与流程（`busy=false` 表示动画与庄家回合已结算完毕）：

```bash
adb -s <设备> logcat -s GRState GRLog GRAlign
```

### 已完成的验证
- `./gradlew :app:testDebugUnitTest assembleDebug assembleRelease` 全部通过：**21 项单元测试**，包含经典规则 300 局随机策略整场模拟，以及五玩法 40 局混合随机整场压测（断言生命、弹药、道具上限、模式比分/生存胜者与结算状态不变量）。
- 已在 PICO OS 6 真机上完整跑通经典「对决」：第 1 局 → `ROUND_OVER` → 第 2 局（4 血 3 道具）→ 第 3 局（5 血 4 道具）→ `MATCH_OVER` → 再来一场重置回第 1 局；手铐跳回合、手锯双倍伤害、肾上腺素偷道具及禁用保护、庄家 AI 多步道具与射击回合均验证通过，修复后连续运行无任何崩溃。
- 多模式真机回归脚本见 `.artifacts/e2e_modes.sh`，覆盖 `DUEL / VERSUS / ENDLESS / CHAOS / SUDDEN` 五种玩法；需在头显佩戴且 Full Space 正常时执行，以完成标题页五张玩法卡片的最终视觉确认。
- 真机验证中发现并修复的关键问题：PICO Spatial 的 `Entity.destroy()` 会关闭子实体引用的材质资源，因此所有跨实体共享的缓存材质必须调用 `toGlobal()` 转成全局资源后再使用，否则后续创建 `ModelEntity` 会抛出 `closed PhysicallyBasedMaterial` 异常；另外无尽生存模式没有比分，必须用 `GameState.lastWinner` 判断生存成功/失败，否则结算标题与胜负音效会始终按失败处理。

---

## 6. 版权与致谢

- 本作品为非官方粉丝向技术重制，与原作《Buckshot Roulette》作者 Mike Klubnika / CRITICAL REFLEX 以及参考 Mod `buckshot-roulette-vr` 作者 PrathamesR 均无隶属关系。
- 所有 3D 模型、材质颜色、UI 文案、中文翻译文本组织与音效波形均由本项目代码原创生成，未提取原作商业素材；规则玩法致敬原作机制。
