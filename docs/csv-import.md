# CSV 导入

CSV 是托管数据来源，底层使用 MySQL。一个 CSV 分析空间包含多张导入表，沿用现有语义层及角色表权限。

## 启用

1. 按[准备元数据库](getting-started.md#2-准备元数据库)完成数据库初始化或更新。
2. **使用 CSV 前必须新建一个独立的 MySQL 数据库**（例如 `data_agent_import`），后端不会自动创建。不要使用 DataAgent 元数据库 `data_agent`，也不要复用已有业务数据库；CSV 的读连接和写连接都必须指向这个新库。创建两个专用账号，将下面的主机和密码替换为实际部署值，不要使用示例密码。

```sql
CREATE DATABASE IF NOT EXISTS data_agent_import CHARACTER SET utf8mb4;
CREATE USER 'csv_reader'@'%' IDENTIFIED BY '<read-password>';
CREATE USER 'csv_writer'@'%' IDENTIFIED BY '<write-password>';
GRANT SELECT ON data_agent_import.* TO 'csv_reader'@'%';
GRANT CREATE, INSERT, DROP ON data_agent_import.* TO 'csv_writer'@'%';
```

3. 在 DataAgent 元数据库（通常为 `data_agent`）登记一个托管数据源，连接地址指向上一步新建的导入库，且应能从后端访问。`database_name` 必须与 URL 中的实际数据库一致。

```sql
INSERT INTO datasource
    (name, type, source_type, database_name, connection_url, username, password, status, is_deleted)
VALUES
    ('CSV 分析空间', 'mysql', 'CSV', 'data_agent_import',
     'jdbc:mysql://mysql:3306/data_agent_import?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai',
     'csv_reader', '<read-password>', 'ACTIVE', 0);
SELECT LAST_INSERT_ID();
```

4. 在 `data-agent-backend/src/main/resources/application.properties` 中配置 `csv-import.*`，或设置对应环境变量，然后重启后端：

```dotenv
CSV_DATASOURCE_ID=<上一步返回的ID>
CSV_WRITER_URL=jdbc:mysql://mysql:3306/data_agent_import
CSV_WRITER_USERNAME=csv_writer
CSV_WRITER_PASSWORD=<write-password>
```

本地运行可以设置 `CSV_IMPORT_DIRECTORY` 指向持久目录。Docker Compose 已将上传目录挂载到独立 volume；不要在任务排队期间清空该目录。将数据源 ID 设为 0 可禁用导入后台任务；其他环境应使用实际登记的数据源 ID。多个后端实例运行导入时，必须共享同一个上传目录及元数据库。

5. 为需要导入的角色授予 `data:datasource:read`、`data:csv:import` 和 `semantic:table:sync`；删除另外需要 `data:csv:delete`。普通分析用户仍需配置数据表权限，上传不会自动扩大角色授权。

## 使用

1. 完成上述配置后，用拥有导入权限的账号进入「数据源管理 → CSV 分析空间 → 导入 CSV」。
2. 上传自己的 CSV 文件，按实际文件选择编码、分隔符、是否有表头及空值处理方式。
3. 填写表名和说明，检查预览内容及字段类型。调整解析选项后重新预览，已编辑的表名和说明会保留。
4. 确认导入并等待任务变成 **READY / 已就绪**，核对导入记录数。系统会自动创建物理表，无需手工建业务表；表名为 `csv_t_` 加随机后缀，列名按顺序映射为 `c001`、`c002` 等。
5. 点击已就绪任务行的「表语义」，会自动选中该任务所属的数据源；也可以从数据源列表对应行进入。表语义、指标口径和逻辑外键页顶部均可切换数据源，补充说明、业务域、数据粒度和关联关系。普通角色还需要管理员显式授予对应表权限。

当前 AI 聊天页没有数据源选择控件，普通提问默认使用当前用户所有可访问的启用数据源，其中可包含 CSV 分析空间。提问时说明数据源和导入表的业务名称，由 Agent 用 `get_datasources` 确定目标；管理页选择不改变聊天范围。自定义客户端普通提问可通过 `datasourceIds: [CSV_DATASOURCE_ID]` 限定范围，省略时使用默认范围；反问续接沿用已绑定范围并重新校验权限。多数据源时工具需传 `datasource_id`，详见 [会话协议](architecture.md#会话与数据源协议)。

添加 SQL 指标时，绑定已就绪表的 `sourceTableId`，字段可写为 `c001` 或用实际物理表名限定，不要添加数据库名前缀。派生指标通过 `metric.key` 引用基础指标，操作见[指标依赖拆解](semantic-layer.md#7-指标依赖拆解)。需要清理某次导入时，从 CSV 面板删除对应任务，让系统同时清理物理表和语义元数据；存在指标或关联引用时需先移除引用。

导入表就绪并完成授权后，可以要求 Agent 查询并生成柱状图、折线图、饼图或散点图；绘图沿用 SQL 结果及权限，操作和限制见 [图表指南](charts.md)。CSV 空间只开放系统发布的 READY 表，不通过普通视图同步入口引入手工表或视图。

- 支持 UTF-8/BOM、GB18030，以及逗号、分号、Tab 分隔。
- 支持带引号的逗号、换行和双引号转义。
- 单文件最多 50 MiB、10 万条记录、100 列；单元格最多 16 KiB（UTF-8）。超过 multipart 文件或请求大小限制时返回 HTTP 413（`PAYLOAD_TOO_LARGE`）。
- 前 1,000 条数据用于类型推断，最多展示 20 条。正式导入全量校验；错误不会被跳过或截断。
- 前导零编号、长编号优先作为文本；金额使用 DECIMAL。日期支持 `yyyy-MM-dd`，时间支持 `yyyy-MM-dd HH:mm:ss` 或以 T 分隔的同等格式，精确到秒。类型推断与正式转换均校验 MySQL 的 1000–9999 年范围；超出范围的日期会推断为文本。
- 空单元格默认 NULL，可选择保留空字符串；字符串空格及字面量 NULL 保留。
- 重名、空表头按列序号映射；实际表名和列名由服务端生成，业务名称保存到注释和语义描述中。

## 状态与恢复

```text
PREVIEWED → QUEUED → IMPORTING → DATA_READY → SYNCING → READY
写入失败 → CLEANING → IMPORT_FAILED（可调整类型并重试）
清理失败 → CLEANUP_FAILED（后台重试清理）
同步失败 → SYNC_FAILED（只重试同步，不重复导入）
删除 → DELETING → 逻辑删除；失败为 DELETE_FAILED（手动重试）
```

每个后端实例最多两个导入并发，每 5 秒轮询持久队列，重启后继续领取任务。连续十分钟未更新的写入任务会被回收并清理；重新导入使用独立批次和物理表。同步中断保留完整物理数据，重试同步不会重复导入。后台按本次提交人的权限执行，管理员可接管创建人已失去权限的任务。导入不支持断点续传、追加和覆盖。

未确认和写入失败的上传文件保留 24 小时；已成功发布的原文件删除。后台定时补偿文件和失败表清理，并回收失效批次留下的、无注册记录引用的物理表；`csv_t_` 加 32 位十六进制后缀是系统保留的表名空间，请勿手工创建同名格式的表。导入按批次提交数据库事务，失败后通过删除该次物理表补偿；导入及删除不依赖跨库事务，语义元数据与 READY 状态在元数据库事务中一起提交。

只有 READY 表能被发现、查询和导出，这个限制同样适用于超级管理员。删除会阻止新查询，清理物理表、语义元数据和权限；存在关联关系或指标引用时需先处理引用。绑定来源表的 SQL 指标按 `sourceTableId` 判断引用，派生指标由其基础指标的引用保护；被派生指标引用的基础指标也不能直接删除。系统无法确定指标的表引用归属时会阻止删除，应先完善来源表和指标定义。

CSV 指标保存时会验证来源表处于 READY。删除、发布与指标和关联写入按数据源串行执行，引用写入会重新检查表是否就绪；语义结构刷新与发布、删除共用数据源锁。

托管数据源的连接不能通过普通数据源接口修改或删除。停用数据源前应先完成导入和清理任务；部署时请保持分析账号只读，写入账号只授权导入库。

## API

| 方法与路径 | 用途 |
| --- | --- |
| POST /api/csv-imports/preview | Multipart 文件与 encoding/delimiter/header/emptyAsNull，默认 UTF-8、逗号、有表头、空值转 NULL |
| PUT /api/csv-imports/{id}/preview | 调整解析选项并重新预览 |
| POST /api/csv-imports/{id}/confirm | 提交 displayName、description 和按顺序排列的 columns，返回 HTTP 202 |
| GET /api/csv-imports/{id} | 状态查询 |
| GET /api/csv-imports?page=1&pageSize=10 | 按可见范围分页 |
| POST /api/csv-imports/{id}/sync | 重试语义同步，返回 HTTP 202 |
| DELETE /api/csv-imports/{id} | 删除上传或托管表 |

重复确认（包括并发首次确认）返回同一已提交任务，复用同一执行批次和物理表。查询不会暴露服务器文件路径或写入凭据。记录仅对创建人、超级管理员，以及拥有对应表授权的用户可见。

### 错误码

CSV 业务校验通过统一异常响应返回以下专用 `errorCode`，前端可据此区分处理方式。响应同时包含数字状态 `code`、失败原因 `message` 和恢复建议 `hint`。任务状态冲突和表引用冲突返回 HTTP 409；实际删除失败返回 HTTP 500，并保留任务供重试。

| errorCode | HTTP 状态 | 含义 |
| --- | --- | --- |
| CSV_NOT_CONFIGURED | 400 | CSV 数据源或专用写入连接未正确配置 |
| CSV_DATASOURCE_DISABLED | 400 | CSV 数据源已停用 |
| CSV_FILE_INVALID | 400 | 文件格式、编码、内容或大小不符合要求 |
| CSV_SCHEMA_INVALID | 400 | 字段定义或字段值与所选类型不匹配 |
| CSV_TASK_NOT_FOUND | 404 | 导入记录不存在或已删除 |
| CSV_TASK_STATE_CONFLICT | 409 | 当前任务状态不允许操作，或状态已被并发请求改变 |
| CSV_TABLE_NOT_READY | 403 | 表未就绪或不属于当前数据源 |
| CSV_TABLE_REFERENCED | 409 | 表仍被关联关系或指标引用 |
| CSV_DELETE_FAILED | 500 | 物理表、上传文件或语义元数据删除失败 |

认证、角色授权、请求参数绑定和 multipart 超限仍使用统一错误码；异步导入及同步的执行结果通过任务 `status` 和 `errorMessage` 查询。
