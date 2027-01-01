# 架构 — DraftPeek

> 本文按 2026-11-29 的实际 `settings.gradle.kts`、模块构建脚本与入口源码整理；工具链与外部依赖口径于 2027-01-01 同步更新（AGP 9.5.3 / Gradle 9.9.4 / Kotlin 2.4.21 / compileSdk 37）。模块边界以代码和配置为准，文档只负责导航与解释。

## 1. 定位

Android 原生代码 / 文本编辑器：Jetpack Compose + Kotlin 多模块，内置 Sora 代码编辑器、Markdown 预览、富文本编辑、PTY/Proot 终端、FTP/SFTP/SAF 文件访问与 CRDT 同步底座（`core:crdt` / `core:sync`，用户入口计划中、阶段 B 未接线）。应用离线优先，`server/` 仅为实验性 Python 服务，当前不与端侧协议互通，不参与 Android 主进程启动链。

## 2. 模块职责树与依赖方向

仓库共有 15 个 Gradle 模块：`:app`、8 个 `:core:*`、5 个 `:feature:*`、`:benchmark`。

```text
DraftPeek/
├── app/                         应用壳、Application/Activity、导航、安全与日志
│   ├── DraftPeekApp.kt           Hilt Application、日志/崩溃入口、延迟初始化
│   ├── SplashActivity.kt         LAUNCHER 首屏
│   ├── MainActivity.kt           Compose 宿主、主题、折叠屏/分屏
│   └── navigation/               NavHost 与路由
├── core/
│   ├── common/                   纯共享基础设施、文件/编码/性能/插件/VCS；零 project() 依赖
│   ├── domain/                   领域模型与 repository 接口；依赖 core:common
│   ├── data/                     Room/SQLCipher、DataStore、repository 实现；依赖 common/domain/sync/crdt
│   ├── crdt/                     CRDT 引擎；依赖 core:sync
│   ├── sync/                     同步协议与快照；被 data/crdt 使用
│   ├── ui/                       共享 Compose 组件、布局、主题；依赖 common/designsystem
│   ├── designsystem/             设计 token 与基础视觉规范
│   └── testing/                  测试 Fake/TestDataFactory；仅供测试源码消费
├── feature/
│   ├── browser/                  文件浏览、SAF、FTP/SFTP、Git、代码片段
│   ├── editor/                   Sora、Markdown/富文本、LSP、diff、标签页、编辑仓库
│   ├── settings/                 应用/编辑器/无障碍设置
│   ├── stats/                    使用统计、成就、个人页
│   └── terminal/                 PTY/Proot、会话管理、终端 UI 与前台服务
├── benchmark/                     Macrobenchmark 与文件读写基准；自 instrument，不依赖 :app
├── build-logic/                   Gradle convention plugin
├── server/                        可选实验性 Python CRDT/integrity/sync 服务
├── scripts/                      构建、门禁、R1 adb E2E 等仓库级脚本
└── docs/                         公开文档、ADR、发布与安全说明
```

实际依赖边：

- `:app` 组合所有 `:feature:*` 与 `:core:*`，是唯一 Android application 模块。
- `:core:common` 不依赖其他项目模块；业务代码不得反向放入 common。
- `:core:domain` 只依赖 common；`:core:data` 依赖 common/domain/sync/crdt；`:core:crdt` 依赖 sync。
- `:feature:editor` 运行期依赖 common/ui/designsystem/data/domain/settings，测试依赖 core:testing。
- `:feature:browser` 依赖 common/ui/designsystem/data/domain/settings。
- `:feature:terminal` 只依赖 common/ui；PTY native 桥位于模块 `src/main/cpp/`。
- `:feature:settings` 依赖 common/designsystem/ui；`:feature:stats` 另外依赖 data/domain/sync/editor/settings。
- `:benchmark` 依赖 common/data/domain/ui 与 feature:editor/browser，用 UiAutomator 操作已安装的目标包，不直接依赖 `:app`。

机械守卫 `.github/scripts/check_module_direction.py` 当前执行 R1–R7：core 不依赖 feature/app、feature 不依赖 app、core 子图无环等。它仍允许 feature 之间互依；`feature/editor` 的“只允许 core:* + feature:settings”是模块级本地约定，尚未机械特判。

## 3. 关键入口与数据流

### 应用启动

`AndroidManifest.xml` 的 LAUNCHER 是 `SplashActivity`；`DraftPeekApp` 负责 Hilt、日志、崩溃处理、安全与插件延迟初始化；`MainActivity` 设置 Compose 主题和窗口；`DraftPeekNavHost` 以 Browser 为起点注册 Editor、Terminal、Settings、Stats 等路由。

### 编辑器

```text
文件 URI
→ EditorViewModel.loadFileFromUri()
→ EditorRepositoryImpl.readFile/readFileWithProgress()
→ AppFileManager（内部文件）或 ContentResolver（SAF）
→ EditorStateManager.loadContent()
→ SoraEditorWrapper / MarkdownRichEditor / Markdown preview
→ onContentChanged() 更新 liveContent
→ saveCurrentFile() 按视图模式选择 liveContent 或原生编辑器内容
→ EditorViewModel.saveFile()
→ EditorRepositoryImpl.writeFile()
```

R1 富文本保存的不变量：WYSIWYG/PREVIEW 以 `liveContent` 为准；EDIT/SPLIT 先 `forceSyncContent()` 再读原生编辑器。当前写盘为直接覆盖，原子写与保存期间编辑交错仍属已知风险。

### 终端

```text
TerminalScreen
→ TerminalViewModel
→ TerminalService（前台保活）
→ TerminalSessionManager
→ TerminalPtySession + pty_bridge.c（优先）
→ ProcessBuilder 管道（PTY 不可用时回退）
→ TerminalTextBuffer（有界文本）→ StateFlow → Compose
```

Proot 是用户态路径转换层，不是安全沙箱；子进程仍以应用 UID 运行，并可访问启动参数绑定的 `/sdcard`、`/dev`、`/proc`、`/sys`。前台服务销毁或 ViewModel 清空时会 `destroyAll()`，当前没有跨进程死亡恢复会话的持久化机制。

### Benchmark

`StartupBenchmark`、`EditorInputBenchmark`、`EditorScrollBenchmark` 通过真实 LAUNCHER 路径操作目标包；`FileReadBenchmark` 直接调用 repository。新增的 `benchmarkEditorRichTextSaveRoundTrip` 使用真实 `EditorRepositoryImpl` 对内部 Markdown 文件做保存→读回，并断言内容一致。

## 4. 外部依赖

以下条目均取自仓库内真实配置（`gradle/libs.versions.toml`、`gradle/wrapper/gradle-wrapper.properties`、`server/requirements*.txt`、`.github/workflows/`），版本以这些文件为准。

- **构建工具链**：JDK 17、Gradle 9.9.4（wrapper 锁定并带 `distributionSha256Sum` 校验）、AGP 9.5.3、Kotlin 2.4.21、KSP 2.3.14、compileSdk 37 / targetSdk 36 / minSdk 26、Build Tools 37.0.0；`app`（`native_security.so`）与 `feature:terminal`（`pty_bridge.c`）的 CMake 工程要求 CMake 3.22.1 + NDK 27.0.12077973，支持 ABI 为 arm64-v8a / armeabi-v7a / x86_64。
- **Android / Kotlin 运行库**（版本目录统一管理，按模块在 `build.gradle.kts` 声明）：Jetpack Compose（BOM 2025.04.01、Material3 1.3.0、Navigation Compose 2.10.2）、Hilt 2.60.1、Room 2.8.5 + SQLCipher 4.20.0（`core:data`）、DataStore 1.3.0、Kotlin Coroutines 1.11.0、OkHttp 5.5.1 / Retrofit 2.11.0（`core:data`）、`sora-editor` 0.24.7、Tree-sitter binding 4.3.3、LSP4J 0.22.0（`feature:editor`）、CommonMark 0.33.0（`core:common`）、JGit 6.10.1（`core:common` / `feature:browser`）、Apache POI 5.5.1（`core:common`）、Commons Net 3.13.0 与 JSch 0.2.24（`feature:browser` 的 FTP/SFTP）、PF4J 3.16.1（`core:common` 插件加载）、Coil 2.7.0、Timber 5.0.1、Dropbox Core SDK 5.1.0 与 Play Integrity 1.6.0（`app`）。安全存储为自研 `SecureFileStorage` / `SecurePreferences`（Android Keystore AES-256-GCM），未使用 `security-crypto`。
- **`server/`（实验性 Python 服务，非 Android 构建依赖）**：`server/requirements.txt` 精确锁定 FastAPI 0.165.0、uvicorn 0.54.0、websockets 14.2、pycrdt 0.14.13、aiosqlite 0.22.1、httpx 0.28.1 等；传递闭包见 `server/requirements-lock.txt`，测试依赖见 `server/requirements-dev.txt`（pytest 9.2.0、ruff 0.17.6、pip-audit 2.10.1）。
- **可选远端服务**（默认关闭或仅用户配置后启用，均不在启动链上）：FTP/FTPS、SFTP/SSH、Git 远端（JGit）、Dropbox 同步端点、Play Integrity 校验、LSP 语言服务进程、`CRASH_REPORT_URL` 崩溃上报端点（默认关闭）。
- **CI / 门禁工具**（`.github/workflows/`）：GitHub Actions（全部钉 40 位 commit SHA）、CodeQL、gitleaks、self-purify 复用组织工作流、CodeRabbit（`.coderabbit.yaml`）。

## 5. 构建、运行与测试命令

前置：JDK 17、Android SDK 37（compileSdk 37 / targetSdk 36 / minSdk 26）、Build Tools 37.0.0、NDK 27.0.12077973 + CMake 3.22.1、Gradle 9.9.4（wrapper 管理；AGP 9.5.3、Kotlin 2.4.21）；`local.properties` 提供本机 SDK 路径。终端与 R1 脚本还需要 `adb`，R1 脚本需要 PowerShell 7。

```bash
# 全部 flavor 的 debug APK
./gradlew assembleDebug

# 单变体快速构建
./gradlew :app:assembleProductionDebug

# 全量单元测试
./gradlew test

# 受影响模块聚焦测试
./gradlew :feature:editor:testDebugUnitTest --no-daemon --no-configuration-cache
./gradlew :feature:terminal:testDebugUnitTest --no-daemon --no-configuration-cache

# Lint（app 有 flavor，不存在 lintDebug）
./gradlew lintDevDebug

# 编译 benchmark androidTest
./gradlew :benchmark:compileDebugAndroidTestKotlin

# 业务 instrumented 测试（需已启动模拟器/真机）
./gradlew connectedDebugAndroidTest -x :benchmark:connectedDebugAndroidTest

# R1 富文本保存 E2E：只允许一次性模拟器，不自动卸载
pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/check_r1_save_regression.ps1

# 带待测 APK 的 R1 E2E（仅覆盖安装）
pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/check_r1_save_regression.ps1 \
  -Apk app/build/outputs/apk/production/debug/app-production-debug.apk

# 使用独立 dev flavor，避免触碰已安装 production 包的数据
pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/check_r1_save_regression.ps1 \
  -Package com.draftpeek.dev -Apk app/build/outputs/apk/dev/debug/app-dev-debug.apk

# 单条富文本保存性能基线（需目标包已安装、设备/模拟器可用）
./gradlew :benchmark:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.draftpeek.benchmark.FileReadBenchmark#benchmarkEditorRichTextSaveRoundTrip

# 模块方向守卫与性能门禁清单
python .github/scripts/check_module_direction.py
python benchmark/check_performance_gate.py --list

# 覆盖率报告与 ratchet（CI 额外加 --ratchet）
./gradlew :app:jacocoTestReport
python scripts/check_coverage_gate.py
```

`benchmark` 当前只有 `debugAndroidTest` 测试变体，不存在 `connectedBenchmarkAndroidTest`。CI macrobenchmark 会先安装 production release 目标包并预置 onboarding/agreement/seed file；本地运行需复刻相同前置。模拟器读数当前用于 smoke/趋势，`performance-baseline.json` 的硬门禁环境与 CI 执行面仍待统一。

## 6. 测试分层与验收边界

| 层 | 入口 | 覆盖 |
|---|---|---|
| JVM 单元测试 | `./gradlew test` / 模块 `testDebugUnitTest` | 状态管理、repository 纯逻辑、分词、安全校验、模板与迁移 |
| Robolectric/Compose 组件测试 | 模块 `testDebugUnitTest` | Android 资源与 Compose 挂载；Robolectric 用 JUnit4 风格 |
| Instrumented | `connectedDebugAndroidTest` | Compose UI、文件创建/打开、WYSIWYG 挂载与降级 |
| R1 adb E2E | `scripts/check_r1_save_regression.ps1` | 脚本独占种子 Markdown→列表打开→原生输入→富文本追加→预览→保存→强停→重开→磁盘断言 |
| Macrobenchmark | `:benchmark:connectedDebugAndroidTest` | 启动、输入、滚动、文件读写；产出 benchmarkData JSON |
| 静态/结构门禁 | `check_module_direction.py`、lint、Spotless、覆盖率、CodeQL、gitleaks | 依赖方向、格式、覆盖率、静态安全与密钥扫描 |

R1 脚本的安全边界：拒绝非模拟器、禁止自动卸载、只用 UUID/时间戳测试文件、失败保留宿主诊断 artifact、最终只删除本脚本创建的精确文件。脚本当前未接入 CI workflow，仍是手动/调度入口。

性能基线用例 `benchmarkEditorRichTextSaveRoundTrip` 已建立可执行入口；首次设备测量后再决定是否写入 `performance-baseline.json` 硬阈值，不在无实测时伪造基线。

## 7. 可观测性与非目标

- `CrashMetrics` 当前统计本机 Java 未捕获崩溃，分母是 Application 进程启动次数，不是前台用户会话；无 ANR/native tombstone 采集，`CRASH_REPORT_URL` 默认关闭。
- `PerformanceBenchmark` 记录 file_open/file_save 等耗时，但 Release 仍会调用，样本列表无上界；当前没有生产导出/CI 消费闭环。
- `benchmark/RuntimePerformanceMonitor` 位于 benchmark 模块，不是应用运行时监控 owner。
- 日志与崩溃上报不构成内容脱敏保证；终端命令、URI、路径和异常消息仍需调用方自行最小化。
- 本文不把 Proot 描述为安全隔离，不把本地崩溃抽样描述为远端灰度门禁，也不把静态 CI 配置描述为已执行结果。

## 8. 变更影响面

| 改动 | 必须同步检查 |
|---|---|
| app 入口/导航/安全 | 本文入口、Manifest、导航测试、安全负向测试 |
| core/domain/data | repository 接口、Room 迁移、依赖方向、模块单测 |
| editor 保存/预览 | R1 E2E、RoundTrip/状态测试、FileReadBenchmark、SAF 真机路径 |
| terminal 会话/native | PTY 生命周期、权限/Receiver、前台服务、设备测试 |
| benchmark/阈值 | 设备环境、benchmarkData、performance-baseline.json、check_performance_gate.py、CI 入口 |
| 新模块/新依赖 | settings.gradle.kts、版本目录、锁文件、覆盖率基线、CODEOWNERS、结构守卫 |
