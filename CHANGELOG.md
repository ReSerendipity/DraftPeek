# Changelog

本项目所有重要变更均记录在此文件中。

格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

---

## [Unreleased]

### Changed
- 工具链与依赖全量升级：AGP 9.5.3、Gradle 9.9.4、Kotlin 2.4.21、KSP 2.3.14、Build Tools 37.0.0、compileSdk 37（targetSdk 仍 36）（`28a7024`），并同步 Gradle / server 依赖组升级（`9a56956`、`6cab9f8`、`380755a`）
- 治理 / CI / 文档合并条目：第三方 Actions 全量钉 40 位 SHA（`658083b`）、self-purify 调用更新 pin（`d51910e`）、新增 CodeRabbit 评审配置（`dc7a6ac`）、dependabot 冷却期与社区指针文件（`5a3c0a7`）、历史脚本本机路径脱敏与模块级 AGENTS.md 迁移（`1bf63ae`）

### Fixed
- 修复 `unzipper` 的 Zip Slip 高危告警：通过 overrides 锁定修复版本（`efb47ce`）
- 修复 `server/requirements-lock.txt` 中 `pydantic_core` 版本冲突（`1b21e3c`）
- 发布链新增标准单文件 `.sha256` sidecar 与聚合 `SHA256SUMS.txt` 资产，并落 §10.5 发布验证记录（`f40b75f`）
- 补充 `core/crdt` 与 `core/sync` 的 `androidTestUtil` 锁定状态（`12e3f87`）
- 新增 R1 富文本保存端到端回归脚本并同步架构 / 发布文档（`550d652`、`1b1242d`）

## [1.1.2] - 2026-11-16

> 修复 Markdown 富文本编辑后保存丢失改动的问题；`v1.1.1` 的发布物早于修复提交 `0fff644`，未包含此修复。

### Fixed
- 修复富文本（WYSIWYG）/预览模式下保存仍读原生编辑器旧内容，导致「富文本编辑 → 保存」把旧内容写回磁盘：保存按当前视图模式解析内容源，WYSIWYG/PREVIEW 以状态管理器实时内容为准
- 修复富文本编辑后切回编辑/分屏时原生编辑器仍展示旧内容：编辑/分屏模式按实时内容回灌，并让富文本编辑器识别自身回灌、避免被重置

## [1.1.1] - 2026-11-16

> 修复 `v1.1.0` 的启动路径回归；该问题会让 release APK 在启动阶段被自身安全模块 SIGKILL，Macrobenchmark 无法确认 activity launch completion。

### Fixed
- 移除 `native_security.c` 中已失效的 `AiDetector.nativeQuickDexChecksum` JNI 注册表与注册块，并删除对应 ProGuard keep，避免 `RegisterNatives` 找不到方法后触发进程异常
- 修复 `AntiDebug` 在 x86_64 模拟器上把系统自带 `libndk_translation.so` 与 `su` 误判为 Zygisk/Root 的问题：模拟器仍计 3 分，但 root/zygisk 仅在非模拟器计分，真实设备策略不变
- 将 Release Macrobenchmark job 的 timeout 从 60 分钟放宽到 90 分钟，覆盖 13 个用例约 46 分钟的实测耗时

## [1.1.0] - 2026-11-15

> 本版收录 `v1.0.33`（`4e37384`）以来的 41 个非合并提交；下面只列用户可感知的功能与修复，
> 治理 / CI / 文档类改动合并成一条。

### Added
- 终端：真 PTY 会话——新增 forkpty/openpty JNI 桥与 `TerminalPtySession`（master fd + reader/writer/waiter 三线程），`TerminalSessionManager` 改为 PTY 优先、管道回退；`resize` 接 `TIOCSWINSZ`，真机验证 `stty` / `vim` / Ctrl-C 通过
- 插件：加载签名/哈希信任闸门（fail-closed）——新增 `plugin_trust.json` 信任清单，校验 APK 全部签名者与 DEX 文件 SHA-256、路径与大小约束；默认空清单拒绝动态插件
- 插件：DEX 类级扫描与受限 API 准入——纯 Kotlin 解析 DEX header/string_ids/type_ids/class_defs，导出定义类与引用类型；信任清单 v2 新增 `allowedClassPrefixes`（必填）与 `restrictedClasses`，`PolicyEnforcingDexClassLoader` 做运行时二次校验（447 个单测通过）
- 关于与安全页新增「检查更新」行（`AboutSecurityScreen`），点一次即查 GitHub Releases 最新版并给出三种结果：有新版本弹窗（含版本号、Release 说明、「去下载」打开 APK 资产）、已是最新提示、检查失败提示；`UpdateChecker` 由此从零调用死代码变成真入口
- `core:common` 新增 `UpdateVersion`（纯逻辑版本号比较，无 Android 依赖）与 8 条 JVM 单测；新增真机 Compose 测试 `app/src/androidTest/.../AboutSecurityUpdateDialogTest.kt`，覆盖「点检查更新 → 弹窗 → 取消」与「已是最新不弹窗」

### Changed
- 安全与编辑：AI 防护三态语义收口，文件页补齐 SAF 权限态，编辑器工具栏布局修正
- 治理与 CI（合并）：根 `CONTRIBUTING.md` / `CODE_OF_CONDUCT.md` 交回 `ReSerendipity/.github` 继承；坑点台账迁至随仓分发的 `docs/project/KNOWN_GOTCHAS.md`（`docs/agents/GOTCHAS.md` 转为本地历史分片），pre-push 台账门禁同步指向新路径；`app/build.gradle.kts` 与 Kotlin 源码按 Spotless/ktlint 全量对齐

### Fixed
- 修复 `UpdateChecker` 三处会让入口不可用的问题：① 命中 6h 缓存时把 `downloadUrl` / `htmlUrl` / 说明全丢成 null，用户点「有新版本」拿不到下载地址；② 5xx 重试分支用 `return@use` 只跳出 `use` 块，重试形同空操作；③ 逐段 `toIntOrNull()` 把 `1.0.33-dev` 的 `33-dev` 记成 0，导致 dev 包永远被判成「比 1.0.33 旧」而天天提示更新
- `UpdateChecker` 默认仓库从占位 `Doro` 改回 `ReSerendipity/DraftPeek`，此前即便接上入口也会 404
- 修复 R8 混淆打断 JNI 类查找导致发行包 native 层整体失效
- 修复 marked v12 入参不兼容导致预览标题/列表渲染成空元素
- 补齐 ja / ko / zh-rTW / zh 全部缺失词条，本地化基线收紧到 0
- DEX CRC 基线改为构建期真接线，运行时校验不再被跳过

## [1.0.33] - 2026-10-29

> 本版收录 `v1.0.32`（主干等价提交 `957e0e3`）以来的 147 个非合并提交。下面只列用户可感知的
> 功能与修复；治理 / CI / 文档类改动合并成一条，不逐条罗列。

### Added
- 文件浏览器：新增文件重命名（文件行 ⋮ 菜单）；历史记录的危险操作收进 ⋮ 菜单并按时间分组吸顶，同时补回重开入口；示例文件支持复制，语言列表支持按名称搜索（屏 07–11）
- 文件浏览器信息架构改为三层（虚拟文件夹 / 文件夹内 / 文件详情），文件行与片段库的交互与视觉统一
- 编辑器：查找面板改为停靠键盘上方的底部弹层，支持 ↑↓ 逐条跳转与「全部替换」二次确认；搜索面板显示匹配计数 `n/N`；状态栏显示「未保存 · N 行改动」；溢出菜单三组化、Quick Settings 升入顶栏、保存按钮置灰、状态条改造（屏 15–18）
- 设置：编辑器设置、实验室（按三分组分块）、关于与安全各自独立成页；无障碍页迁入设置模块（屏 21–23）
- Me 页：身份区五态（未登录态仍可编辑本地资料）、成就卡等级进度条；统计摘要并入「统计」区（屏 20）
- 首次启动引导统一为 01–04 屏；协议确认改为底部弹层，内嵌可折叠条款与文档链接（屏 01–05）
- 稳定性：自建 AppLogger 应用日志 / 崩溃上报与 R8 mapping 归档；`CRASH_REPORT_URL` 默认空串即关闭上报，崩溃观测仍为「仅本地」口径（见 `docs/release-governance.md` §3.2）
- 同步（阶段 B 底座，界面入口仍未开放）：新增 `core:crdt`（LWW 合并 + JSON 编解码）与 `core:sync`（状态机 + Git 传输层 + 协调器），均可在 JVM 单测覆盖
- 门禁：新增 `scripts/check_branch_protection_doc.py`，把「`docs/CODING_STANDARDS.md` 第 2 节 vs `docs/ci/branch-protection.json`」变成可重复执行的检查（同一条漂移已两次靠人工回填收口，按 `sig:branch-protection-doc-live-drift` 第二次禁止同方向再试）。期望值全部从 JSON 派生：要求本节点名单一来源、把必需检查名单委托给 `contexts`、**不得复述条数**、写明 `enforce_admins` 豁免、并引用 JSON 里真实存在的 `_measured_at` / `_meets_reality`；「小节缺失 / JSON 解析失败」用退出码 2 与「检查不过」分开。已接入 `.github/workflows/docs-consistency.yml`（新增 `bp-doc` job 与两条 PR 触发路径），维持非必需检查分级。「本 JSON vs 远端实况」仍由只读 `scripts/apply_branch_protection.py` 判。7 臂矩阵已验：正控 rc=0，复述条数 / 不点名 / 无实测标记 / `enforce_admins` 反了 四种反例均 rc=1，两种故障臂均 rc=2
- 文档：`docs/VERSIONING.md` 新增 §3.4「版本号 → 主干修订对照与 tag 可达性核查」——登记 `1.0.31` / `1.0.32` 的 tag 提交、内容树与主干等价提交（`d1f4bf0` / `957e0e3`）三元组、三条只读复核命令与「重指向 tag 需单独授权」边界；§3.3 与 §4.1 改为按该表选回退点，§7 检查清单补 tag 可达性一项（Harness finding `release-version-tags-unreachable-from-main`）

### Changed
- 发布包 ABI 裁剪为 arm64-v8a / armeabi-v7a / x86_64（移除 x86，x86_64 保留供 CI macrobenchmark），APK 体积基线登记为 ≈35.2 MB
- 模块依赖倒置：`core/domain` 只保留接口与 model，实现下沉到 `core/data`；新增 R1–R7 依赖方向守卫并接入必需检查
- 巨型文件按职责拆分：`FileBrowserScreen.kt`、`EditorScreen.kt`、`SoraEditorWrapper.kt`、`ProfileScreen.kt` 等，行为不变；新增 `ui/sora` 目录单文件 ≤2000 行门禁
- 同步入口按钮暂以「开发中」提示降级（阶段 B 未接线，避免空转）
- 英文文案补齐 28 个缺失键，并加 locale 对齐棘轮闸与 string-resources CI
- 治理与 CI（合并）：发布总纲收口为 `docs/release-governance.md`（原 `docs/VERSIONING.md` 收敛为指针），撤掉 GPG 分离签名链路；`release.yml` 拆 build / publish / benchmark 三 job（dispatch 变真 dry-run、benchmark 腿接 preseed、缺产物硬失败）；Macrobenchmark 恢复为发布门禁（`startup.cold` 941.5ms +20% 容差）；并接入分模块覆盖率 ratchet、docs 一致性（含分支保护文档机器比对）等检查
- 文档：`docs/CODING_STANDARDS.md` §2 的 main 交付闸门表述与 `docs/ci/branch-protection.json` 的实测记录对齐——写明非 admin 必须走 PR + 1 审批 + 三项必需检查、owner/admin 因 `enforce_admins=false` 免 PR 直推且该路径不经远端必需检查，因此本地钩子与 server pytest 是直推前唯一阻断点，并给出只读漂移核查命令（Harness finding `main-direct-push-policy-contradicts-branch-protection`）

### Fixed
- 「Me」主标签必崩：补 `profile_theme_import_count` 的 `%1$d` 转换符
- 编辑器搜索：修正相邻匹配下的序号误判，↑↓ 导航不再停在同一条
- 文件浏览器：新建文件弹层改为键盘安全布局，键盘升起时主按钮不再被裁切；冷启动收养已持久化的 SAF 目录授权，不再退回「暂无文件」；顶栏状态描述改用字符串资源，修复硬编码 i18n 回退
- 设置：编辑器设置 / 实验室 / 关于与安全三个新子页面的顶栏与内容重叠
- 终端：权限名改用 `${applicationId}` 占位符，修复三 flavor 同时安装时的权限冲突
- 依赖与安全：`certifi`（PYSEC-2026-4320）、`brace-expansion`、`image-size` 等升级关闭已知告警；debug 变体补 `CRASH_REPORT_URL` 字段，修复 devDebug 编译回归
- 文档：`README.md`「测试与覆盖率」的聚合单测入口由 `./gradlew testDebugUnitTest` 改为 `./gradlew test`（与 CI 实跑命令一致），补 `:app:testDevDebugUnitTest` 示例并加 flavor 任务名口径说明——原写法不会执行 `:app` 的任何单测（含 `app/src/test` 下 7 个安全/完整性用例），却被注释为「全部单元测试」（Harness finding `readme-aggregate-test-command-skips-app`）
- 门禁：`scripts/check_no_hardcoded_paths.py` 修 GBK 解码崩溃——`_files_from` 原先用 `text=True`，Windows 下按本地码（简中=GBK）解 `git … -z` 输出的原始 UTF-8 路径，仓内只要有非 ASCII 文件名就让读线程抛 `UnicodeDecodeError`、`stdout` 变 None，`--all` 因此恒崩（`AttributeError` at line 60）；默认模式只是当下暂存文件恰好全 ASCII 才没炸。现改为取 bytes 后按 UTF-8 解码；并区分「git 调用失败」与「没有文件要查」——前者退出码 2 中止（旧行为是空清单 → 绿灯）；同时打印扫描对象个数，让绿灯能自证覆盖面。反例验证：暂存一个含本机绝对路径、文件名用中文的文件，默认模式与 `--all` 均 rc=1 点名；撤除后恢复 rc=0
- 门禁：`scripts/check_spec_refs.py` 不再把「没跑」说成「CI green」——family auditor 在本仓外（`docs/CODING_STANDARDS.md` 第 3 节记为需逐步消除的外部依赖），缺席时退出码仍为 0（设计内降级，不改判定强度），但措辞改为 `[spec-refs] SKIPPED … 本轮 0 个规范引用被校验`，在 GitHub Actions 里另发 `::warning::` 注释，使「这一项未运行」在日志与 CI 界面可见
- 门禁：`.githooks/pre-push` 的 gitleaks 步骤不再把「工具/配置故障」误报成「检出泄露」——`--source`/`--config` 改用相对路径（Git-Bash 下 `$(pwd)` 给出 `/c/…`，Windows 原生 gitleaks 打不开配置即以 FTL 退出，旧判断 `if ! gitleaks …` 一律读成泄露），并用 `--exit-code 2` 把结果分成三类：0 未检出 / 2 检出泄露（仍拒绝）/ 其余为故障（仍拒绝，按 fail-closed），另加 `gitleaks.toml` 可读性守卫。闸未弱化：三类各自的判定与反例验证见 `FIX_LOG.md` 2026-10-17

## [1.0.32] - 2026-09-24

> 本版收录 `v1.0.31`（tag `74e4a8a`）之后的 14 个 PR。`v1.0.31` 的 draft Release 从未发布，
> 因为它构建自的 tag 树不含下面第一条（无 WebView 设备的预览降级）——用户拍板不发旧包，改切本版。

### Added
- `app` 的 release 清单声明 `<profileable android:shell="true"/>`，让 Macrobenchmark 能在非 debuggable 的 release 包上读帧（仅声明、不改运行行为，API < 29 平台忽略）（#98）
- CI 门禁 `server` 依赖锁可解析性检查（blocking），用于把"锁文件写坏"挡在合并前；`security.yml`（#94）
- GPG Release 分离签名链路与公开验证密钥 `release-signing-public-key.asc`（`gpg-signed-release.yml` 在 `GPG_PRIVATE_KEY` 未配置时以 notice 跳过，不影响发版）（#89、#84）
- 版本一致性本地预检 `precheck.ps1` 与其测试覆盖 `tests/test_version_consistency.py`（#84）

### Changed
- 发布链路顺序调整：`release.yml` 先产出 draft Release（APK + AAB + `.sha256` + Release 正文），再跑 Macrobenchmark。此前 benchmark 排在创建 Release 之前，它一红就连带跳过 checksums 与 draft 生成，等于性能测试卡住发版（#88）
- Macrobenchmark 用例不再依赖 Hilt：`FileReadBenchmark` 去掉 `@HiltAndroidTest` / `HiltAndroidRule` / `@Inject`，改为直接构造 `EditorFileRepositoryImpl`；`:benchmark` 相应摘除 `hilt-android-testing` 与失活的 multidex 并重建 `gradle.lockfile`（#98）
- `docs/RELEASE_CHECKLIST.md` §2 改口径：把"release.yml 全链路绿（含 macrobenchmark）"拆成"建 Release 之前全绿"为真门禁，benchmark 明确标注当前不是门禁（#91）
- Dependabot：`/server` 的 minor-and-patch 组 3 项依赖升级（#92）；全量 `pip-audit` 从合并门禁降为非阻塞提示，避免上游 advisory 阻塞与锁无关的 PR（#97）

### Fixed
- 编辑器 Markdown 预览在**没有 WebView provider 的设备**上不再一点开就崩：检测 provider 不可用时降级为原生预览并提示「当前设备没有可用的 WebView，已切换为原生预览（公式 / 流程图 / 代码高亮暂不可用）」，新增 `editor_preview_no_webview` 文案并同步 zh / zh-TW / en / ja / ko 五个 locale；同时补上 WebView 渲染进程崩溃后的恢复路径（`onRenderProcessGone` 后复位状态并允许重渲染）（#80，#98）
- `release.yml` 按 flavor 取构建产物路径（有 `productFlavors` 后 `app/build/outputs/apk/release/*.apk` 这一层不存在，产物上传与校验都取不到文件），并新增 `workflow_dispatch(tag)` 逃生口，使 workflow 自身修复不必再靠挪 tag（#83）
- `/dev/kvm` 权限恢复补齐到 `android.yml` 的 Macrobenchmark job 与 `release.yml` 的 benchmark 步骤（此前只写在 `.github/actions/instrumented-tests` 里）。缺失时模拟器退回软渲染、轮询 `sys.boot_completed` 到超时并以 exit 224 收场，长期被当成随机抖动；`release.yml` 侧改为内联执行，因其按 tag 树检出、无法引用该 tag 里尚不存在的本地 action（#85、#86）
- `release.yml` 的 benchmark `script:` 压成单行自闭合命令：`android-emulator-runner` 会把 `script:` 逐行交给 `/usr/bin/sh -c`，跨行 `if/fi` 被拆进两次调用后报 `Syntax error: end of file unexpected` 并以 exit 2 收场，脚本从未真正执行过安装（#90）
- `server` 依赖锁中 `pydantic` 与 `pydantic-core` 的配对被分组升级拆坏，并在 `.github/dependabot.yml` 增加忽略规则防止复发（#93）
- 夜间档 Macrobenchmark 的 job 从未安装被测应用：它只跑 `:app:assembleRelease`（只构建不安装），而 `:benchmark` 是自 instrument 的 library 模块、`connectedDebugAndroidTest` 只装测试 APK，因此 target 包 `com.draftpeek` 一直缺席，13 条用例成批报 `Unable to find target package com.draftpeek, is it installed?`；`android.yml` 里那句「被测应用由上一步 assembleRelease 安装」是假注释。现按 `release.yml` 已验证的单行写法在 `script:` 内安装 production release APK，并订正注释（#99）

## [1.0.31] - 2026-09-20

### Added
- 新增 `.mailmap` 历史身份归并与 `docs/` 治理执行总结（钩子四级回退 / 日志落点 / 约定速查），并在 README 增加「分发边界」小节，说明 `AGENTS.md` 家族为仅本地保留、有意不入库，缺少它属预期行为
- 新增 `README.md` 项目说明文档
- 新增 `local.properties.example` 配置模板
- 新增 `CHANGELOG.md` 更新日志
- 新增 `docs/README.md` 文档索引与目录结构速览（原列 `docs/ARCHITECTURE.md` 实际未创建，2026-09-17 从本清单移除并指正）
- 新增 `scripts/` 辅助脚本目录（build-debug、build-release、run-unit-tests、install-on-device、clean-project、package-release）
- 新增 `.env.example` 环境变量模板
- 清理根目录 40+ 临时日志文件
- 更新 `.gitignore` 排除临时日志文件
- 交叉补齐文档锚点（D2）：README 项目结构树补列 `core/crdt`、`core/sync`、`feature/knowledge`（标记未接入 settings.gradle）；模块依赖图对齐实际 `build.gradle.kts` 声明依赖；修正 `FILEMAP.md` 路径、`repos/`（计划未实现）、`scripts/coverage.sh`（不存在）与 `core-network`（无对应模块）等不一致

### Changed
- 删除根 `CONTRIBUTING.md`，社区健康文件交回组织级 `ReSerendipity/.github` 继承。PR #71 把它加回根目录后，main 的 `自净化检查（非阻塞）` job 持续 failure，只因该 job 非阻塞而 workflow 整体显示 success，长期无人发现
- 依赖坐标全面集中至 `gradle/libs.versions.toml`：清除 7 个模块 12 处硬编码版本，并对齐 `androidx.test.ext:junit`（benchmark 1.1.5 → 1.2.1）与 `androidx.test:runner`（benchmark 1.5.2 → 1.6.2）跨模块漂移
- 依赖锁定升级为 `LockMode.STRICT`：为全部 15 个项目生成 `gradle.lockfile`（此前仅 app 与 root 有锁，其余模块缺锁静默通过），新依赖绕过版本目录将直接构建失败
- README 环境要求与实际工具链对齐（AGP 8.8.0→8.10.1、Gradle 8.13→8.14.3、Android Studio Meerkat 2024.3.2+）
- `bumpVersion` 任务输出提示：tag 推送目标由 `origin` 改为 `private` 远程（原提示若照做会把私有 main 历史带入公开仓库）【注：2026-09 双仓双分支体系已废止、仓库全量公开，本提示与 `private` 远程不再适用】
- 数据库迁移策略 §5 紧急回滚改写：移除不存在的 Play Console 能力，按真实分发渠道（GitHub Release）重写止损步骤

### Security
- 收口 CodeQL error 级告警中的 4 处真实输入面（#73）：`sync_server` 的 `download_file` 原先调用 `_resolve_safe_path()` 却**丢弃返回值**、实际按 DB 里的 `storage_path` 读盘（元数据一旦被改写即可把读取路径带出存储目录），现改为只读校验后的 `safe_path`、DB 值仅作纯字符串核对；路径校验改逐段构造并拒绝控制字符；用户可控值经 `_for_log()` 剥离 CR/LF 与控制字符后再入日志；batch 的两处 `except Exception` 不再把 `str(e)` 回显客户端；`markdown-preview.html` 的 `file` 查询参数加协议 / host / `.md` 三重白名单；`TerminalService` 两处 PendingIntent 显式 `setPackage`。error 级 open 告警 **16 → 0**（14 条由重扫自动判 fixed，9 条按绑定理由记为 mitigated）
- 新建发布签名密钥并接通发布链路：仓库原 `release.jks` 经全量核查确认不可得（本机全盘无 `.jks`、`local.properties` 无 `RELEASE_*`、GitHub secrets 为空，`release.yml` 在缺 secret 时硬失败），故生成新密钥（RSA-3072 / PKCS12 / 有效期 30 年 / 别名 `draftpeek-release`，证书 SHA-256 指纹 `08:17:77:13:73:A8:95:6F:AB:91:46:0D:CB:E4:F7:46:00:52:8D:9C:E1:83:F2:CC:CC:17:70:6B:C2:B9:FA:64`）并配置 `RELEASE_STORE_FILE_BASE64` / `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`。**自本版本起为新的签名身份**，此前若有以旧密钥签名的分发件，无法覆盖升级，需卸载重装
- 修复发版链路签名缺陷：`release.yml` keystore 解码路径与 `app/signing.gradle` 的 app/ 相对解析不一致（旧实现解码到仓库根，正式发版必然找不到密钥）
- CI 新增三处版本一致性硬门禁（`scripts/check_version_consistency.py`：tag == CHANGELOG == gradle.properties == README 声明 == versionCode 公式），并前移到 test/lint 之前 fail-fast
- APK 签名默认仅启用 v2+v3（关闭 minSdk 26 下冗余的 v1/JAR 签名）
- pre-push hook 新增红线硬拦截：拒绝向 `origin` 推送 `main`（任何方向），防止 2026-09-02 类误推事故复发
- 新增自托管下载页基座与版本更新清单契约（`docs/deploy-download-page/`），渠道决策待定

### Fixed
- 修复 nightly instrumented 的两层确定性失败（#72 / #75）：① `WysiwygRenderVerificationTest` 断言的 `test_tag_markdown_preview` / `test_tag_markdown_rich_editor` 在生产码里从未声明（全仓 `app|core|feature` 的 `src/main` 中 `testTag` 命中数为 0），该类 8 条用例自 2026-08-27 写下起从未通过；② `:feature:terminal` 声明了 `testInstrumentationRunner` 而 androidTest 类路径没有 `androidx.test:runner`，设备侧在 instrumentation 绑定阶段即 `ClassNotFoundException` 崩溃，gradle 中止后连带让 `:app` 永远排不到。判据用同 runner 的 A/B 对照：`feature_editor` 由 `tests=12 failures=8` 变 `failures=0`，main 全矩阵复验中 API 30 / 34 两档首次转绿
- 修复 CodeQL 慢性红灯（创建即红，自 `ci: add codeql analysis` 每跑必败）：manual build-mode 下 `codeql-config.yml` 的 `build-command` 字段不被 `github/codeql-action/analyze` 执行；且 `Cache Gradle wrapper` 步骤恢复的 build cache 让 `compile*Kotlin`/`compile*JavaWithJavac` 命中 `FROM-CACHE`，CodeQL tracer 抓不到源码 → 改为 workflow 内 `Initialize CodeQL` 与 `Perform CodeQL Analysis` 之间显式 `./gradlew assembleDebug --no-daemon --no-build-cache --no-configuration-cache --rerun-tasks`，run `34591254159` 三语言 job 全绿。详见 `docs/agents/GOTCHAS.md` #DP-01 与 `FIX_LOG.md`。（commit `356b289`）

## [1.0.30] - 2026-08-10

### Added
- 新增 `values-zh-rTW` 繁体中文资源（所有模块）
- 新增 `BookmarkDaoTest`、`SecurityEventDaoTest`、`SnippetDaoTest` 单元测试
- 新增 `core/data` 测试 DI 模块和 Repository 测试
- 新增 `core/domain` 测试目录
- 新增 `core/ui` 测试目录
- 新增 `StartupBenchmark` 启动基准测试

### Changed
- versionCode 29 → 30, versionName 1.0.29 → 1.0.30
- 更新启动器图标（前景图、单色图标）
- 优化 GitHub Actions CI 工作流

## [1.0.29] - 2026-07

### Added
- 集成 sora-editor 语法高亮引擎 (TextMate + Tree-sitter)
- Tree-sitter Java 语法支持 (sora-language-treesitter 0.24.6 + tree-sitter 4.3.2)
- 实验性 LSP 客户端 (Eclipse LSP4J 0.22.0)，支持 Python/Kotlin/JS/Java/Go/Dart
- Markdown 原生解析管线 (CommonMark 0.24.0 + GFM 扩展)
- Markdown WYSIWYG 编辑 (richeditor-compose 1.0.0-rc13)
- Office 文档解析 (Apache POI 5.3.0：Word/Excel/PPT → HTML → WebView)
- PDF 渲染 (Android PdfRenderer + android-pdf-viewer)
- Diff 引擎 (java-diff-utils 4.12 替换自研 Myers diff)
- Glance AppWidget 最近文件快捷访问
- 首次启动引导流程 (OnboardingActivity)
- 插件系统 (PF4J 3.11.0)

### Changed
- Markwon 移除，替换为 CommonMark 原生解析 + WebView 管线
- DiffEngine 使用 java-diff-utils 替换自研 Myers diff
- 安全-加密库 security-crypto 移除，替换为自建 SecureFileStorage + SecurePreferences
- SQLCipher 迁移至 net.zetetic:sqlcipher-android (4.6.0)
- R8 Full Mode 禁用 (兼容 Apache POI/JGit 反射链)

### Security
- Native C 反检测 (native_security.so：Frida/TracerPid/Zygisk 检测)
- Play Integrity API 设备完整性校验 (VULN-009)
- APK Signature Scheme v3 启用
- jsoup HTML 消毒 (VULN-004)
- 字符串加密 IR 插件 + 假类生成 (防逆向)

## [1.0.28] - 2026-06

### Added
- 整洁架构分层：core/* (common/data/designsystem/domain/testing/ui) + feature/* (browser/editor/settings/stats/terminal)
- build-logic Convention Plugins 统一构建配置
- Hilt 2.58 依赖注入
- Room 2.7.1 + SQLCipher 加密数据库
- 终端模块 (Proot 会话管理 + 终端模拟器)
- Git 集成 (GitHub 仓库导入 + JGit 操作)
- VFS 抽象层 (local/FTP/SFTP 文件系统)
- 可访问性设计 (色盲模式、高对比度、自适应布局)
