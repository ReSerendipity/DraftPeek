# RELEASE_VERIFICATION（发布验证记录）

> 本文件是公共规范 §10.5 要求的发布验证产物，路径 `docs/execution/RELEASE_VERIFICATION.md` 属家族白名单放行项（`GOVERNANCE-EXCLUSIONS.md` §7.1）。
> 口径：**只登记当场能取到证据的项**。凡未真机执行的安装 / 启动 / 更新 / 回滚 / 签名复核，一律写「未验证」并注明缺什么，不倒填历史、不代替他人宣称通过。
> 本轮记录人：治理复核（AI 执行方）；记录时间：2026-12-14；取证仓库状态：`main` = `2490eae76be39999420b0646c526cc82c868ae17`，工作树改动见仓内 `git status`。

---

## 1. 已发布版本 v1.1.2 的 Release 元数据（gh api 实测）

| 字段 | 实测值 | 取证命令 |
|---|---|---|
| Release id | `447174788` | `gh api repos/ReSerendipity/DraftPeek/releases/tags/v1.1.2` |
| `tag_name` | `v1.1.2` | 同上 |
| `name` | `DraftPeek v1.1.2` | 同上 |
| `draft` | **`false`（非草稿）** | 同上 |
| `published_at` | `2026-11-19T03:26:59Z` | 同上 |
| 资产个数 | 6 | 同上 |

**结论**：1.1.2 是**已发布**版本，不是待确认项。此前 `docs/release-governance.md` §1 写的「当前 1.1.1、是否登记待 owner 确认」与实况不符，已按本记录改写。

## 2. 资产清单与摘要交叉核对

`gh api repos/ReSerendipity/DraftPeek/releases/tags/v1.1.2` 返回的资产（`state` 全部为 `uploaded`）：

| 资产 | size (B) | GitHub `digest` | 本地取证 | 结果 |
|---|---|---|---|---|
| `app-production-release.aab` | 35,874,159 | `sha256:8e254996e3ca73f09be9cf61b63cc5179fefef3e1f3f11e0cb7ecdd3eaf7590c` | 未下载（36 MB 载荷） | 仅与 sidecar 数值互证，见下 |
| `app-production-release.aab.sha256` | **65** | `sha256:e3d642518b6748609ef82bc221f2a9c3cf1ab75456dfbb6aef280779a6bcaf45` | 已下载并本地复算 | **一致** |
| `app-production-release.apk` | 36,998,765 | `sha256:e17053b3974984485d0c6d679021af8919f9adf0b89d5f724dcee57bbb9852fd` | 未下载（37 MB 载荷） | 仅与 sidecar 数值互证，见下 |
| `app-production-release.apk.sha256` | **65** | `sha256:7a12f597f010596b044f2e1263917b3f57e40be2950fa0538d4a71c2f6c7841e` | 已下载并本地复算 | **一致** |
| `mapping.txt` | 123,603,572 | `sha256:8c559e59e93e4c2e6c175f5893607e784e47dfe2ed590411b8c49033397ee4f5` | 未下载（118 MB） | **未验证**（缺：本地复算） |
| `sbom.cdx.json` | 419,508 | `sha256:d245a444abc102f01e98f7e1e0fe0aaf2c6351b7dc9b3d80a568986b279b6c0d` | **已下载（419,508 B）并 `sha256sum` 复算** | **一致** |

交叉核对逐条：

1. **sidecar 数值 == GitHub 对载荷资产计算的 digest**
   - `app-production-release.aab.sha256` 的正文 = `8e254996…af7590c`，与 `app-production-release.aab` 的 GitHub `digest` 同值 ⇒ 两条独立路径（CI 内 `sha256sum` 与 GitHub 服务端上传摘要）对同一 AAB 达成一致。
   - `app-production-release.apk.sha256` 的正文 = `e17053b3…b9852fd`，与 `app-production-release.apk` 的 GitHub `digest` 同值；也与该 Release 正文「APK SHA256」行一致。
2. **下载链路完整性**：本地 `sha256sum` 对已下载的 sidecar 与 `sbom.cdx.json` 复算，三个数值分别与各自的 GitHub `digest` 逐字节相同（`e3d64251…`、`7a12f597…`、`d245a444…`）⇒ 本轮取证下载未发生损坏 / 截断。
3. **SBOM 内容抽查**：解析已下载的 `sbom.cdx.json`（CycloneDX `specVersion=1.5`）：`metadata.component = DraftPeek 1.1.2 (application)`，`components` 共 **272** 项 ⇒ 线上产物自带的版本声明与 1.1.2 版本位一致。

**注意（取证边界）**：`.aab` / `.apk` / `mapping.txt` 三个载荷本轮**没有下载后自行复算**，其摘要可信度依赖「GitHub 服务端 digest」与「CI 写入的 sidecar 数值」两条路径互证，不等于端到端复验。要把它升级为「已验证」需补：把三个载荷下载后跑 `sha256sum -c`（而当前格式不支持，见 §3）。

## 3. 已发现的完整性缺陷（v1.1.2，事实记录，不改动已发布资产）

1. **Release 没有聚合 `SHA256SUMS.txt`**，公共规范 §10.1「Release 资产须附 `SHA256SUMS.txt`」在该版未落地。
2. **单文件 `.sha256` 资产是「仅哈希」格式，不是 `sha256sum -c` 可解析格式**。实测（Git-Bash coreutils）：
   ```
   $ sha256sum -c app-production-release.apk.sha256
   sha256sum: app-production-release.apk.sha256: no properly formatted SHA256 checksum lines found
   rc=1
   ```
   资产大小为 **65 字节**（64 位十六进制 + 单个 `\n`），不含文件名 → `sha256sum -c` 必然非零退出。
3. 该缺陷不只是工作流问题，**还写进了对外文案**：Release 正文与 `docs/release-governance.md` §4 / `docs/RELEASE_CHECKLIST.md` §5 都让用户执行 `sha256sum -c *.apk.sha256`，按上条实测该命令**不可能成功**。文档口径已于本次修正；**已发布的 v1.1.2 资产与 Release 正文未做任何改动**（§5 破坏性动作红线：不改 tag、不改 Release）。
4. **修复只对未来发布生效**：`.github/workflows/release.yml` 已改为
   - 单文件 sidecar 写 `<64位哈希>  <基名>`（两空格、无目录前缀），并在 build job 内就地 `sha256sum -c` 自校验；
   - 在 `dist-release/` 全部资产（含两份 sidecar、`mapping.txt`、`sbom.cdx.json`）就位后生成聚合 `SHA256SUMS.txt`，逐行 `<64位哈希>  <文件名>`、按 `LC_ALL=C sort` 固定顺序、排除清单自身，并校验「清单行数 == 暂存产物数」后 `sha256sum -c` 自证；
   - `publish` job 的必需资产 glob 加入 `SHA256SUMS.txt` 并再次 `sha256sum -c`，随后把它上传为 Release 资产。
   该生成逻辑已在本地用同结构目录（APK / AAB / 两份 sidecar / mapping.txt / sbom.cdx.json）仿真跑通：
   `sha256sum -c SHA256SUMS.txt` 六项全 `OK`、`grep -cE '^[0-9a-f]{64}  [^/[:space:]]+$'` 命中 6 等于文件数、
   清单对自身 `SHA256SUMS.txt` 的引用数为 **0**（用 `find -maxdepth 1 ! -name SHA256SUMS.txt` 先取名单再追加，
   避开「 glob 展开与清单创建的先后竞态把清单自己算进去」）。
   **端到端未跑**：本机无 Android SDK / 签名密钥条件，不执行 gradle 构建与发布链，验证方式是下一次真实 tag 触发的 release.yml。

## 4. 版本位一致性（当场执行，退出码直取）

| 命令 | 退出码 | 关键输出 |
|---|---|---|
| `python scripts/check_version_consistency.py` | **0** | `gradle.properties : 1.1.2 (versionCode=10102)`；`CHANGELOG : 1.1.2 (Unreleased 节: no)`；「版本一致性校验通过（告警 0 项）」 |
| `python scripts/check_version_consistency.py --strict --tag v1.1.2` | **0** | 追加 `git tag : 1.1.2 (raw=v1.1.2)`，三处一致 |
| `python scripts/check_version_consistency.py --strict --tag v9.9.9` | **1** | 反向对照：`FAIL : tag 与 gradle.properties 不一致`，证明严格档确实会拦 |
| `git show v1.1.2:gradle.properties`（tag 树内） | 0 | `major=1 minor=1 patch=2`，与主干 `gradle.properties` 同值 |
| `Select-String CHANGELOG.md -Pattern '^## \['` | 0 | 首段即 `## [1.1.2] - 2026-11-16` |

## 5. tag 祖先关系异常与其影响（未修，仅登记）

| 命令 | 退出码 / 输出 | 含义 |
|---|---|---|
| `git rev-parse v1.1.2` | `524d784d016e8626fdf3d6a17497d5de510ef7c9`（轻量 tag 直指 commit） | tag 落点 |
| `git merge-base --is-ancestor v1.1.2 HEAD` | **1** | **tag 提交不在 `main` 的祖先链上** |
| `git branch -a --contains 524d784` | 仅 `remotes/origin/release/v1.1.2` | 该提交只活在未并回的发布分支上 |
| `git merge-base HEAD v1.1.2` | `433e5c5a616ed17d4e55c7119c17d79eb935040b` | 分叉点，且 `433e5c5` 在主干可达 |
| `git diff --name-status 433e5c5 524d784` | `CHANGELOG.md` / `docs/release-governance.md` / `gradle.properties` | tag 提交相对分叉点只改了这 3 个路径 |
| `git rev-parse 'v1.1.2^{tree}'` | `664a6ef0981c62f56f92e47d4a9f2b6bcca3ca41` | tag 树 |
| `git log --format='%H %T' HEAD \| <grep 该树>` 与 `git rev-list --format='%T' HEAD \| <grep 该树>` | **0 命中** | **主干没有同树提交**（不是「暂时没找到」） |
| `git rev-list --count v1.1.2..HEAD` | **11** | 线上 Release 的内容落后当前 main 11 个提交 |
| `git tag --no-merged HEAD` | 11 项：`v1.0.31`、`v1.0.32`、`v1.1.2` + 8 枚 `ci-verify-*` | 主干不可达 tag 由 2026-10-17 的 10 增至 11 |
| `git merge-base --is-ancestor v1.1.1 v1.1.2` | **0** | tag 线是从 `v1.1.1` 往前长的，不是平行改写线；分叉只发生在最后 1 个提交 |
| `git log --oneline v1.1.1..v1.1.2` | `bfad05d` / `0fff644` / `433e5c5` / `524d784` | 前 3 个提交 `git merge-base --is-ancestor <c> HEAD` 均 rc=0（在主干），只有 `524d784` rc=1 |
| `git rev-list --count v1.1.1..v1.1.2` | 4 | tag 相对上一版多 4 个提交 |
| `git rev-list --count v1.1.2..HEAD` | **11** | 线上 Release 的内容落后当前 main 11 个提交 |

**影响（须按此处置，不得当作正常态）**：

- 线上 v1.1.2 的 APK / AAB / mapping / SBOM 是**由主干外的那棵建树的**。由于 `433e5c5` 本身在主干上，代码内容可理解为「主干 `433e5c5` + 版本位与 CHANGELOG 落版」；但主干随后又前进了 11 个提交（含 `658083b ci: pin external actions to full commit SHAs`、`9a56956` / `6cab9f8` 依赖组升级、`4fb7419` 等），**这些都不在已发布的 1.1.2 资产里**。
- 排障回归：复现线上包必须 `git checkout v1.1.2`；要继续开发 / 出 hotfix 必须从主干起步（`main` 上承载同一版本位的是 `e3b09c0`，树不同），**不要**拿 `e3b09c0` 冒充 tag 的同树提交。
- 该状态**不可通过移动 tag 修复**（§5 破坏性动作红线 + `tag-protection-v` ruleset id 25559056 对 `refs/tags/v*` 禁 `update` / `deletion` / `non_fast_forward`）。要闭合只能走一次新版本（如 1.1.3）并在主干 HEAD 上打 tag。
- 待 owner 裁决：是否把「tag 必须打在主干可达提交」升级为发版流程的硬门禁（`release.yml` 或 `scripts/check_version_consistency.py` 增加 `merge-base --is-ancestor` 判定）。**本轮未加**。

## 6. 未验证清单（缺什么）

| 项 | 状态 | 缺什么 / 为什么不当场做 |
|---|---|---|
| 从 GitHub 下载已发布 APK 并安装到真机 / 模拟器 | **未验证** | 本机无 Android SDK 长跑与设备条件；且按 §0 远端优先，安装属本地运行边界、须人工执行 |
| 首启动（安全模块反调试 / DEX 完整性 / 签名校验、通知栏「官方 APK 校验」） | **未验证** | 同上，需设备 |
| 从 1.1.1 升级到 1.1.2 的数据面（Room 迁移路径） | **未验证** | 需两台设备或先后安装两个版本；仓内 Migration 测试未在本轮执行（不跑 gradle） |
| 降级回退 1.1.2 → 1.1.1 的整表重建代价 | **未验证** | 需真机；`DataModule` 的 `fallbackToDestructiveMigrationOnDowngrade` 分支行为未实测（§5 已登记数据代价，但那是代码事实而非运行结论） |
| in-app 更新检查是否把 v1.1.2 认作最新版 | **未验证** | 需已装旧版的设备；`/releases/latest` 端点本轮未由客户端侧调用 |
| `apksigner verify --verbose` 对已发布 APK | **未验证** | 载荷未下载 + 本机无 build-tools；Release 正文声称 v2+v3 签名，本轮不作背书 |
| `SHA256SUMS.txt` 对 v1.1.2 的校验 | **不适用（该版无此资产）** | 见 §3；只对未来发布生效 |
| `.apk` / `.aab` / `mapping.txt` 的本地摘要复算 | **未验证** | 载荷 36 MB / 36 MB / 118 MB 未下载；本轮只下载了 sidecar 与 SBOM |
| R8 mapping 可还原（`retrace` 真实崩溃栈） | **未验证** | 需一条真实崩溃堆栈样本 + build-tools |
| 灰度四阶段 crash rate 判据（§3.1） | **未验证** | 崩溃观测仍「仅本地」（§3.2），无远端聚合数据源 |
| 双跑可复现构建（同 tag 树两次构建摘要对比） | **未验证** | 需两次远端 release 构建；本轮不得重复触发发布链 |
| GitHub Release 资产 `digest` 由谁计算的独立性 | 半验证 | digest 是 GitHub 服务端所算，sidecar 是 CI 所算；两者一致，但两者都非本轮第三方复算 |

## 7. 发布链与门禁的当期状态（2026-12-14 实测）

| 检查 | 实测 |
|---|---|
| 保护载体 | ruleset `governance-baseline`（id 25559028，`enforcement=active`，`refs/heads/main`）；**经典 `branches/main/protection` 返回 HTTP 404「Branch not protected」** ⇒ 不是无保护 |
| ruleset 必需检查 | `Build & Test` \| `layout` \| `Secret Scan (gitleaks, full history)` |
| ruleset 审批要求 | `required_approving_review_count = 0`；`require_extra_approval_for_unattributed_changes = true`；允许 merge/squash/rebase |
| bypass | Integration `29110`（always）+ User `259081123`（always）；`current_user_can_bypass = always` |
| tag 保护 | ruleset `tag-protection-v`（id 25559056，active，`refs/tags/v*`）禁 deletion / non_fast_forward / update；**bypass 不可** |
| Android CI（schedule，run `49126809993`，2026-12-13，head `2490eae76`） | `Build & Test` **success**、`Release Build Verification` **success**、`Macrobenchmark (API 34)` **success**、`Smoke Feedback` **success**；`Instrumented Tests (API 26/30/34)` **全部 failure** |
| Instrumented Tests 是否必需 | **非必需**（不在上面 ruleset 的三条必需检查里）→ 它的红**不阻断** main，也不是本轮发布链的一部分。但根因已查清且属真实缺陷：三条腿在模拟器成功 boot 后约 1 分钟以同一签名失败，`Caused by: org.gradle.internal.locking.MissingLockStateException: Locking strict mode: Configuration ':core:crdt:androidTestUtil' is locked but does not have lock state`（表面的 `ConfigurationCacheError: … __buddyApks__ …` 只是包装层）——不是模拟器环境、不是超时、不是重试抖动（attempt1 / attempt2 同签名）。取证与修复登记见 `docs/project/KNOWN_GOTCHAS.md` DP-49 |
| `scripts/apply_branch_protection.py`（只读） | **退出码 1**：`[FAIL] 读取保护失败: gh: Branch not protected (HTTP 404)`。属工具失效（保护已迁到 ruleset），**不得**据此判「无保护」或跑 `--apply` |
| `scripts/check_branch_protection_doc.py` | **退出码 0**（`contexts=3 项`，本节口径与 JSON 一致） |

## 8. 复核入口

- 发布总纲与 §5.1 三元组对照：`docs/release-governance.md`
- 发布产物完整性口径：`docs/release-governance.md` §4、`docs/RELEASE_CHECKLIST.md` §5
- 工作流实现：`.github/workflows/release.yml`（`Generate SHA256 checksums` / `Stage release artifacts` / `Verify artifacts present` / `Create GitHub Release`）
- 保护事实源：`docs/ci/branch-protection.json`（含 `_live_ruleset`）
- 本轮治理复核完整报告：本机临时目录下的 `gov-20261214/draftpeek.md`（一次性交付物，不入库）
