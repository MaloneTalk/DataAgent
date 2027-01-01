# 快速开始

本文带你从零把 Data Agent 跑起来，并在前端用自然语言提第一个问题。预计耗时 10–20 分钟。

## 方式一：Docker Compose 部署（推荐）

最快的方式，自动搭建 MySQL、后端、前端。

### 前置要求

- Docker 20.10+ 与 Docker Compose v2.0+
- 支持 Linux / Windows / macOS

### 环境变量配置

以下 Docker 命令均从仓库根目录执行。已有部署请保留 `docker/.env`，直接查看[升级步骤](#升级已有部署)。首次部署时复制配置示例。

```bash
cp docker/.env.example docker/.env
```

在首次启动前编辑 `docker/.env`。

- `DATA_AGENT_MASTER_KEY` 必填。首次从仓库根目录运行 `bash docker/generate-master-key.sh`，用输出替换同名配置行。只有 Compose 文件时，可用 `openssl rand -base64 32` 生成变量值。独立备份此密钥，同一元数据库的所有实例和后续启动都要使用相同的值。
- `DB_PASSWORD` 是新建 MySQL 实例的 root 密码，默认值为 `root`。使用已有数据库时，填写该实例的实际密码。
- `JWT_SECRET` 需至少 32 个 UTF-8 字节。可运行 `openssl rand -hex 32`，将输出保存为固定值。留空或过短时，后端会生成临时密钥，重启后需重新登录。
- 如需启用 GitHub、飞书、钉钉或企业微信第三方登录，设置 `THIRD_PARTY_AUTH_PUBLIC_BASE_URL` 为前端与 `/api` 的同源外部访问地址（例如 `http://localhost:3000`），并在系统管理 → 第三方登录中维护平台配置，详见[配置](configuration.md)。

> 示例 Compose 为开发调试启用了 JVM 远程调试。生产部署请在 `backend` 中删除 `JAVA_TOOL_OPTIONS` 调试配置和 `5005:5005` 端口映射，并检查 MySQL 和后端端口的开放范围。

模型配置通过前端「资源管理 → 模型配置」页面维护：首次访问前端后按页面引导创建超级管理员并登录，再配置接入点和全局模型配置，普通用户也可以添加自己的私有模型。内置聊天需要可用模型。[外部 Agent](external-agent.md) 自行推理，可直接使用 PAT 接入。

### 启动

```bash
docker compose -f docker/docker-compose.yml up -d
```

首次启动会自动：

- 拉取 MySQL、后端、前端官方镜像（`ghcr.io/malonetalk/data-agent-*`）
- 由 MySQL 镜像内置的 `data_source.sql` 在全新数据卷上初始化数据库；已有数据卷按[升级已有部署](#升级已有部署)处理
- 启动所有服务

镜像默认使用 `dev`，可通过 `BACKEND_IMAGE_TAG`、`FRONTEND_IMAGE_TAG`、`MYSQL_IMAGE_TAG` 固定到具体版本或 `latest`。也可以只下载 `docker/docker-compose.yml`，在同目录 `.env` 中配置环境变量后直接执行 `docker compose up -d`，无需克隆仓库。

> 产品基础功能仍在快速迭代中，因此默认拉取 `dev` 镜像；1.0.0 正式发布后，默认镜像将切换为 `latest`。

修改 `docker/.env` 后执行 `docker compose -f docker/docker-compose.yml up -d`，重新创建受影响的容器。

### 升级已有部署

启动前确认已配置 `DATA_AGENT_MASTER_KEY`，已有密钥请原样保留。之前没有配置过时，按[环境变量配置](#环境变量配置)生成一次。若提示旧凭证无法读取，请在数据源管理或模型配置中重新输入对应的密码、连接 URL 或 API Key 并保存。多个配置同时报错时，先核对部署使用的主密钥。

MySQL 镜像只初始化新数据卷。升级前先备份元数据库及持久化目录，包括结果快照、CSV 上传文件和 JDBC 驱动。停止所有后端实例后，按[选择迁移脚本](#选择迁移脚本)设置 `migration`，在同一 Bash 终端执行迁移。只下载了 Compose 文件时，请在原部署目录执行命令，将 `-f docker/docker-compose.yml` 改为 `-f docker-compose.yml`。

```bash
docker compose -f docker/docker-compose.yml stop frontend backend
```

选好迁移脚本后执行以下命令。

```bash
test -s "$migration" && docker compose -f docker/docker-compose.yml exec -T mysql \
  sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -u root data_agent' < "$migration"
```

首次启用行权限会将已有表授权初始化为「全部行」。升级中断时保持停服，按当前库表结构重新选择脚本并执行，已生效的行规则不会被覆盖。迁移成功后拉取镜像并启动服务。所有实例升级后再配置行限制，启用后不要混用旧版后端。

```bash
docker compose -f docker/docker-compose.yml pull
docker compose -f docker/docker-compose.yml up -d
```

登录后检查「资源管理 → 数据源管理」。如果已有非 MySQL 数据源显示驱动无效，请先[安装对应驱动](configuration.md#4-查询数据源)，再编辑数据源选择该驱动，保存后重新测试连接。

#### 选择迁移脚本

使用与目标后端版本配套的 [migration.sql](../sql/migration.sql)。以下命令在仓库根目录用 Bash 执行，单独下载时请替换文件路径。可在元数据库执行 `SHOW COLUMNS FROM sys_user LIKE 'idp%';` 确认升级起点。

- **已升级到支持第三方登录的版本**，或升级中断时 `idp_type`、`idp_user_id` 已删除任一列，使用增量脚本。历史建索引步骤依赖这两列，不能从头运行。以下命令从第三方登录段开始提取后续所有迁移，使用图形化 SQL 客户端时也可以直接选中该段至文件末尾执行。

  ```bash
  migration=$(mktemp)
  sed -n '/^-- 第三方 OAuth2 绑定登录/,$p' sql/migration.sql > "$migration"
  ```

- **两列都还存在**，使用完整脚本。

  ```bash
  migration=sql/migration.sql
  ```

### 从源码构建镜像（开发）

需要基于本地代码构建镜像时，使用构建覆盖文件：

```bash
docker compose -f docker/docker-compose.yml -f docker/docker-compose.build.yml up -d --build
```

`restart` 不会更新容器环境变量。

### 访问

- **前端**: http://localhost:3000
- **后端**: http://localhost:8080
- **首次初始化**: 打开前端后按页面引导创建第一个超级管理员账号

后端镜像已安装 Python 运行时及 pandas、numpy、scipy、openpyxl，可直接使用 `execute_python`。

### 可观测性（可选）

需要查看 trace / metrics / logs 时，启动仓库自带的 Grafana LGTM 观测栈：

```bash
docker compose -f docker/observability/docker-compose.yml up -d
```

在 `docker/.env` 中把 `TRACING_OTLP_EXPORT_ENABLED`、`METRICS_OTLP_EXPORT_ENABLED`、`LOGS_OTLP_EXPORT_ENABLED` 设为 `true`，然后重建并重启后端：

```bash
docker compose -f docker/docker-compose.yml up -d backend
```

Grafana：http://localhost:3001（`admin` / `admin`），在 Explore 中分别查看 Tempo（trace）、Prometheus（metrics）、Loki（logs）。这只是本地示例——导出走标准 OTLP/HTTP，也可以直接把 endpoint 指向 Jaeger、SigNoz、Langfuse 等任意 OTel 后端。详见 [observability.md](observability.md)。

---

## 方式二：源码运行

适合开发调试或只想直接运行源码的场景。

### 1. 前置依赖

| 依赖 | 版本要求 | 说明 |
| --- | --- | --- |
| JDK | 17 或更高（推荐 21） | 后端基于 Spring Boot 4 |
| Maven | 3.9+ | 构建与运行后端 |
| Node.js | 22（≥ 22.13） | 与前端 CI 对齐；现有 ESLint 10 不支持 Node 18 |
| pnpm | 11.24.0 | 按 `pnpm-lock.yaml` 安装前端依赖，与 CI 和 Docker 构建一致 |
| MySQL | 5.7 或 8.x | 元数据库；SQL 脚本兼容 5.7，Docker 示例使用 8.0 |
| Python | 3，命令为 `python3` | 仅 Python 分析工具需要，另安装 pandas、numpy、scipy |

手动启动示例使用 Bash 的 `export`。Windows PowerShell 请使用 `$env:变量名 = "值"`，例如 `$env:JWT_SECRET = (openssl rand -hex 32)`；SQL 导入可在 MySQL 客户端执行 `source sql/data_source.sql`（从仓库根目录打开客户端）。

### 2. 准备元数据库

Data Agent 需要一张 MySQL 元数据库来存放语义层、数据源、会话等信息。

```bash
# 创建数据库（字符集务必为 utf8mb4）
mysql -u root -p -e "CREATE DATABASE data_agent CHARACTER SET utf8mb4;"

# 导入表结构
mysql -u root -p data_agent < sql/data_source.sql
```

`sql/data_source.sql` 包含完整的初始化表结构。已有数据库更新时，先备份数据库并停止所有后端实例，按[选择迁移脚本](#选择迁移脚本)设置 `migration`，在同一 Bash 终端执行：

```bash
test -s "$migration" && mysql -u root -p data_agent < "$migration"
```

迁移成功后再启动后端。若升级中断，排除冲突后按当前库表结构重新选择脚本并执行。

分析快照存放在 `analysis-results.directory`（默认 `.local/analysis-results`），不写数据库。每个会话使用独立的 `sessions/{sessionKey}` 目录，保存结果、附件与图表描述；读取时检查会话及用户归属。快照没有自动过期或定时清理。部署时需持久化并备份完整目录，多实例需共享访问。行数和文件大小配置见[结果存储](charts.md#图表与数据限制)。

### 3. 配置并启动后端

后端默认端口 `8080`，应用名 `data-agent-management`。启动前需要配置元数据库；模型在启动后通过前端页面配置。

### 3.1 元数据库（环境变量，推荐）

```bash
export DB_URL="jdbc:mysql://localhost:3306/data_agent?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
export DB_USERNAME="root"
export DB_PASSWORD="你的密码"
export DATA_AGENT_MASTER_KEY="替换为已备份的主密钥"
```

### 3.2 模型配置（启动后通过页面配置）

后端启动后，用管理员账号登录前端，进入「资源管理 → 模型配置」：

1. 在「模型接入点」创建 Provider 与 `baseUrl` 组合（`baseUrl` 留空使用 SDK 默认地址）。
2. 在「全局模型配置」创建模型配置并测试连接，填写模型名称和 API Key。
3. 普通用户在「我的模型」中只能选择管理员提供的启用接入点，填写自己的 API Key 和模型名称。
4. 新建会话时从可用模型中选择一个创建；会话创建后模型不可切换。

支持 `openai` / `ollama` / `dashscope` / `anthropic` / `gemini`。API Key 加密存储，管理接口只返回是否已配置。详见 [configuration.md](configuration.md#2-模型配置)。

### 3.3 认证配置（JWT）

后端集成了 JWT 登录、首次初始化与登录限流机制，首次启动前建议设置以下环境变量：

```bash
# JWT 密钥，生产环境必须设置且长度 ≥ 32 字节；留空则使用内存随机密钥（仅开发可用，重启后所有 token 失效）
export JWT_SECRET="$(openssl rand -hex 32)"  # 本地开发示例，每次执行都会生成新值

# JWT 过期时间（小时），默认 24
export JWT_EXPIRATION_HOURS="24"

```

> 空用户库首次启动时，请打开前端按页面引导创建第一个超级管理员账号；系统已有用户后初始化接口会拒绝再次创建。`JWT_SECRET` 留空或不足 32 个 UTF-8 字节会导致重启后所有 JWT 失效，生产环境必须设置稳定密钥。

> 管理员创建或重置密码的用户首次登录必须先修改密码；改密或重置密码后旧 JWT 立即失效，前端会要求重新登录。登录失败按“用户名 + IP”限流（10 分钟内失败 5 次锁定 10 分钟），登录页会显示剩余尝试次数和锁定倒计时。升级到带 JWT 会话版本校验的版本后，缺少 `ver` 的旧 token 也会失效，需要重新登录；PAT 不受影响。

> 各配置键的完整说明见 [configuration.md](configuration.md#7-认证配置jwt)。CSV 导入为可选功能；手动运行且不使用时可显式设置 `CSV_DATASOURCE_ID=0`，启用时按 [CSV 指南](csv-import.md) 配置独立托管库、读写账号和持久目录。

### 3.4 启动

```bash
cd data-agent-backend
mvn spring-boot:run "-Dspring-boot.run.arguments=--io.github.malonetalk.skill.filesystem[0].path=../skills"
```

看到日志中嵌入式容器启动在 `8080` 即成功。

启动参数将 Skill 目录指向仓库根目录的 `skills/`。默认配置 `./skills` 相对于后端进程工作目录解析，详情见 [Skill 使用指南](skills.md#添加自定义-skill)。

### 4. 启动前端

另开终端，从仓库根目录执行：

```bash
cd data-agent-frontend
pnpm install --frozen-lockfile
pnpm run dev
```

前端默认运行在 http://localhost:3000 ，开发代理已把 `/api` 转发到 `http://localhost:8080`（见 `vite.config.ts`）。

## 第一次提问

下文使用简体中文菜单名。登录后可在页面顶部切换「简体中文」或「English」。首次访问按浏览器语言偏好选择，未匹配时默认简体中文。

> **先分清两类数据库**：「数据源管理」里配置的是 **Agent 要连接、执行 SQL 数据分析的目标数据库**（你的业务库），不是第 2 步准备的元数据库 `data_agent`（后端存放语义层/数据源配置/会话的库）。元数据库在后端启动时通过环境变量 `DB_URL` 指定，不在页面上配置。

1. 打开 http://localhost:3000；空库时按初始化页面创建第一个超级管理员账号并登录，在「资源管理 → 模型配置」中维护模型接入点和全局模型配置并测试连接。普通用户可以在「我的模型」中添加私有配置；没有任何可用模型时 AI 问数不可用。
2. 在「资源管理 → 数据源管理」中新增业务库，点击「测试并保存」；仅连接通过后才创建，随后点击「激活」。列表中的「测试连接」可复测，「查看表」可确认数据库可见的表与视图，「表语义」可直达该源的语义配置。新建数据源默认禁用，查看物理表不会自动同步语义。默认内置 MySQL 驱动，其他内置驱动可通过应用配置添加；其他驱动通常可直接在「资源管理 → JDBC 驱动管理」通过常用驱动预设或 Maven 坐标安装；如果驱动需要封装特殊认证或企业自定义逻辑，管理员可上传实现 `java.sql.Driver` 的自包含 jar/zip 驱动包，避免修改后端源码和反复构建镜像；后端会按驱动自动识别 MySQL / PostgreSQL / Oracle / ClickHouse / SQL Server / 达梦 / OceanBase / SQLite，未识别的驱动按自定义模板手动填写连接 URL，PostgreSQL 可额外填写 schema。要分析本地文件，先按 [CSV 导入](csv-import.md) 配置并导入，等待任务 READY。
3. 在「语义管理 → 表语义 → 同步表或视图」选择物理表或普通视图，再把相关表/列映射成业务语言。进入「语义管理 → 指标口径」定义指标。可按业务配置计算方式、结果类型、单位、倍率和币种，例如分转元的倍率为 `0.01`，百分比的倍率为 `1`，只在展示时乘以100。完整规则见 [指标业务属性](semantic-layer.md#5-指标业务属性)。CSV 就绪表已自动同步，可直接完善语义。
4. 进入聊天界面，在顶部选择模型和数据源，模型在会话创建后锁定；数据源留空表示全部可访问的启用数据源。输入类似：*"上个月各区域销售额是多少？请用柱状图展示。"*，观察流式回答、SQL 与图表。新会话 ID 由服务端分配，反问续接保持当轮数据源选择，见[会话协议](architecture.md#会话与数据源协议)。
5. 在聊天页顶部或「资产管理 → 数据证据」打开证据详情，查看回答涉及的 SQL 执行、指标、Python 和表列来源。有[评价权限](permissions.md)的会话所有者可对来源可核验且执行成功的 SQL 点赞或点踩，点击另一项可改评，再次点击已选项可撤销。列表汇总每个回答的当前评价，反馈仅供查看，不影响后续问数。报告与 CSV 导出也可在资产管理中查看。

> 首次初始化创建的账号是超级管理员。如需多人使用，在「系统管理」中配置角色的功能权限、表白名单与隐藏列黑名单，再单个创建或批量创建用户；也可以创建邀请码，让用户从登录页的「使用邀请码注册」自行注册（注册后不自动登录）。批量创建的一次性初始密码只在结果中展示一次，可导出 CSV 保存。Agent 的语义读取、SQL 查询和导出均检查权限；未授权默认拒绝。常用权限组合见 [权限说明](permissions.md#配置角色)。

> 如果回答不准，多半是语义层/指标口径没配好，或数据源尚未接入。参见 [semantic-layer.md](semantic-layer.md) 与 [configuration.md](configuration.md)。

图表的类型、数据限制与常见错误见 [charts.md](charts.md)。需要从外部 Agent 使用数据时，在「API 访问令牌」创建 PAT，再按 [外部接入指南](external-agent.md) 配置 CLI、DeepSeek Harness 插件或直接调用 REST 工具。

分析过程中可点击输入区的「停止」，按钮显示「正在取消」。成功后消息显示「已取消，数据库任务已结束」；若显示「取消未确认」，表示后端未能确认任务已结束，可先查看执行日志。一个会话同一时间只允许一次执行，任务未结束时再次发送会被拒绝。

## 配置多表分析与派生指标

数据源连接成功后，可按下面的顺序配置多表查询和派生指标：

1. 在「表语义」同步参与分析的所有表列；确认一行代表什么，以及物理主键是否已读到。
2. 在「语义管理 → 逻辑外键」配置并启用关系，明确一对一、一对多、多对一或多对多，按顺序配对复合键字段。例如订单指向客户通常是多对一；反向查询会改变基数。关系画布用于检查当前页的连线，Agent 可跨页寻找路径。
3. 在「指标口径」先创建 SQL 基础指标，绑定已同步的「来源表」，填写度量、过滤和时间字段；再创建「引用公式」，用 `metric.sales_amount / metric.order_count` 等表达式组合基础指标。公式依赖必须属于同一来源表，倍率为 `1`。列表「拆解」可检查指标到基础指标、物理字段的依赖和直接使用方，详见 [配置示例](semantic-layer.md#配置示例)。
4. 提问时明确指标、时间和分组，例如「按客户区域统计上个月销售额与客单价」。遇到同名指标时，按本次反问中的编号或完整 key 选择。已配置指标按确认的口径执行，支持的维度、时间范围与比较方式见[执行指标](semantic-layer.md#执行指标)。

JOIN 仅允许保持主表行粒度的多对一或一对一方向，且必须覆盖目标表的完整物理主键；一对多关系登记后仍不能直接用于该方向的查询。详细限制与被拒绝时的处理见 [多表查询操作与排障](semantic-layer.md#多表查询操作与排障)。

## 常见问题

- **新增数据源连接失败，提示未找到 JDBC 驱动**：在「资源管理 → JDBC 驱动管理」中按 Maven 坐标安装对应驱动，确认状态可用后在数据源中选择该驱动。仓库与目录配置见 [configuration.md](configuration.md#4-查询数据源)。
- **安装 JDBC 驱动提示文件读写失败**：检查 `JDBC_DRIVERS_DIRECTORY` 对应目录及 Docker 卷权限；后端容器以 `appuser`（uid 1001）运行，卷目录需要可写。
- **启动后端报数据源连接失败**：检查 `DB_URL` 中的库名、账号密码，以及 MySQL 是否允许该连接方式。
- **没有管理员账号或打不开初始化页面**：空库启动后首次访问前端应自动进入初始化页；若数据库已有用户则不能再次初始化，请使用已有管理员账号登录，或由管理员在「系统管理 → 用户管理」创建普通用户。
- **登录提示还可尝试次数或进入锁定倒计时**：登录失败按“用户名 + IP”限流，10 分钟内失败 5 次会锁定 10 分钟；等待倒计时结束后再试。限流保存在单实例内存中，多实例部署时各实例独立计数。
- **前端白屏 / 接口 404**：确认后端已起在 8080，且前端的 `/api` 代理指向正确。
- **LLM 调用报错 401 / 模型不可用**：在「模型配置」中检查对应模型配置和接入点是否启用、API Key 和模型名称是否正确，并点击「测试连接」。
- **找不到内置 Skill**：检查启动日志中 `FileSystemSkillRepository path` 的绝对路径；从后端目录启动时应指向 `../skills`，新增或修改后重启后端。
- **普通用户看不到数据源或查询被拒绝**：检查角色的功能权限、目标表白名单、隐藏列配置，以及表结构是否已同步。
- **编辑数据源后显示「未测试」**：保存会清除旧测试结果，点击列表中的「测试连接」重新验证；测试不改变原有激活状态。
- **指标「拆解」提示来源表未配置，或查口径提示字段未授权**：为 SQL 指标绑定来源表，确认依赖涉及的表、度量列、过滤列和时间列均已同步并授权。
