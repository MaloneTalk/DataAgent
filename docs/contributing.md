# 开发与提交

开发约束统一放在 [AGENTS.md](../AGENTS.md)，模块职责见[架构说明](architecture.md)。本文只介绍本地检查和提交方式。

## 环境与启动

| 模块 | 环境 | 启动方式 |
| --- | --- | --- |
| 后端 | JDK 17、Maven | 在 `data-agent-backend` 按[启动命令](getting-started.md#34-启动)加载仓库 Skill |
| 前端 | Node 22（至少 22.13）、pnpm 11.24.0 | 在 `data-agent-frontend` 执行 `pnpm install --frozen-lockfile`、`pnpm run dev` |
| CLI | Node 24+ | 在 `data-agent-cli` 执行 `npm ci`、`npm run build` |
| DSH 插件 | Node 24+ | 在 `data-agent-dsh` 执行 `npm ci`、`npm run build` |

首次启动需要初始化元数据库，随后在前端引导下创建第一个超级管理员；启动后在前端「模型配置」页面维护模型接入点与模型配置，见[快速开始](getting-started.md)。后端从模块目录启动时，仓库 Skill 路径需设为 `../skills`；Python 工具需要 `python3`、pandas、numpy、scipy。

## 本地检查

根据本次修改选择检查，不额外扩大到无关模块。核心业务规则（权限与授权、SQL 改写与表列校验、快照/附件生命周期、结果导出、版本/发布判断、前端状态处理与图表配置等）的修复或行为变更需要补充或更新测试，并在完成前运行受影响模块的现有测试；纯文案、样式、配置、文档、机械重命名等无行为变化的改动可不新增测试。用户明确要求测试或某条 CI 时，按要求执行。

后端编译、格式和静态检查（仓库根目录）：

```bash
mvn -f data-agent-backend/pom.xml -DskipTests compile spotless:check checkstyle:check
```

需要格式化时使用 `spotless:apply`，随后检查差异。`test-compile` 只编译测试源码，`test` 才运行测试，不要混淆验证结果。

前端按现有 CI 执行（前端目录）：

```bash
pnpm install --frozen-lockfile
pnpm run lint:check
pnpm run format:check
pnpm run build
pnpm test
```

`build` 包含 TypeScript 检查和 Vite 构建。`lint:check`、`format:check` 不改文件；需要修复时，仅对相关文件运行 ESLint 或 Prettier。`pnpm test` 使用 Node.js 内置测试运行器执行 `tests/` 下的测试。

CLI 只在修改该模块时检查。它有独立的锁文件与发布流程，命令以 `package.json` 和 `.github/workflows/cli.yml` 为准。

DSH 插件（`data-agent-dsh`）同样使用独立锁文件和发布流程，本地在 `data-agent-dsh` 执行：

```bash
npm ci
npm run lint:check
npm run format:check
npm run build
```

`npm run build` 会编译 Host/Client TypeScript 并生成 `lib/client.js`；命令以 `data-agent-dsh/package.json` 和 `.github/workflows/dsh.yml`、`dsh-publish.yml` 为准。

## CI 对照

| 工作流 | 环境 | 检查 |
| --- | --- | --- |
| `backend.yml` | JDK 17 | `mvn verify`：编译、测试、Checkstyle、Spotless |
| `frontend.yml` | Node 22、pnpm 11.24.0 | `pnpm install --frozen-lockfile`、ESLint、Prettier、类型检查、构建与测试 |
| `cli.yml` | Node 24 | 安装锁定依赖、ESLint、Prettier、构建与测试 |
| `dsh.yml` | Node 24 | 安装锁定依赖、ESLint、Prettier、构建与类型检查 |

这些工作流在面向 `main` 的 PR 和推送时触发。本地运行同一组命令，不等于已触发 GitHub Actions。

Docker 镜像构建不替代 CI：后端镜像跳过测试，前端镜像直接运行 Vite，未执行完整类型和风格检查。

## 提交方式

1. 检查改动范围，不带入密钥、凭证、生成产物或无关修改。
2. 同步受影响的文档；只描述当前设计，删除已失效的说明，核对示例和相对链接。
3. 运行用户要求及本次改动对应的检查，明确记录通过、失败和未运行的项目。
4. 使用英文 Conventional Commit，例如 `refactor: centralize operation logging` 或 `docs: align guides with current architecture`。
5. PR 说明具体问题、改后行为和验证结果。推送、合并或发布按用户要求进行。

`data-agent-cli` 合并到主仓库 `main` 会触发 dev 包发布，非必要不修改。开发版本保留预发布后缀。正式发布和下一版开发版本递增由维护者分两次独立合并完成，并同步锁文件，详见 [AGENTS.md](../AGENTS.md#cli-版本与发布)。

指标确认要求 `choice_id`。正式发布时由维护者在升级说明中列出 `--choice-id` 和 `confirmMetricChoice(metricKey, choiceId, signal?)` 的用法，并核对后端 `io.github.malonetalk.clients.min-cli-version` 与部署环境的 `CLI_MIN_VERSION`。支持该参数的正式版可用后再按兼容需求调整最低版本。支持通用工具调用的客户端可按[指标确认示例](external-agent.md#查询指标口径与关联路径)传入 `choice_id`。

DSH 插件遵循同样的 dev/release 发布流程：`data-agent-dsh/**` 合并 main 后由 `dsh-publish.yml` 发布 dev 包，预发布版本改为干净 `X.Y.Z` 时经 `cli-release` 环境审批后发布正式版；`dsh-release-notice.yml` 会在 PR 中校验版本是否已存在，并要求正式版依赖的 `@malone-talk/data-agent-cli` 是已发布的干净版本（非 `latest` 时给出警告）。

后端 `data-agent-backend/pom.xml` 和前端 `data-agent-frontend/package.json` 的版本独立管理：合并到 `main` 发布 dev 镜像，预发布版本改为干净的 `X.Y.Z` 时经 `image-release` 环境审批后发布 release 镜像并更新 `latest`。PR 中会自动评论提醒即将发布的正式版镜像；版本已存在于 ghcr.io 时检查失败。发布后需再提交下一个预发布版本。SQL 初始化镜像跟随后端版本发布。

提交贡献须遵循 [AGPL-3.0](../LICENSE) 与[许可证说明](AGPLv3-NOTICE.md)。
