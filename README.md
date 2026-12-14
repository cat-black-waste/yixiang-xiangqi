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

引擎二进制 `engine/bin/arm64-v8a/libpikafish_engine.so` 由 Pikafish `Pikafish-2026-09-06` 源码在 CI 中用 Android NDK r28c 编译（`ARCH=armv8 COMP=ndk`，静态 PIE，16 KB 页对齐，`llvm-strip --strip-all`，1.4 MB），配方见 `.github/workflows/engine.yml`。它被安装为 `libpikafish_engine.so`，随 APK 以 `extractNativeLibs=true` + `jniLibs.useLegacyPackaging=true` 解压到 `nativeLibraryDir`，运行时由 `ProcessBuilder` 启动，通过 UCI 文本协议交互。

`scripts/fetch_engine.sh` 校验引擎 SHA-256 后复制到 `jniLibs/arm64-v8a/`，并从官方 `Pikafish.2026-09-06.7z` 中提取配套的 `pikafish.nnue`（50.7 MB）到 assets，再复制许可证到 `assets/licenses/`。应用首次启动时把权重复制到 `filesDir/engine/` 并校验大小与 SHA-256；全程离线，不发起网络请求。

- 协议实现：`engine/Searcher.kt`（UCI 解析、MultiPV、可取消搜索与 `stop` 收尾）；`engine/EngineRuntime.kt`（进程生命周期、权重安装、可选线程/哈希）；`game/Levels.kt`（10 级参数与选着策略）；`game/Coach.kt`（评注与提示）。
- 10 级强度由搜索预算（深度+时间+线程+哈希）+ MultiPV 宽度 + 温度采样 + 低等级随机落子概率构成；10 级为 4 线程 / 128 MB 哈希 / 2.2 秒 / 完整 NNUE。Pikafish 2026-09-06 已移除 Skill Level/UCI_Elo，因此分级在应用层实现。
- 许可证：Pikafish 为 GPL-3.0，权重受 NNUE License 约束（禁止商业使用 / 非法用途，详见 `third_party/licenses/`）。应用整体以 GPL-3.0 发布。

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

要求：JDK 21、Android SDK（compileSdk 37.2 / build-tools 最新）、7z、网络（拉取 NNUE 发布包）。普通构建不需要 NDK；重编引擎才需要 NDK r28c 与 `engine.yml` 的步骤。

```bash
bash scripts/fetch_engine.sh                       # 安装仓库内引擎、拉取权重与许可证（带 SHA-256 校验）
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
- CI（`.github/workflows/android.yml`）：单元测试 + R8/资源收缩签名 release APK 构建 + Android 14（API 34, Pixel 6 规格）模拟器冒烟。冒烟安装 release APK，验证首页、设置（浅色/深色切换）、开始对弈、棋盘选中与落子（炮二平五）、评注面板、复盘页，截图作为工件上传；模拟器为 x86_64，没有 arm64 引擎文件，因此机器人会走优雅的「引擎启动失败」提示路径（不崩溃），这是预期行为；`AndroidRuntime:E` 无致命异常。
- 本机（同一台 arm64 手机内的 Ubuntu 环境）直接运行了官方发布二进制和源码构建二进制：UCI 握手、NNUE 加载、MultiPV/WDL、`go perft`、真实对局的 `Coach.annotate`/`Coach.hint` 全部验证通过。没有在本机安装 APK 做真机 UI 验证（本机是 proot 环境，无设备安装通道）。

## 许可证

GPL-3.0-or-later。第三方声明见 `THIRD-PARTY-NOTICES.md`，许可证全文在 `third_party/licenses/`。
