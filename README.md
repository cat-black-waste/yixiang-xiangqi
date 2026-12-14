# 弈象 · 中国象棋（Yixiang）

Miuix 风格的中国象棋人机对战 Android 应用：与引擎分 10 级对弈，带逐着评注、指导提示和复盘分析。引擎使用 C++ 编写的 **Pikafish 2026-09-06**（NNUE 神经网络评估），在设备本地离线运行。

## 功能

- **10 级机器人**：初识 → 入门 → 新秀 → 棋士 → 好手 → 高手 → 名手 → 国手 → 大师 → 宗师。
  等级通过搜索预算（深度 + 时间 + 线程 + 哈希）、MultiPV 宽度、温度采样（从引擎认可的多条候选着法中按评分差带概率选择）以及低级随机落子概率来区分；宗师级使用 4 线程 / 128 MB 哈希 / 完整 2.2 秒预算。
- **着法评注**：后台逐着分析局面（MultiPV 3，深度 16，每局面 280 ms），按损失分给出「最佳 / 好棋 / 一般 / 不精确 / 失误 / 漏着」，并生成中文讲解（引擎首选、损失、战术描述、局面判断与推荐后续）。
- **指导**：提示按钮给出推荐着法与理由、主变，并在棋盘上画出箭头。
- **完整棋规**：走法生成（马腿、象眼、炮架、兵过河、九宫、飞将）、将军 / 将死 / 困毙、三次重复、六十回合自然限招、长将判负（简化）。
- **复盘**：逐步回看、准确率与评级统计、每步评注。
- **中文棋谱**：传统记谱（炮二平五、马8进7、前车进一…）。
- **界面**：Miuix 0.9.5-rc02，浅色 / 深色 / 跟随系统，Canvas 自绘棋盘与棋子（渐变木纹、双层边框、星位标记、楚河汉界、棋子阴影与内圈刻线、选中/可落点/上一步/将军高亮、走子缓动动画与吃子淡出），单栈导航带预测性返回与侧滑返回，设置持久化。
- **发布构建**：R8（`isMinifyEnabled`）、资源收缩（`isShrinkResources`）、V1–V4 签名，GitHub Actions 自动产出 APK。

## 引擎集成

官方发布包提供静态链接的 Android arm64 可执行文件。CI 脚本 `scripts/fetch_engine.sh` 校验 SHA-256 后把它作为 `libpikafish_engine.so` 放入 `jniLibs/arm64-v8a`，把 `pikafish.nnue` 放入 `assets/pikafish/`，并随包附带许可证。

- 安装时（`extractNativeLibs=true` + `useLegacyPackaging=true`）该文件会被解压到 `nativeLibraryDir`，应用用 `ProcessBuilder` 执行它，通过 UCI 文本协议交互。
- NNUE 权重在首次启动时从 assets 复制到 `filesDir/engine/`，校验大小与 SHA-256 后使用。
- 许可证：Pikafish 为 GPL-3.0，权重受 NNUE License 约束（禁止商业使用 / 非法用途，详见 `third_party/licenses/`）。应用整体以 GPL-3.0 发布。
- 引擎协议实现位于 `engine/Searcher.kt`（UCI 解析、Multipv、可取消搜索）；`engine/EngineRuntime.kt` 负责进程生命周期与权重安装；`game/Levels.kt` 定义 10 级与选着策略；`game/Coach.kt` 负责评注与提示。

## 项目结构

```
app/src/main/kotlin/com/yixiang/xiangqi/
  core/      Model.kt  Position.kt  Notation.kt  Game.kt   （纯 Kotlin 棋规、棋谱、对局）
  engine/    Searcher.kt（UCI 协议）  EngineRuntime.kt（Android 进程管理）
  game/      Levels.kt（10 级 + 选着）  Coach.kt（评注/提示）  GameController.kt（对局状态机）
  data/      Settings.kt（SharedPreferences 存储）
  ui/        HomeScreen  GameScreen  ReviewScreen  SettingsScreen  AboutScreen  YixiangNav
             components/BoardView.kt（Canvas 棋盘）  components/Common.kt（动效、标签、评估条）
             theme/YixiangTheme.kt（Miuix 主题、棋盘色板、字体）
app/src/test/kotlin/.../XiangqiCoreTest.kt   （perft、记谱、棋规、UCI 解析、等级策略）
```

## 构建

要求：JDK 21、Android SDK（compileSdk 37.2 / build-tools 最新）、7z、网络（拉取上游引擎发布包）。

```bash
bash scripts/fetch_engine.sh                       # 拉取引擎、权重、许可证（带 SHA-256 校验）
./gradlew :app:testDebugUnitTest                   # 单元测试
XIANGQI_KEYSTORE=/path/release.keystore \
XIANGQI_STORE_PASSWORD=... XIANGQI_KEY_ALIAS=... XIANGQI_KEY_PASSWORD=... \
./gradlew :app:assembleRelease                     # 签名 release APK（R8 + shrinkResources）
```

没有提供签名环境变量时，release 构建产出未签名 APK。CI（`.github/workflows/android.yml`）从 secrets 读取 `XIANGQI_KEYSTORE_BASE64`、`XIANGQI_STORE_PASSWORD`、`XIANGQI_KEY_ALIAS`、`XIANGQI_KEY_PASSWORD`，构建后上传 `yixiang-release-apk` 工件与 R8 mapping / 资源收缩报告。

## 测试与证据

- `perft` 起始局面 1/2/3 层 = 44 / 1920 / 79666，与本地运行 Pikafish 2026-09-06 `go perft` 输出一致。
- JUnit：19 项（走法生成、记谱（含前后车）、将军与飞将、三次重复、60 回合、悔棋、认输、UCI 解析、10 级选着策略）在本机通过。
- 真实引擎本地运行测试：UCI 握手、MultiPV、WDL、`Coach.annotate` 对 16 个真实着法生成评注、`Coach.hint` 生成推荐，均使用本机运行的官方 Android 二进制。
- UI 渲染与真机安装证据见 CI 产物与交付说明；本轮未在本机编译 Android 工程（本机无 SDK 平台与 Gradle 环境）。

## 许可证

GPL-3.0-or-later。第三方声明见 `THIRD-PARTY-NOTICES.md`，许可证全文在 `third_party/licenses/`。
