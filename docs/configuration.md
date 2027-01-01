# 配置

本文汇总 Data Agent 的各项配置：元数据库、模型配置、应用参数、查询数据源、CSV 导入、Skill、MCP 与认证。配置来源以 `data-agent-backend/src/main/resources/application.properties`、`skill.properties` 和 `docker/docker-compose.yml` 为准；密钥与部署差异通过环境变量覆盖。

## 1. 元数据库

后端自身使用 MySQL 作为元数据库。

| 配置键 | 默认值 | 说明 |
| --- | --- | --- |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/data_agent?...` | 支持 `${DB_URL:...}` 环境变量覆盖 |
| `spring.datasource.username` | `root` | 支持 `${DB_USERNAME:...}` |
| `spring.datasource.password` | `root` | 支持 `${DB_PASSWORD:...}` |
| `spring.datasource.driver-class-name` | `com.mysql.cj.jdbc.Driver` | 元数据库 JDBC 驱动类，需与默认内置 MySQL 驱动配置保持一致 |

建库使用 `sql/data_source.sql`，已有库升级时按当前表结构[选择迁移脚本](getting-started.md#选择迁移脚本)。操作步骤见[准备元数据库](getting-started.md#2-准备元数据库)。CSV 物理库和账号需另行配置，见 [CSV 导入](csv-import.md)；表、视图与指标配置见[语义层](semantic-layer.md)。

## 2. 模型配置

模型配置在「模型配置」页面由管理员和用户维护，修改后下一轮对话生效，无需重启服务。

- **模型接入点**：由拥有 `sys:model:*` 权限的用户统一维护 Provider 与可选的 `baseUrl`；普通用户创建私有模型时只能选择已启用的接入点，不能自行填写 `baseUrl`。
- **全局模型配置**：所有者 `owner_user_id=0`，对拥有 `sys:model:read` 权限的用户可见，可由拥有 `sys:model:update` / `sys:model:set-status` 权限的用户维护和启停；启用后所有用户可用于新建会话。
- **我的模型**：普通登录用户可在「模型配置 → 我的模型」添加私有配置，填写配置名称、管理员接入点、模型名称和 API Key；配置仅本人可见，可测试连接、启用、停用、删除。
- **新建会话绑定模型**：创建会话时必须提交 `modelConfigId`，可用范围是启用的全局配置和当前用户启用的私有配置；会话创建后不提供切换模型接口，若配置或接入点后续被停用、删除，该会话对话返回 `MODEL_NOT_CONFIGURED`。
- **连接测试**：`POST /api/model-config/shared/test` 和 `POST /api/model-config/mine/test` 使用最小探活请求验证模型名称、API Key 与接入点；失败时区分鉴权、超时和服务调用错误，不返回或记录 API Key。
- **Provider**：当前内置 `openai`（OpenAI 兼容）、`ollama`、`dashscope`（通义）、`anthropic`、`gemini`。Provider 列表和能力由 `GET /api/model-config/providers` 动态返回；`baseUrl` 留空时使用对应 SDK 默认地址。
- **凭证存储** 使用必填的 `DATA_AGENT_MASTER_KEY` 加密数据源密码、手填的 JDBC URL 和模型 API Key。主密钥须为 32 字节随机值的 Base64 编码，生成和备份见[环境变量配置](getting-started.md#环境变量配置)。模型配置只返回 `hasApiKey`，编辑时留空保留已有 Key。提示凭证无法读取时，请先检查主密钥，再重新输入对应字段并保存。
- 没有可用模型时，聊天页显示不可用状态；创建会话和流式对话接口也会同步校验并返回错误。

相关权限与接口：

| 能力 | 接口 | 权限 |
| --- | --- | --- |
| 查看/维护全局接入点 | `/api/model-endpoint`、`/api/model-endpoint/{id}` | `sys:model:read` / `sys:model:update` |
| 启停接入点 | `PUT /api/model-endpoint/{id}/enable`、`/disable` | `sys:model:set-status` |
| 私有模型选择启用接入点 | `GET /api/model-endpoint/options` | `analysis:chat:use` |
| 查看/维护全局模型配置 | `/api/model-config/shared` | `sys:model:read` / `sys:model:update` |
| 启停全局模型配置 | `PUT /api/model-config/shared/{id}/enable`、`/disable` | `sys:model:set-status` |
| 测试全局模型连接 | `POST /api/model-config/shared/test` | `sys:model:update` |
| 管理及测试我的模型 | `/api/model-config/mine`、`POST /api/model-config/mine/test` | `analysis:chat:use`，仅本人配置 |
| 查看已注册模型/API格式提供商 | `GET /api/model-config/providers` | 已登录用户 |
| 新建会话可用模型 | `GET /api/model-config/available` | `analysis:chat:use` |

> 「管理员」指拥有 `sys:model:*` 固定功能权限的用户，不是角色名称；拥有该权限的用户仍然可以作为普通用户创建自己的私有模型。

## 3. 应用参数

| 配置键 | 默认值 | 说明 |
| --- | --- | --- |
| `server.port` | `8080` | 后端端口 |
| `spring.application.name` | `data-agent-management` | 应用名 |
| `spring.config.import` | `classpath:skill.properties` | 引入 Skill 配置 |
| `io.github.malonetalk.clients.min-cli-version` | `1.0.4` | 外部 CLI 最低兼容版本（环境变量 `CLI_MIN_VERSION`）；通过 `User-Agent: data-agent-cli/<version>` 校验，预发布后缀按正式版本比较 |
| `io.github.malonetalk.clients.min-dsh-version` | `0.9.0` | DSH 插件最低兼容版本（环境变量 `DSH_MIN_VERSION`）；通过 `User-Agent: data-agent-dsh/<version> data-agent-cli/<cliVersion>` 中的 DSH 版本校验，预发布后缀按正式版本比较 |

DSH 插件的 `baseUrl`、`token`、`timeoutMs` 在 DSH 插件页的 `dataagent` 组件配置页维护，或写入 profile 的 `cordis.patch.yml`；说明见 [外部 Agent 接入](external-agent.md#6-使用-deepseek-harnessdsh插件)。

## 4. 查询数据源

「数据源管理」中配置的是 **Agent 连接并执行 SQL 数据分析的目标数据库**（你的业务库），与后端自身使用的元数据库（MySQL `data_agent`，见上文第 1 节）是两回事：元数据库由环境变量 `DB_URL` 指定，目标数据源在页面或 API 中配置。

后端默认通过 `jdbc-drivers.builtins` 配置内置 MySQL 驱动（用于元数据库与 CSV 导入），可以在该列表中配置多个内置驱动；内置驱动列表只读取应用配置，不扫描 classpath 自动发现。其他 JDBC 驱动通过「资源管理 → JDBC 驱动管理」按 Maven 坐标安装，后端使用 Maven Resolver 从配置的仓库解析并下载完整运行时依赖，保存到外部目录。

| 配置 | 说明 |
| --- | --- |
| `jdbc-drivers.directory` / `JDBC_DRIVERS_DIRECTORY` | 驱动 jar 存储目录，默认 `.local/jdbc-drivers`；Docker 部署需挂载持久化卷 |
| `jdbc-drivers.runtime-extension-enabled` / `JDBC_DRIVER_RUNTIME_EXTENSION_ENABLED` | 是否允许运行时扩展 JDBC 驱动，默认 `true`；设为 `false` 时禁止 Maven 安装、上传驱动包及确认候选驱动类，仅可使用配置的内置驱动 |
| `jdbc-drivers.builtins[].id` | 内置驱动固定 ID，必须为负数，避免与数据库自增驱动 ID 冲突；默认 MySQL 为 `-1` |
| `jdbc-drivers.builtins[].name` | 内置驱动显示名称 |
| `jdbc-drivers.builtins[].driver-class-name` | 内置 JDBC 驱动类 |
| `jdbc-drivers.builtins[].group-id` / `artifact-id` / `version` | 内置驱动 Maven 坐标，用于列表展示和安装冲突识别 |
| `jdbc-drivers.builtins[].description` | 内置驱动描述 |
| `jdbc-drivers.repositories[].id` | 仓库标识，省略时按顺序生成 |
| `jdbc-drivers.repositories[].url` | Maven 仓库地址，默认 `https://repo.maven.apache.org/maven2`，可追加内网 Nexus、Artifactory 或 `file://` 仓库 |
| `jdbc-drivers.repositories[].username/password` | 私有仓库认证信息，建议通过环境变量注入 |
| `jdbc-drivers.upload.max-zip-entries` / `JDBC_DRIVER_UPLOAD_MAX_ZIP_ENTRIES` | 上传 zip 允许的最大条目数，默认 500 |
| `jdbc-drivers.upload.max-jars` / `JDBC_DRIVER_UPLOAD_MAX_JARS` | 上传 zip 允许的最大 jar 数量，默认 200 |
| `jdbc-drivers.upload.max-uncompressed-bytes` / `JDBC_DRIVER_UPLOAD_MAX_UNCOMPRESSED_BYTES` | 上传 zip 解压后最大总字节数，默认 512 MiB |

默认 `application.properties` 只配置 MySQL 内置驱动。如需增加内置 PostgreSQL 等其他驱动，先在 `pom.xml` 引入对应 JDBC 驱动依赖，再在 `jdbc-drivers.builtins` 中按索引追加配置（例如 `jdbc-drivers.builtins[1].id=-2`）。每个内置驱动的 ID 必须唯一且为负数，驱动类、名称和 Maven 坐标由配置提供，不扫描 classpath 自动发现。`.properties` 文件按 ISO-8859-1 读取，配置值包含中文等非 ASCII 字符时需写成 `\uXXXX` 转义形式。

驱动管理行为：

- `jdbc-drivers.builtins` 配置的内置驱动按配置顺序显示在列表前部，ID 必须为负数（默认 MySQL 为 `-1`），不能被删除；按内置驱动的实际坐标和版本再次安装会复用该内置驱动并提示已安装，安装其他版本仍作为独立版本处理；其他驱动安装在外部目录，Docker Compose 已挂载 `data-agent-jdbc-drivers` 卷到 `/app/jdbc-drivers`；
- 前端安装弹窗提供 MySQL、PostgreSQL、Oracle、ClickHouse、SQL Server、达梦、OceanBase、SQLite 的常用坐标预设，也可以直接填写 `groupId`、`artifactId`、`version`；仅支持精确版本，不支持版本范围、`LATEST` 或 SNAPSHOT；
- 安装时可填写自定义驱动名称，留空默认使用 `artifactId`；描述字段会保存并在驱动列表展示；
- 安装是异步任务：`POST /api/jdbc-driver` 立即返回 `INSTALLING` 记录，后端线程池通过 Maven Resolver 解析完整运行时依赖（排除 test/provided/optional），记录依赖清单和 SHA-256，并扫描 `java.sql.Driver` 实现类；单个候选自动就绪，多个候选时变为 `PENDING_CONFIRM` 等待管理员确认，未找到驱动类或安装失败时变为 `FAILED`、记录 `errorCode`/`errorMessage` 并清理文件；
- 前端安装弹窗和驱动列表会自动轮询安装中状态；常见失败原因区分坐标格式错误、仓库中不存在该制品、仓库网络/服务失败、非 JDBC 驱动包等错误码；
- 同一 Maven 坐标包含多个 `java.sql.Driver` 实现时可共存多条驱动记录：先安装一个驱动类后，再次提交同一坐标并指定 `driverClassName` 会复用已下载依赖、复制到独立驱动目录并创建新驱动记录；删除单个驱动不影响其他驱动类；
- 驱动 jar 使用独立 `URLClassLoader` 隔离加载：JDBC API、JDK 和日志类父优先，驱动自身依赖子优先；删除未被数据源引用的驱动时会关闭连接池/类加载器并注销 `DriverManager` 中的驱动；
- 删除仍被数据源引用的驱动会返回冲突错误；升级驱动通过安装新版本并在数据源中切换实现；
- `jdbc-drivers.runtime-extension-enabled=false` 时，`POST /api/jdbc-driver`、`POST /api/jdbc-driver/upload` 和 `PUT /api/jdbc-driver/{id}/driver-class` 返回 `JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED`；已安装的外部驱动记录和文件保留，页面隐藏安装和上传按钮；可通过 `GET /api/jdbc-driver/runtime-extension` 查询当前开关状态；
- 支持管理员上传自包含的 `.jar` 或 `.zip` 驱动包（zip 内包含驱动 jar 及其依赖 jar）：用于封装 Kerberos、Azure AD、OCI 等复杂认证逻辑的自定义 JDBC 驱动。上传包不解析 Maven 传递依赖，认证配置由驱动内部通过连接 URL 参数或环境变量读取；上传文件会保存在外部驱动目录，记录来源 `UPLOAD`、原始文件名和 SHA-256。上传 jar 会在后端 JVM 内执行，需限制为管理员并记录操作日志。
- 上传接口为 `POST /api/jdbc-driver/upload`（multipart：`file`、可选 `name`/`description`），需要独立的 `data:jdbc-driver:upload` 权限；Maven 安装、确认驱动类、删除仍需要 `data:jdbc-driver:manage`。

通常应优先使用 Maven 坐标安装官方标准驱动。只有在驱动需要封装 Kerberos、Azure AD、OCI 等特殊认证，或需要企业内部连接逻辑时，才建议自行按 JDBC 标准实现 `java.sql.Driver` 并打包为自包含 jar/zip 上传。这样驱动维护与后端版本解耦，后续合并后端代码更新时不需要再次修改源码或重新构建镜像；认证参数通过 JDBC URL 参数、环境变量或 JVM 系统属性传入。

对应接口：`GET /api/jdbc-driver`（列表，始终包含已配置的内置驱动）、`GET /api/jdbc-driver/{id}`、`POST /api/jdbc-driver`（安装）、`PUT /api/jdbc-driver/{id}/driver-class`（确认候选驱动类）、`DELETE /api/jdbc-driver/{id}`（删除）。CLI 维护操作为 `datasource.driver.list/get/install/confirmClass/delete`。

数据源配置只需选择已安装的 JDBC 驱动，后端根据驱动类名自动识别连接模板，请求中不再传 `type`；未识别的驱动按自定义模板处理：

- `mysql`、`postgresql`、`oracle`、`clickhouse`、`sqlserver`、`dameng`、`oceanbase`、`sqlite` 为内置 URL 模板，可填写 host/port/database 自动生成连接 URL（SQLite 仍需直接填写 `connectionUrl`）；
- `custom` 模板不会自动拼接 URL，必须手动填写完整 `connectionUrl`；
- URL 模板只影响连接 URL、测试 URL 生成及少量方言行为，驱动类由已安装的 JDBC 驱动提供；
- PostgreSQL 数据源可填写可选的 `schemaName`，后端会合并为连接 URL 的 `currentSchema` 参数（已有 `connectionUrl` 中的其他参数会保留，已有 `currentSchema` 会被覆盖）；留空时使用数据库账号默认 `search_path`；
- 数据源列表返回 `driverName` / `driverValid` 用于展示绑定驱动；绑定内置驱动的数据源（默认 MySQL 为 `driverId=-1`）、CSV 托管数据源显示对应名称，驱动记录不存在或未就绪显示为无效。

> **驱动权限**：查看驱动需要 `data:jdbc-driver:read`，从 Maven 安装、确认驱动类和删除需要 `data:jdbc-driver:manage`，上传驱动包需要独立的 `data:jdbc-driver:upload`；`datasource-admin` 预设包含 `read/manage`，上传权限需要显式授予。数据源维护角色也需要驱动只读权限，以便在编辑数据源时选择驱动。

[升级已有部署](getting-started.md#升级已有部署)时，迁移脚本会创建驱动相关表、增加 `datasource.driver_id`、`datasource.schema_name` 列，并将旧版 `driver_id=0` 的默认内置 MySQL 引用迁移为 `-1`。已有 MySQL 和 CSV 数据源可继续使用内置驱动。其他未绑定驱动的数据源会显示 `driverValid=false`，需安装并绑定对应驱动后重新测试连接。

`export_table(result_id, title)` 从本会话未截断的查询或 Python 快照生成 CSV，不重新查询数据库。导出行数上限由 `analysis-results.max-rows` 控制，默认 10000 行。CSV 作为同一 Result ID 的附件保存到文件目录，不写数据库。

导出遵从快照的列顺序和行顺序，`NULL` 输出为空单元格，小数保留原始精度，必要时使用科学计数法。CSV 使用 UTF-8 BOM，文本按 CSV 规则转义，并对可能触发电子表格公式的内容添加单引号前缀。若需要不同字段、筛选条件或类型转换，应先生成新的查询或 Python 结果，再导出该 Result ID。

外部 CLI 可通过 `data-agent-cli export-result <result-id> --output result.csv`（PAT 接口 `GET /agent/results/{resultId}/export`）导出当前用户和会话下未截断的快照 CSV；不重新查询数据库，复用相同的 CSV 规则，需要 `asset:export:create` 权限，`truncated=true` 的快照会被拒绝。

> 上述内置模板之外的 JDBC 数据库可直接安装任意 Maven 坐标的 JDBC 驱动，并按自定义模板手动填写 `connectionUrl`；只有需要自动拼接 URL 或调整方言行为时才需扩展 `DataSourceType` 枚举，并验证元数据、SQL 授权与分页行为（见 [contributing.md](contributing.md)）。

> 连接信息（host/port/database/username/password）保存在元数据库中，属敏感信息，请妥善管理元数据库访问权限。

### 数据源接口与会话范围

- 新增数据源时点击「测试并保存」，连接成功后才创建；新建数据源默认停用，激活后才能分析。聊天页顶部支持多选数据源，留空时使用全部可访问的启用数据源；请求通过 `datasourceIds` 传递范围，反问续接保持当轮选择并重新校验权限。
- 创建和更新时 `name`、`driverId` 必填，默认内置 MySQL 传 `driverId: -1`，具体内置驱动 ID 以配置和驱动列表为准，`type` 由后端根据驱动自动识别。编辑保存后 `testStatus` 重置为未测试，请点击「测试连接」。更新、删除会清理该源的连接池缓存。
- 更新时省略可选字段或传 `null` 保留原值。密码与 `connectionUrl` 留空也会保留原值。要改回按主机、端口和数据库名连接，请勾选清除 URL，或在更新请求中省略 `connectionUrl` 并传 `clearConnectionUrl: true`。SQLite 和自定义驱动必须保留或重填完整 URL。
- 删除为逻辑删除，保留语义及会话数据源范围。已选择的数据源被删除或撤权后，后续工具调用会拒绝；可在下一条消息中调整数据源选择。
- 数据源创建、更新、删除与启停接口返回 `data: { "value": true }`。列表和详情只通过 `hasConnectionUrl` 标记是否配置了连接 URL，不返回密码或连接 URL。
- `GET /api/jdbc-driver` 返回已配置内置驱动和已安装驱动列表；`GET /api/datasource` 的返回项包含 `driverName` / `driverValid` 展示字段。
- `GET /api/datasource/options` 供聊天、表语义、逻辑外键与指标页面共享，按表授权过滤，只含 `id`、`name`、`type`、`status`。
- `GET /api/datasource/{id}/objects` 返回已同步对象的 `tableName` 与 `objectType`，`/{id}/columns` 返回列信息，均用于角色数据范围配置，要求 `sys:role:grant`。

普通视图和表共用语义同步及表列授权，但底表授权不自动继承到视图。CSV 托管数据源不能通过普通数据源接口修改连接或删除，启用方式见下文。

### 测试连接与查看物理对象

在「数据源管理」列表中点击「测试连接」可验证已保存配置，列表显示最近测试状态（`SUCCESS` / `FAILED`，`null` 表示未测试）；该状态不是持续健康监控，也不会自动激活或禁用数据源。点击「查看表」可实时读取当前连接可见的表、普通视图、对象类型和备注；读取失败可在抽屉中「重新加载」。点击「表语义」可直接跳到该数据源的语义列表，再执行同步。

| 接口 | 请求与返回 | 所需权限 |
| --- | --- | --- |
| `POST /api/datasource/test` | 请求体与创建数据源相同；返回 `data: { "success": true, "message": "连接成功" }`，不保存配置或测试状态 | `data:datasource:create` |
| `POST /api/datasource/{id}/test` | 使用已保存凭据测试并更新 `testStatus`；返回 `success` 和 `message` | `data:datasource:update` |
| `GET /api/datasource/{id}/physical-tables` | 实时对象数组，如 `[{ "tableName": "orders", "objectType": "TABLE", "remarks": "订单" }]`，按名称排序 | `data:datasource:update` |

物理对象读取不写入语义层，不能替代「同步表或视图」。它与 `/{id}/objects` 不同：后者只读已同步对象且用于角色授权。连接测试使用临时连接池，结束后关闭，不替换正在使用的查询连接池；驱动缺失仍返回明确的依赖安装提示。普通连接失败时检查响应内的 `success`，不能仅凭 HTTP 成功判断连接可用。

`preview_data` 执行只读 SELECT，超时 30 秒，模型最多看到 100 行、16000 字符的预览。完整结果保存为本会话的 `result_id`，行数与文件大小受配置限制。Python、图表和导出使用未截断的快照。工具范围见[内置工具](architecture.md#7-agent-内置工具)，SQL 限制见[权限规则](permissions.md#后端执行规则)。

## 5. Skill 加载源

配置前缀：`io.github.malonetalk.skill`。支持四种来源，可同时使用：

```properties
# 文件系统来源
io.github.malonetalk.skill.filesystem[0].path=./skills
io.github.malonetalk.skill.filesystem[0].source=local-fs
io.github.malonetalk.skill.filesystem[0].writeable=true

# Git 来源（自动同步）
io.github.malonetalk.skill.git[0].url=https://github.com/your-org/your-skills.git
io.github.malonetalk.skill.git[0].branch=main
io.github.malonetalk.skill.git[0].local-path=/tmp/skills-cache
io.github.malonetalk.skill.git[0].source=git-repo

# Nacos 来源（需显式指定 skillNames）
io.github.malonetalk.skill.nacos[0].server-addr=127.0.0.1:8848
io.github.malonetalk.skill.nacos[0].skill-names[0]=data-query

# classpath 来源
io.github.malonetalk.skill.classpath[0].resource-path=skills
io.github.malonetalk.skill.classpath[0].source=classpath-skills
```

仓库内置示例：`skills/data-query/SKILL.md`。

文件系统路径相对于后端进程的工作目录解析。进入 `data-agent-backend/` 启动时，需把路径设为 `../skills`：

```bash
mvn spring-boot:run "-Dspring-boot.run.arguments=--io.github.malonetalk.skill.filesystem[0].path=../skills"
```

Docker 后端工作目录为 `/app`，镜像已复制 `/app/skills`，默认 `./skills` 可直接使用。Skill 由 `AgentFactory` 在启动时加载并注册；新增或修改本地文件后重启后端，镜像内文件更新还需重新构建。Git 的 `auto-sync` 控制仓库同步，不会自动重新注册 Skill。

## 6. MCP Server 配置管理

通过 API `/api/mcp-server` 保存外部 MCP Server 配置，支持两种形态：

- **STDIO**：填 `command`、`args`、`env`。
- **HTTP/SSE**：填 `url`、`headers`、`queryParams`。

`PUT /api/mcp-server/{id}/enable` 与 `/disable` 仅更新配置状态。当前 Agent 尚未连接这些 Server 或注册它们的工具，详见 [architecture.md](architecture.md#4-mcp-配置管理)。读取、编辑与启停分别要求 `sys:mcp:read`、`sys:mcp:update`、`sys:mcp:set-status`。

## 7. 认证配置（JWT）

前缀：`jwt`。所有值均从环境变量注入，`application.properties` 中不存任何密钥明文。

| 配置键 | 环境变量 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `jwt.secret` | `JWT_SECRET` | 空 | JWT 签名密钥。**生产环境必须设置且长度 ≥ 32 字节**；留空或不足 32 个 UTF-8 字节时会使用临时随机密钥，重启后旧 JWT 失效。 |
| `jwt.expiration-hours` | `JWT_EXPIRATION_HOURS` | `24` | Token 过期时间（小时）。 |

对应环境变量写法：

```bash
export JWT_SECRET="$(openssl rand -hex 32)"  # 每次执行都会生成新密钥，生产部署应固定保存并复用
export JWT_EXPIRATION_HOURS="24"
```

> ⚠️ **不要把密钥写进 `application.properties` 并提交到仓库**。`application.properties` 中仅声明占位符 `${JWT_SECRET:}`，实际取值由环境变量注入。

### 首次初始化超级管理员

- `GET /api/auth/setup-status` 公开返回 `{ initialized: boolean }`，表示 `sys_user` 是否已有用户。
- `sys_user` 为空时，前端自动引导到初始化页，通过 `POST /api/auth/setup` 提交 `{ username, password, displayName }` 创建第一个超级管理员（`role_id=0`、`is_super_admin=1`、`must_change_password=0`）；创建成功后跳转登录页，不自动签发 token。
- 初始化接口用进程内互斥锁保护“检查用户为空 + 创建”，单实例下并发请求只会成功一个；已有用户后返回 `SYSTEM_ALREADY_INITIALIZED`。其他用户管理入口仍不能创建超级管理员。

### 登录、限流与日志

- `POST /api/auth/login` 接受 `{ username, password }`，返回 `{ token, user }`；`user` 包含 `mustChangePassword`。前端将 token 存入 `localStorage`，后续请求通过 `Authorization: Bearer <token>` 携带。
- 登录失败按 `规范化用户名 + IP` 在单实例内存中计数：10 分钟窗口内失败 5 次后锁定 10 分钟，登录成功清零。多实例部署时各实例独立计数。
- 登录失败返回 `INVALID_CREDENTIALS`、`ACCOUNT_DISABLED` 或 `LOGIN_RATE_LIMITED`；错误响应 `data` 为 `{ remainingAttempts, retryAfterSeconds }`。前端据此显示剩余尝试次数或锁定倒计时，并在锁定期间禁用登录按钮。
- 仅在登录成功后打印 INFO 日志，包含 `userId`、IP、UA；不单独记录登录失败日志，不新增登录审计表，不记录密码。

### 密码与强制修改

- 本地密码使用 BCrypt 存储；长度下限 6 位、上限 72 字节。
- 管理员单个/批量创建用户或重置用户密码后设置 `sys_user.must_change_password=1`；邀请码注册、用户自行修改密码及初始化创建的超级管理员不强制改密。
- 强制改密期间 `AuthInterceptor` 只放行标注 `@LoginRequired(allowWhenPasswordChangeRequired = true)` 的接口（当前为 `GET /api/auth/me` 和 `POST /api/auth/change-password`），其他接口返回 `PASSWORD_CHANGE_REQUIRED`；前端进入独立改密页。
- 用户自己改密或管理员重置密码后递增 `sys_user.token_version`，改密成功后需重新登录。

### JWT 会话版本与入口策略

- JWT 在 `sub` 中保存用户 ID，在 `ver` 中保存 `token_version`。`AuthInterceptor` 每次请求校验账号启用状态、会话版本和强制改密标记；`ver` 缺失、非法或与数据库不一致均返回 `UNAUTHORIZED`。升级到版本校验后旧 token 缺少 `ver` 会失效，需要重新登录。
- 禁用用户由每次请求的账号状态检查立即失效；改密或重置密码通过 `token_version` 使旧 JWT 立即失效。PAT 认证路径不校验 JWT 版本，改密码不影响 PAT。
- `AuthInterceptor` 负责 `/api/**` 的 JWT 认证、身份建立和清理；登录、邀请码注册、初始化状态、初始化、第三方登录平台列表、第三方登录授权与回调、一次性交换码换 token 以及版本查询（`GET /api/version`）允许匿名访问。`@LoginRequired` 声明只需登录的接口，`allowWhenPasswordChangeRequired` 默认 `false`，方法级声明优先于类级；固定功能权限仍由 `@RequirePermission` 和方法切面校验，未声明策略的接口默认拒绝。
- 外部 Agent 访问受保护的 `/agent/**` 接口时，通过 `User-Agent` 携带客户端版本，并使用 Bearer PAT。`/agent/public/skill` 仅校验版本，`/agent/public/meta` 无需认证或版本校验。PAT 管理接口 `/api/auth/pats` 使用 JWT 和 `access:pat:manage` 权限。详见[接口与令牌范围](external-agent.md#2-接口与令牌范围)。
- 「系统管理」中可配置角色功能权限、表白名单与隐藏列黑名单，再为用户分配一个角色。Agent 语义工具、SQL 查询、导出与相关管理操作均执行后端权限校验；权限变更在后续请求和敏感工具调用时重新读取，不写入 JWT。`GET /api/auth/me` 返回当前用户、角色、超级管理员标记、强制改密标记与有效权限编码，前端据此控制路由和按钮。完整授权规则见 [permissions.md](permissions.md)。

### 第三方登录绑定（标准 OAuth2 / 企业微信）

第三方账号只作为本地账号的绑定方式，不替代本地账号。本地账号始终保留用户名密码，可绑定多个第三方平台；同一第三方身份只能绑定一个本地账号，同一本地账号每个平台保留一条有效绑定。解绑后仍可使用本地密码登录。

- 数据表：`sys_user_identity` 保存 `(user_id, provider, external_user_id, external_display_name)` 及审计字段，使用逻辑删除保留解绑历史，不在数据库建立唯一约束；唯一性由 `ThirdPartyIdentityService` 在事务内锁定 `third_party_auth_provider` 配置行（`SELECT ... FOR UPDATE`）后检查并插入，避免并发重复绑定。`third_party_auth_provider` 由管理员维护第三方登录平台配置（标准 OAuth2 / 企业微信），`client_secret` 使用 `CredentialEncryptor` 加密保存。旧版 `sys_user.idp_type/idp_user_id` 字段由 `sql/migration.sql` 清理。
- 标准 OAuth2 实现：`StandardOAuth2Adapter` 使用 Spring Security `spring-security-oauth2-core` 的 `OAuth2AuthorizationRequest`、`OAuth2AccessToken`、`OAuth2AccessTokenResponse`、`ClientAuthenticationMethod`、`AuthorizationGrantType` 模型，HTTP 调用使用现有 `RestClient`；只支持授权码模式和 userinfo 身份获取，不支持 OIDC/id_token。配置项覆盖端点、客户端凭据、scopes、token 请求格式（FORM/JSON）、客户端认证方式、token 参数名映射（兼容钉钉的 `clientId/clientSecret/grantType` 以及不发送 `redirect_uri`）、access token 字段路径、userinfo token header/prefix 以及用户标识/昵称字段路径。userinfo 的嵌套路径使用点号分隔，多个候选字段用逗号或空格分隔并按顺序取首个非空值。
- 回调地址：由全局 `third-party-auth.public-base-url`（环境变量 `THIRD_PARTY_AUTH_PUBLIC_BASE_URL`）与平台 `code` 自动生成 `{publicBaseUrl}/api/auth/oauth/{code}/callback`，不再由管理员逐平台填写。`code` 创建后不可修改。管理员在后台复制回调地址到第三方平台应用配置即可。
- 管理员配置接口：`/api/sys/third-party-auth` 提供列表、详情、创建、更新、启用、停用和删除；读取需要 `sys:third-party-auth:read`，管理需要 `sys:third-party-auth:manage`。删除仍存在用户绑定的平台返回 `THIRD_PARTY_PROVIDER_IN_USE`；`client_secret` 更新时留空保留原密文，接口永不返回明文。前端「系统管理 → 第三方登录」提供 GitHub、飞书、钉钉、企业微信模板及自定义标准 OAuth2 配置，模板只预填表单字段，不提交到后端。企业微信配置使用 `clientId` 填写企业 CorpID、`clientSecret` 填写应用 Secret，并在 `authorizationUri` 查询参数中带上 `agentid=应用 AgentID`（例如 `https://login.work.weixin.qq.com/wwlogin/sso/login?agentid=1000000`）；企业微信后台还需配置可信域名（需完成归属验证和 ICP 备案验证）、应用可见范围及企业可信 IP 白名单。平台配置支持可选的 `icon_url`（管理接口字段 `iconUrl`），可为空或配置 http/https 地址/站内路径，用于登录页和账号绑定页展示平台图标；前端在图标缺失或加载失败时回退显示平台名称首字母。
- 协议适配器：平台配置表含 `adapter` 字段，默认 `STANDARD_OAUTH2`。核心流程通过 `ThirdPartyAuthAdapterRegistry` 按 `adapter` 分派，适配器只负责授权跳转和回调身份解析；回调接口把全部查询参数和一次性 state 附加属性交给适配器，因此后续 CAS、SAML 等非标准流程可实现 `ThirdPartyAuthAdapter` 接入，而不改动绑定、交换码和 JWT 主流程。当前内置适配器为标准 OAuth2（`STANDARD_OAUTH2`）和企业微信（`WECOM`）：企业微信适配器从 `authorizationUri` 读取 `agentid` 并生成 Web 登录链接，缓存企业应用 access_token，再用授权 code 调用 `auth/getuserinfo` 解析 `userid`/`openid`。
- 错误归类：第三方返回的授权或平台错误码会映射为具体业务码，便于前端直接提示原因，包括 `THIRD_PARTY_AUTH_PERMISSION_DENIED`（应用权限不足）、`THIRD_PARTY_AUTH_IP_NOT_ALLOWED`（服务器出口 IP 未加入可信白名单，如企业微信 `60020`）、`THIRD_PARTY_AUTH_CLIENT_INVALID`（客户端或可信域名配置无效）、`THIRD_PARTY_AUTH_CODE_INVALID`（授权码无效或过期）、`THIRD_PARTY_AUTH_SCOPE_INVALID`（授权范围配置错误）和 `THIRD_PARTY_AUTH_REQUEST_INVALID`（授权请求无效）；无法归类时回退 `THIRD_PARTY_AUTH_FAILED`。
- 用户接口：`GET /api/auth/providers` 返回启用平台；`GET /api/auth/oauth/{provider}/login` 发起登录授权；`POST /api/auth/oauth/{provider}/bind` 由已登录用户发起绑定并返回授权地址；`GET /api/auth/oauth/{provider}/callback` 处理回调，统一重定向到 `frontend-result-path`（默认 `/oauth/callback`），通过 `result=login|bound|error` 及 `code`/`provider`/`error` 参数返回结果，由前端结果页决定跳转 `/chat`、`/settings/bindings` 或展示错误；登录成功后前端调用 `POST /api/auth/oauth/exchange` 换取现有格式 JWT。`GET /api/auth/bindings` 和 `DELETE /api/auth/bindings/{provider}` 需要登录。长期 JWT 不放入 URL，第三方 access token 不持久化。
- 绑定冲突返回 `THIRD_PARTY_IDENTITY_ALREADY_BOUND`（第三方身份已绑定其他账号）或 `THIRD_PARTY_PROVIDER_ALREADY_BOUND`（当前账号已有该平台绑定）；未绑定第三方账号登录返回 `THIRD_PARTY_ACCOUNT_NOT_BOUND`；state 和一次性交换码失效分别返回 `THIRD_PARTY_AUTH_STATE_INVALID`、`THIRD_PARTY_EXCHANGE_CODE_INVALID`；平台不可用返回 `THIRD_PARTY_PROVIDER_NOT_FOUND`。
- 安全加固：发起登录/绑定时设置短时效 `HttpOnly + SameSite=Lax` flow Cookie，state 和一次性交换码绑定同一 flowId，跨浏览器复制回调链接无法完成登录/绑定；登录失败限流和 state/交换码使用 Caffeine 限制容量和自动过期；OAuth 公共接口使用 Bucket4j 令牌桶按 IP 限流；第三方端点在保存配置时校验 HTTP 主机白名单并拒绝默认解析到回环/私网/链路本地地址的主机。
- 当前 state 和一次性交换码保存在单实例有界内存中，TTL 由 `third-party-auth.state-ttl`（默认 10 分钟）和 `third-party-auth.exchange-code-ttl`（默认 2 分钟）控制，容量由 `state-max-entries` / `exchange-code-max-entries` 控制，HTTP 请求超时由 `connect-timeout` / `read-timeout` 控制；多实例部署需要把状态存储和限流改为共享存储。

| 配置键/环境变量 | 说明 |
| --- | --- |
| `third-party-auth.public-base-url` / `THIRD_PARTY_AUTH_PUBLIC_BASE_URL` | 前端与 `/api` 的同源外部访问基地址，用于生成 OAuth2 回调地址和前端跳转地址；Docker Compose 默认 `http://localhost:3000`，生产环境改为实际域名 |
| `third-party-auth.frontend-result-path` / `THIRD_PARTY_AUTH_FRONTEND_RESULT_PATH` | 前端统一认证结果页路径，默认 `/oauth/callback`；登录、绑定和错误结果都跳转到该路径，由前端决定后续业务路由 |
| `third-party-auth.state-ttl` / `THIRD_PARTY_AUTH_STATE_TTL` | 授权 state 有效期，默认 `10m` |
| `third-party-auth.exchange-code-ttl` / `THIRD_PARTY_AUTH_EXCHANGE_CODE_TTL` | 一次性登录交换码有效期，默认 `2m` |
| `third-party-auth.state-max-entries` / `THIRD_PARTY_AUTH_STATE_MAX_ENTRIES` | 单实例 state 缓存最大条目数，默认 `10000` |
| `third-party-auth.exchange-code-max-entries` / `THIRD_PARTY_AUTH_EXCHANGE_CODE_MAX_ENTRIES` | 单实例交换码缓存最大条目数，默认 `10000` |
| `third-party-auth.allowed-http-hosts` / `THIRD_PARTY_AUTH_ALLOWED_HTTP_HOSTS` | 允许使用 `http` 的端点主机白名单，逗号分隔；默认 `localhost,127.0.0.1,::1` |
| `third-party-auth.allowed-private-hosts` / `THIRD_PARTY_AUTH_ALLOWED_PRIVATE_HOSTS` | 允许解析到私网/回环地址的端点主机白名单，适用于内网自建 IdP；默认空 |
| `third-party-auth.connect-timeout` / `THIRD_PARTY_AUTH_CONNECT_TIMEOUT` | 访问第三方端点连接超时，默认 `5s` |
| `third-party-auth.read-timeout` / `THIRD_PARTY_AUTH_READ_TIMEOUT` | 访问第三方端点读取超时，默认 `15s` |
| `rate-limit.cache.maximum-size` / `RATE_LIMIT_CACHE_MAXIMUM_SIZE` | 本地限流 Bucket 缓存最大条目数，默认 `10000` |
| `rate-limit.cache.expire-after-access` / `RATE_LIMIT_CACHE_EXPIRE_AFTER_ACCESS` | 本地限流 Bucket 空闲过期时间，默认 `30m` |
| `rate-limit.policies.oauth-login.capacity` / `RATE_LIMIT_OAUTH_LOGIN_CAPACITY` | 登录授权入口按 IP 的令牌桶容量，默认 `60` |
| `rate-limit.policies.oauth-login.window` / `RATE_LIMIT_OAUTH_LOGIN_WINDOW` | 登录授权入口令牌桶时间窗口，默认 `1m` |
| `rate-limit.policies.oauth-bind.capacity` / `RATE_LIMIT_OAUTH_BIND_CAPACITY` | 绑定授权入口按 `userId + IP` 的令牌桶容量，默认 `30` |
| `rate-limit.policies.oauth-bind.window` / `RATE_LIMIT_OAUTH_BIND_WINDOW` | 绑定授权入口令牌桶时间窗口，默认 `1m` |
| `rate-limit.policies.oauth-callback.capacity` / `RATE_LIMIT_OAUTH_CALLBACK_CAPACITY` | 回调入口按 IP 的令牌桶容量，默认 `60` |
| `rate-limit.policies.oauth-callback.window` / `RATE_LIMIT_OAUTH_CALLBACK_WINDOW` | 回调入口令牌桶时间窗口，默认 `1m` |
| `rate-limit.policies.oauth-exchange.capacity` / `RATE_LIMIT_OAUTH_EXCHANGE_CAPACITY` | 交换码入口按 IP 的令牌桶容量，默认 `60` |
| `rate-limit.policies.oauth-exchange.window` / `RATE_LIMIT_OAUTH_EXCHANGE_WINDOW` | 交换码入口令牌桶时间窗口，默认 `1m` |

### 用户管理、批量创建与邀请码注册

- 管理员可在「系统管理 → 用户管理」单个或批量创建 LOCAL 账号。批量创建 `POST /api/sys/user/batch` 支持两种用户名方式：按前缀生成（`usernamePrefix` + 补零序号，1~100 个）或显式账号列表（`username[,displayName]`）；密码方式支持统一指定或前缀加 8 位随机后缀。初始密码只在创建响应中返回一次，不写入日志；服务端使用 BCrypt 保存哈希，并校验用户名唯一、密码长度和 72 字节上限。管理员创建或重置密码的用户首次登录必须先修改密码，修改完成并重新登录后才能访问其他业务接口。
- 用户列表 `GET /api/sys/user` 支持 `status` 筛选；`PUT /api/sys/user/batch-status` 接受 `{ "ids": [...], "status": 0|1 }`，忽略已经处于目标状态的用户并只更新需要变更的账号。批量操作仍检查 `sys:user:set-status`，普通操作者不能修改超级管理员，最多一次处理 100 个用户。
- 邀请码管理使用独立权限：列表要求 `sys:invite:read`，创建和启停要求 `sys:invite:manage`，创建和启用时还需 `sys:user:assign-role`。邀请码保存在 `sys_invite_code`，`max_uses=0` 表示不限次数；创建接口提交 `expiryDays`（0~3650，0 表示永不过期），由后端计算 `expire_time`；邀请码明文保存供管理员查看和复制注册链接。
- 公开注册接口 `POST /api/auth/register` 接受 `{ inviteCode, username, password, displayName }`，角色由邀请码决定，不接收客户端角色 ID；成功后创建启用的 LOCAL 账号但不自动登录，用户回到登录页自行验证初始密码。注册在同一事务中锁定并校验角色、使用 `used_count` CAS 占用一次邀请码次数、检查用户名唯一并插入账号，失败整体回滚。邀请码无效返回 `INVITE_CODE_INVALID`，并发占用冲突返回 `INVITE_CODE_USAGE_CONFLICT`，用户名已存在返回 `USERNAME_ALREADY_EXISTS`。
- 删除角色时若仍被用户引用则始终拒绝；若仅存在启用邀请码，需要管理员确认后调用 `DELETE /api/sys/role/{id}?disableInviteCodes=true`，服务在同一事务内锁定角色、禁用邀请码、清理授权并逻辑删除角色。前端通过 `GET /api/sys/role/{id}/active-invite-count` 获取需要确认的邀请码数量。

## 8. 安全提示

- 不要把 `DATA_AGENT_MASTER_KEY`、`JWT_SECRET` 或模型 API Key 写入仓库。限制元数据库和备份的访问权限，主密钥与数据库备份分开保管。
- 生产环境必须设置长度不少于 32 字节的 `JWT_SECRET`；留空只适合本地开发。
- 登录限流保存在单实例内存中，多实例部署时各实例独立计数；登录成功日志包含 IP 与 UA，请按部署环境控制日志访问权限。
- 目标数据源的连接信息会保存在元数据库中，请限制元数据库账号、网络与备份访问权限。
- 仓库的 Compose 示例默认启用 JVM 远程调试。生产部署请删除 `backend` 的 `JAVA_TOOL_OPTIONS` 调试配置和 `5005:5005` 映射。

## 9. 可观测性（OpenTelemetry）

日志通过 SLF4J / Logback 输出，默认只写终端，不落库。trace、metrics、logs 的 OTLP 导出默认关闭，可分别开启。日志分级、操作切面和接入方式见[可观测性](observability.md)。

| 配置键 | 环境变量 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `management.tracing.sampling.probability` | - | `1.0` | 采样率（0.0–1.0） |
| `management.tracing.propagation.type` | - | `w3c` | 跨服务传播格式 |
| `management.tracing.export.otlp.enabled` | `TRACING_OTLP_EXPORT_ENABLED` | `false` | 是否导出 trace |
| `management.opentelemetry.tracing.export.otlp.endpoint` | `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` | `http://localhost:4318/v1/traces` | OTLP trace 地址 |
| `management.otlp.metrics.export.enabled` | `METRICS_OTLP_EXPORT_ENABLED` | `false` | 是否导出 metrics |
| `management.otlp.metrics.export.url` | `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` | `http://localhost:4318/v1/metrics` | OTLP metrics 地址 |
| `management.logging.export.otlp.enabled` | `LOGS_OTLP_EXPORT_ENABLED` | `false` | 是否导出日志 |
| `management.opentelemetry.logging.export.otlp.endpoint` | `OTEL_EXPORTER_OTLP_LOGS_ENDPOINT` | `http://localhost:4318/v1/logs` | OTLP logs 地址 |

> 仅查看终端日志时无需配置任何项。接入 Collector 时，把对应 `*_ENABLED` 设为 `true` 并指向 OTLP 地址即可；三种信号可独立开启。

## 10. CSV 导入（可选）

分析连接登记在 `datasource` 中并使用只读账号；写连接由后端 `csv-import.*` 配置，两者必须指向同一个独立 MySQL 托管库。完整建库与授权 SQL 见 [csv-import.md](csv-import.md)。

| 配置键 | 环境变量 | 配置要求 |
| --- | --- | --- |
| `csv-import.datasource-id` | `CSV_DATASOURCE_ID` | 已登记且启用的 CSV 数据源 ID；不使用时显式设为 `0`，Compose 默认 `0` |
| `csv-import.directory` | `CSV_IMPORT_DIRECTORY` | 可写的持久上传目录；建议手动部署显式设置绝对路径。Compose 固定为 `/app/csv-imports` 并挂载 volume |
| `csv-import.writer-url` | `CSV_WRITER_URL` | 指向独立导入库的 JDBC URL，与只读数据源的实际数据库一致 |
| `csv-import.writer-username` | `CSV_WRITER_USERNAME` | 具有导入库 CREATE、INSERT、DROP 权限的专用账号 |
| `csv-import.writer-password` | `CSV_WRITER_PASSWORD` | 写入账号密码 |

`spring.servlet.multipart.max-file-size=50MB`、`max-request-size=51MB` 为当前上传限制；解析及导入还有 10 万行、100 列等业务限制，单改 multipart 配置不会扩大这些限制。后台每个实例最多两个任务并发，多实例必须共享上传目录和元数据库。

## 11. 图表

图表复用本会话未截断的指标查询、SQL 或 Python 快照，聊天与报告使用 ECharts 渲染。后端镜像已包含 Python 及分析依赖，源码运行时需自行安装。

| 配置键 | 默认值 | 说明 |
| --- | --- | --- |
| `analysis-results.directory` | `.local/analysis-results` | 快照、图表描述及附件目录，需可写并持久化 |
| `analysis-results.max-rows` | `10000` | 查询、Python 快照及表格导出的行数上限，最大可设 `50000` |
| `analysis-results.max-bytes` | `67108864` | 结果文件大小限制，默认 64 MiB，最大可设 256 MiB |
| `analysis-results.python-command` | `python3` | Python 可执行命令 |

仓库 Compose 将结果目录固定为 `/app/analysis-results` 并挂载持久卷。行数可在 `.env` 设置 `ANALYSIS_RESULTS_MAX_ROWS`。如需设置 `ANALYSIS_RESULTS_MAX_BYTES` 或 `ANALYSIS_RESULTS_PYTHON_COMMAND`，还需在 `backend.environment` 中传入对应变量。

快照按会话保存，不自动过期或定时清理；备份需包含整个结果目录。展示限制、下载参数和图表用法见[图表与结果](charts.md)。


## 二次验证配置

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `auth.second-factor.enabled` | `true` | 是否开启整个项目的二次验证机制（`AUTH_2FA_ENABLED`） |
| `auth.second-factor.step-up-ttl` | `30m` | 敏感操作 step-up JWT 有效期（环境变量 `AUTH_2FA_STEP_UP_TTL`） |
| `auth.second-factor.force-super-admin` | `true` | 是否强制超级管理员绑定 2FA（`AUTH_2FA_FORCE_SUPER_ADMIN`） |
| `auth.second-factor.totp-issuer` | `DataAgent` | TOTP otpauth URI 中的签发者名称（`AUTH_2FA_TOTP_ISSUER`） |
| `auth.second-factor.public-base-url` | 回退到 `third-party-auth.public-base-url` | CLI 浏览器验证页面外部地址（`AUTH_2FA_PUBLIC_BASE_URL`） |
| `auth.second-factor.verification-session-ttl` | `5m` | CLI/外部 Agent 浏览器验证会话有效期（`AUTH_2FA_VERIFICATION_SESSION_TTL`） |
| `auth.second-factor.passkey.enabled` | `false` | 是否开启 Passkey；开启时要求 `rp-id` 与非空 `allowed-origins`（`AUTH_PASSKEY_ENABLED`） |
| `auth.second-factor.passkey.rp-id` | 空 | Passkey Relying Party ID，必须与前端访问域名一致（`AUTH_PASSKEY_RP_ID`） |
| `auth.second-factor.passkey.rp-name` | `Data Agent` | Passkey 展示名称（`AUTH_PASSKEY_RP_NAME`） |
| `auth.second-factor.passkey.allowed-origins` | 空 | 允许的 WebAuthn origin，逗号分隔（`AUTH_PASSKEY_ALLOWED_ORIGINS`） |
| `auth.second-factor.passkey.challenge-ttl` | `5m` | Passkey 挑战有效期（`AUTH_PASSKEY_CHALLENGE_TTL`） |
| `auth.second-factor.passkey.max-credentials-per-user` | `10` | 单用户 Passkey 凭证上限（`AUTH_PASSKEY_MAX_CREDENTIALS_PER_USER`） |

Passkey 需要 HTTPS 安全上下文（`localhost` 例外）并绑定稳定域名；反向代理场景需正确配置 `rp-id` 和 `allowed-origins`。CLI/外部 Agent 的浏览器验证页面地址由 `auth.second-factor.public-base-url`（或 `THIRD_PARTY_AUTH_PUBLIC_BASE_URL`）生成。
