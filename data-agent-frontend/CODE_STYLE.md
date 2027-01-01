# 前端开发约定

项目总约束见根目录 [AGENTS.md](../AGENTS.md)，功能分工见 [README.md](README.md)。

## 保持职责清楚

- 页面负责加载和交互编排，页面专用组件放在对应 `views/<模块>/components/`，跨页面组件放在 `components/`。
- 列表复用 `usePagedList`，单数据源选择复用 `useDatasourceSelection`；不要复制分页、加载和过期请求处理逻辑。
- 聊天请求与生命周期放在 `useAgentChat`；消息归并和内容解析放在纯函数 `chatReducer.ts`，展示组件只消费结果。
- 图表配置按类型放在 `utils/chart/`，由 `chartOption.ts` 统一调用。
- API 和 DTO/VO 类型放在 `api/`；共用状态放在 composable，全局身份和权限放在 Pinia store。
- `request.ts` 只负责请求和错误转换，浏览器认证、跳转和提示通过 `configureAuthHooks` 在应用入口注入。

## 代码风格

- 使用 TypeScript 和 `<script setup lang="ts">`，接口类型与后端对齐，避免 `any`。
- 组件使用 PascalCase，复杂组件和函数按实际职责拆分，不增加空转发层。
- 路径别名 `@/` 指向 `src/`；组件样式优先使用 `<style scoped>`。
- 前端权限控制只决定界面展示，数据请求仍必须经过后端授权。
- 结果下载保留 `sessionId`；取消请求得到后端确认后再展示成功。
- ESLint、Prettier 和 TypeScript 配置以仓库文件为准。新增源码保留许可证头。

## 前端 CI

使用 Node.js 22（至少 22.13）和 pnpm 11.24.0，在前端目录执行：

```bash
pnpm install --frozen-lockfile
pnpm run lint:check
pnpm run format:check
pnpm run build
pnpm test
```

`lint:check`、`format:check` 只检查，不修改文件；`build` 执行 `vue-tsc -b` 和 Vite 构建；`test` 使用 Node.js 内置测试运行器执行 `tests/` 下的测试。

发现格式问题时只修复相关文件，例如：

```bash
npx prettier --write src/views/example/Example.vue
npx eslint src/views/example/Example.vue --fix
```

检查修复差异后，重跑受影响的 CI 步骤。不要因为格式化而顺带改动无关业务。
