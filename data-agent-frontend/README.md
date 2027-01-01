# Data Agent 前端

基于 Vue 3、TypeScript 和 Vite，使用 Pinia、Vue Router、Element Plus、Vue I18n 与 ECharts。

## 启动与检查

使用 Node.js 22（至少 22.13）和 pnpm 11.24.0，与前端 CI 保持一致。

```bash
cd data-agent-frontend
pnpm install --frozen-lockfile
pnpm run dev
```

开发地址为 `http://localhost:3000`，`/api` 由 Vite 转发到 `http://localhost:8080`。后端配置见[快速开始](../docs/getting-started.md)。

前端 CI 执行以下检查，`build` 包含 TypeScript 类型检查和 Vite 构建：

```bash
pnpm run lint:check
pnpm run format:check
pnpm run build
pnpm test
```

`pnpm test` 使用 Node.js 内置测试运行器执行 `tests/` 下的测试。格式修复和开发约定见 [CODE_STYLE.md](CODE_STYLE.md)。

## 代码分工

| 位置                             | 职责                                             |
| -------------------------------- | ------------------------------------------------ |
| `src/api/`                       | 接口调用、请求与响应类型、统一错误转换           |
| `src/composables/`               | 页面共用状态和流程，例如分页、数据源选择、聊天流 |
| `src/components/`                | 跨页面组件                                       |
| `src/views/`                     | 页面及其专用组件                                 |
| `src/i18n/`                      | 中英文消息、语言选项和 Element Plus 语言映射     |
| `src/stores/`                    | 用户身份、权限、主题等全局状态                   |
| `src/router/`、`src/directives/` | 路由与按钮权限                                   |
| `src/utils/`                     | 日期、下载、图表配置等无状态逻辑                 |

主要页面包括首次初始化、登录、邀请码注册、强制改密、聊天、模型配置、JDBC 驱动、数据源与 CSV 导入、表列语义、指标、关系画布、报告、导出、数据证据、用户角色和 PAT 管理。

## 界面语言

`AppHeader.vue` 提供简体中文和 English 切换。`src/stores/locale.ts` 优先读取浏览器保存的 `dataagent-locale`，否则按浏览器偏好顺序匹配 `zh` 或 `en`，无匹配时使用 `zh-CN`。切换语言会同步页面 `lang` 属性和 Element Plus 组件语言。

新增页面文案时，在 `src/i18n/messages/zh-CN/` 与 `src/i18n/messages/en-US/` 的对应模块维护相同的键和占位符。组件通过 `useI18n()` 获取 `t`，组件外可使用 `src/i18n/index.ts` 导出的 `translate`。

## 共用能力

- `usePagedList` 统一分页参数、加载状态和过期响应处理。页面向后端传 `page/pageSize`，使用返回的 `items/total`；不先拉全量数据再切页。
- `useDatasourceSelection` 统一管理页面中的单数据源选择和默认值。
- `useAgentChat` 管理会话、SSE 请求、交互续接与取消；`chatReducer.ts` 负责消息归并、文本整理、图表和下载信息提取。
- `ChatHeader.vue` 负责聊天页头部操作、模型和多数据源选择；`ChatMessage.vue` 展示 reducer 生成的消息内容。
- `DatasourceEditDialog.vue` 负责数据源编辑表单，列表页负责加载与操作流程。
- `chartOption.ts` 是图表配置入口，按图表类型调用 `utils/chart/` 中的 builder；聊天和报告复用同一套配置。

## 请求与权限

`request.ts` 统一处理 Axios 响应和 `ApiError`，保留响应外层，业务 API 按约定读取 `res.data.data`。表单通过 `useFieldErrors` 显示字段错误，SSE 复用相同的错误转换。

浏览器行为由 `main.ts` 通过 `configureAuthHooks` 注入：获取令牌、登录失效处理、权限刷新和消息提示。请求模块不直接依赖 `localStorage`、页面跳转或 Element Plus。

用户权限来自 `/api/auth/me`，路由的 `meta.permission` 和 `v-permission` 控制界面入口。后端负责最终授权，前端隐藏按钮不能代替权限校验。

## 聊天与结果

新建会话提交 `modelConfigId`，服务端返回会话 ID。会话创建后模型锁定，每轮请求使用独立的 `executionId`。聊天页可多选数据源，未选择时使用全部可访问的启用数据源；反问续接保持当轮范围，执行中和等待回答时禁止切换。

点击停止后先请求后端取消，确认后结束前端流；取消未确认时不能展示为已停止。下载结果时携带所属 `sessionId`，后端校验会话归属及结果权限。

图表通过工具结果展示在聊天中，导出和下载也复用同会话的结果快照。相关功能见[架构说明](../docs/architecture.md)、[图表指南](../docs/charts.md)和 [CSV 导入](../docs/csv-import.md)。
