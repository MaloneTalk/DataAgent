# 日志与可观测性

应用日志使用 SLF4J / Logback，**不落业务数据库，默认只输出终端**。当前没有配置本地滚动日志文件。需要集中查看时，可通过 OpenTelemetry 将日志、链路和指标导出到 OTLP 接收端。

## 日志级别

| 级别 | 场景 | 堆栈 |
| --- | --- | --- |
| INFO | 关键操作完成、任务状态变化、用户主动取消 | 通常不带 |
| WARN | 权限拒绝、参数或业务规则不满足、限流、可恢复降级 | 通常只记摘要 |
| ERROR | 未预期异常、数据库或文件系统故障、持久化或补偿失败 | 保留原始堆栈 |

`ExceptionResponseMapper.logMapped()` 统一决定异常级别，HTTP、工具、SSE 和后台任务共用。等级结合错误码和原因判断，不只看 HTTP 状态：

- `REQUEST_CANCELLED` 记 INFO；`SQL_TERMINATION_UNCONFIRMED` 记 ERROR。
- 查询或 Python 执行预算耗尽记 WARN；网络、连接或上游传输故障导致的超时记 ERROR。
- Python 脚本执行失败记 WARN；准备或读取工作文件时的 I/O 故障保留原始原因并记 ERROR。

异常只在最终处理出口记录一次。底层继续抛出异常时保留 cause，不先打印堆栈；本层已消费的清理或补偿失败由本层记录。WARN/INFO 异常摘要不默认打印错误文案，避免带出 SQL 或用户输入。统一异常出口记录数据库故障时，保留异常类型、原始栈帧和 JDBC 厂商错误码，省略整条异常链及附加异常的消息，防止 SQL、权限字段和绑定值进入日志。

## 操作日志 AOP

关键同步业务方法在 Impl 上标注 `@OperationLog`。目前用于 PAT 创建/吊销、角色授权、用户角色分配、第三方账号解绑及会话数据源绑定。

```java
@OperationLog(value = "pat.create", userId = "#userId", resourceId = "#result.pat().id()")
```

切面记录操作名称、`outcome=completed`、耗时，以及声明的用户、会话、任务、资源和角色 ID。表达式只选取标识，不读取 HTTP ThreadLocal，不序列化完整参数或返回值，不打印令牌、SQL、对话内容或查询数据。标识限制为 96 字符，并替换非标识字符。

权限切面先执行，日志切面位于事务拦截器外。独立事务提交后才记录完成；加入外层事务时延迟到提交后，回滚不记成功。异常继续交给最终出口。`completed` 表示操作已完成，也适用于幂等请求，不代表每次都修改了数据。

该注解只用于**同步、以异常表达失败、通过 Spring 代理调用的公共方法**。私有方法和同类自身调用不经过代理。它记录运行摘要，不提供完整变更审计存储。

## 异步与任务日志

| 入口 | 记录时机 |
| --- | --- |
| SSE | 每次订阅开始计时，执行清理确认后记录完成或取消；断连只记取消请求，取消清理失败另记 ERROR |
| 工具 | REST/SDK 实际调用完成后记录；`success=false` 不记成功，交互挂起记等待，内层已映射异常不重复记录 |
| CSV | 实际状态转换后记录；只有发布事务提交 READY 才记完成，调度投递和失去批次所有权不记成功 |

CSV 后台任务使用 `taskId` 和 `attemptId` 关联日志，不假设上传请求的 trace 在线程池任务中仍然存在。

## 链路与指标

| 信号 | 覆盖范围 |
| --- | --- |
| Trace | HTTP、Agent/LLM、工具、JDBC；通过 OTel 与 Reactor 上下文传递 |
| Metrics | JVM、HTTP、Hikari 连接池等 Micrometer 指标 |
| Logs | Logback 控制台日志，可选 OTLP 导出 |

控制台格式包含时间、线程、`traceId`、级别和 logger。HTTP 响应通过 `X-Trace-Id` 返回链路标识，跨服务使用 W3C `traceparent`。排查问题时优先按 traceId 定位一次请求，再按 sessionId 或任务 ID 查找相关操作。

## 配置开关

配置来自 `application.properties`，三类导出默认关闭，可以独立开启。

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `TRACING_OTLP_EXPORT_ENABLED` | `false` | 导出链路 |
| `METRICS_OTLP_EXPORT_ENABLED` | `false` | 导出指标 |
| `LOGS_OTLP_EXPORT_ENABLED` | `false` | 导出日志 |
| `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` | `http://localhost:4318/v1/traces` | 链路接收地址 |
| `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` | `http://localhost:4318/v1/metrics` | 指标接收地址 |
| `OTEL_EXPORTER_OTLP_LOGS_ENDPOINT` | `http://localhost:4318/v1/logs` | 日志接收地址 |

默认 trace 采样率为 `1.0`，可用 `management.tracing.sampling.probability` 调整。导出使用 OTLP/HTTP，接收端可以是 Collector 或兼容的观测平台；依赖版本统一在后端 `pom.xml` 管理。

## 本地 Grafana 示例

仓库提供 `docker/observability/docker-compose.yml`，用于开发环境查看链路、指标和日志。在仓库根目录运行：

```bash
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/observability/docker-compose.yml up -d
```

在 `docker/.env` 中开启所需导出：

```properties
TRACING_OTLP_EXPORT_ENABLED=true
METRICS_OTLP_EXPORT_ENABLED=true
LOGS_OTLP_EXPORT_ENABLED=true
```

主栈中的接收地址默认指向 `otel-lgtm:4318`。重新创建后端容器使环境变量生效：

```bash
docker compose -f docker/docker-compose.yml up -d backend
```

访问 [Grafana](http://localhost:3001)，默认账号和密码均为 `admin`。在 Explore 中选择 Tempo 查看 trace、Prometheus 查看指标、Loki 查看日志；服务名为 `data-agent-management`。

如果后端直接运行在宿主机，使用表中的 localhost 接收地址即可。看不到数据时，检查导出开关、接收地址、网络连通性和后端终端中的 OTLP 错误；应用日志不会因为没有开启导出而写入数据库。
