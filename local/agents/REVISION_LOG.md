# REVISION_LOG（自进化修订记录）

> 本文件由自进化协议维护：每次更新根 `AGENTS.md` 后追加一行，不删不改历史行。
> 路径优先 `local/agents/REVISION_LOG.md`；存量 `docs/agents/REVISION_LOG.md` 视为历史分片。
> 顶部「自进化版本」必须与最后一行版本对应；有 `scripts/check_revision_log.py` 的仓继续用机械闸。

| 自进化版本 | 日期 | 触发原因 | 更新内容摘要 | 对应项目版本 | 已校验 |
| :---: | ---------- | --- | --- | :---: | :-: |
| v1.0 | YYYY-MM-DD | 初始化台账 | 建立 GOTCHAS / REVISION_LOG 标准表头 | 当前版本 | — |
| v1.1 | 2026-10-31 | ADR-0012 台账格式统一 | GOTCHAS 24 条条目式记录重构为标准 6 列表格；迁移前原文备份于 local/agents/_migration/GOTCHAS.md.pre-migration.bak | 当前版本 | rows 24/24，missing_snippets=0 |
| v1.2 | 2026-11-01 | 同步治理 §17 自主收口条款（ADR-0015） | 根 AGENTS.md §6 增「提交 / 推送 / 合并 / CI 监控在任务结尾自主完成，不询问用户」一行 | — | ✅ |
| v1.3 | 2026-11-15 | Self-Purify 阻断台账被跟踪（ADR-0008 / §7.1） | 公开台账迁至 `docs/project/KNOWN_GOTCHAS.md`；`docs/agents/GOTCHAS.md` 改为本地历史分片；pre-push 台账门禁指向新路径；§7 索引与坑点累积落点同步 | 1.1.0 | ✅ |
| v1.4 | 2026-12-05 | 本地 AGENTS 生命周期口径修正 | §0 按治理台账将 `lifecycle=maintenance` 改为 `active`，职责描述同步；未改版本、tag、保护配置或发布记录 | 未改版本 | 链接目标存在；`git diff --check` 通过 |
| v1.5 | 2026-12-29 | 治理 §14 硬编码脱敏 + §7.1 模块级 AGENTS.md 迁移 | 74 个跟踪文件中的 `C:/Users/<userName>` / `C:\Users\<userName>` 绝对路径替换为 `<AI_WORKSPACE>` / `<REPO_ROOT>` / `<LOCAL_HOME>` 等占位符，`docs/icon-design/scripts/README.md` 说明占位符；`feature/editor/AGENTS.md`、`core/common/AGENTS.md` 迁入 `local/agents/` 并加 `agents-split` 标注，根 §3.1 与 §7 索引同步 | 未改版本 | ✅ |
| v1.6 | 2026-12-29 | AGP 9 / Gradle 9 全量依赖升级 | 根 `AGENTS.md` §96 工具链口径更新为 AGP 9.5.3 / Gradle 9.9.4 / Kotlin 2.4.21 / Build Tools 37.0.0 / compileSdk 37（targetSdk 仍 36）；同步 `README.md` 中英环境要求表；公开台账追加 DP-54~DP-56 | 未改版本 | ✅ |
| v1.7 | 2027-01-01 | 治理整改（A1 只读报告）：AGENTS 元数据与索引口径修正 | 头部「最后更新」2026-12-05→2027-01-01（与正文最大日期对齐）；§7 索引 `local/agents/REVISION_LOG.md` 描述由「已 gitignore 本地台账」改为「已入库台账，随仓库分发」并同步索引日期 | 未改版本 | ✅ |
