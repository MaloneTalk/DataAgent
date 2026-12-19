# DataAgent DSH Plugin

DeepSeek Harness (`dsh`) 插件：通过 DataAgent REST 工具接口提供数据源、语义层、只读 SQL 预览与语义维护能力。

## 安装

本包是一个 DSH bundle，声明了 `dsh.bundle.patch`，可以作为 profile 插件安装：

```sh
dsh plugin --profile web add @malone-talk/data-agent-dsh
```

## 配置

插件 row 的 id 为 `dataagent`。在 profile 的 `cordis.patch.yml` 中覆盖配置：

```yaml
- id: dataagent
  config:
    baseUrl: http://localhost:8080
    token: pat_xxx
    timeoutMs: 60000
```

| 字段        | 默认值                  | 说明                                                               |
| ----------- | ----------------------- | ------------------------------------------------------------------ |
| `baseUrl`   | `http://localhost:8080` | DataAgent 服务地址，支持 `http` / `https`                          |
| `token`     | 无                      | DataAgent PAT（secret 字段）；省略时读取环境变量 `DATAAGENT_TOKEN` |
| `timeoutMs` | `60000`                 | 单次请求超时时间（毫秒），最小 1000                                |

插件初始化时会使用 PAT 拉取工具目录；服务端新增工具或维护操作后，需要重载/重启插件生效。

## 工具

- 插件请求统一携带 `User-Agent: data-agent-dsh/<插件版本> data-agent-cli/<CLI 版本>`，服务端据此校验版本并返回 DSH 适配的指南、工具描述和 `clientName`。
- 插件启动时从 `GET /agent/tools` 动态注册所有问数工具，优先使用服务端返回的 `clientName`（如 `dataagent_preview_data`）；旧服务端缺失 `clientName` 时在本地补 `dataagent_` 前缀。
- 从 `GET /agent/maintenance/operations` 动态注册语义维护工具，优先使用 `clientName`（如 `dataagent_maintenance_datasource_create`）。PAT 缺少语义维护范围时跳过维护工具并记录告警；写操作执行前通过 `tools/pre-execute` 进入用户审批。
- 服务端目录包含 `confirm_metric_choice`，动态注册为 `dataagent_confirm_metric_choice`，用于记录用户明确选择的指标 key。
- 静态工具：
  - `dataagent_export_result`：按 `result_id` 导出当前会话未截断快照为 CSV 并写入工作区文件。
- 服务端旧版本描述中引用的工具名仍会通过本地兜底改写为注册后的名称（如 `preview_data` → `dataagent_preview_data`、`data-agent-cli export-result` → `dataagent_export_result`、`ask_user` → `ask_user_question`）。

同时注册 `data-agent-query` Skill：启动时从 `GET /agent/public/skill` 获取服务端问数指南（服务端按 `User-Agent` 返回 DSH 原生格式；旧服务端返回 CLI 格式时由本地兜底转换），并根据动态发现结果附加语义维护工具清单，不在插件内硬编码问数流程。工具调用使用当前 DSH 会话派生的 `X-Session-Id`，保证查询、指标确认、重读和导出在同一 DataAgent 会话中完成。

## 开发

```sh
npm install
npm run build
npm run typecheck
npm run lint:check
npm run format:check
```

## 许可

AGPL-3.0-or-later，详见 [LICENSE](LICENSE)。
