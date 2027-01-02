# 语义层

语义层保存业务词语与表、列、关系、指标之间的对应关系，帮助 Agent 选择数据来源并按统一口径查询指标。

## 1. 为什么需要语义层

例如“销售额”需要明确来源表、金额字段、过滤条件，以及使用下单时间还是结算时间。先维护这些定义，再让 Agent 按需查询，可以减少猜测和口径不一致。

## 2. 语义层的组成

管理操作的权限以各 Controller 的 `@RequirePermission` 标记为准。指标读取、创建、更新和删除分别要求 `semantic:metric:read`、`semantic:metric:create`、`semantic:metric:update`、`semantic:metric:delete`；仅登录不足以访问。表列、关系管理还检查当前用户的数据范围，结构同步要求 `semantic:table:sync`。前端入口是「语义管理」（`/semantic` 会跳到 `/semantic/domain`），代码在 `src/views/semantic` 与 `src/views/metric`。完整规则见 [permissions.md](permissions.md)。

| 概念 | 说明 | Controller |
| --- | --- | --- |
| **域（Domain）** | 业务主题分组，如"交易""用户"；Agent 会读取域名与描述，用它先判断该去哪些域找表 | `DomainController` |
| **逻辑表 / 普通视图** | 给物理表或普通视图补充业务语义，含对象类型（`TABLE` / `VIEW`）、领域、描述、数据粒度（一行代表什么）、业务唯一键、可见性、物理对象是否存在 | `TableSemanticController` |
| **逻辑列** | 给物理列补充业务含义和语义类型（标识、维度、度量、时间、地点）；同步缓存会保存物理类型、主键与索引提示，供 Agent 生成 SQL 前参考 | `TableColumnSemanticController` |
| **表关系** | 表间 JOIN 字段配对、四种关系基数与启禁状态，供 Agent 寻找路径；执行时仍检查方向和目标主键 | `TableRelationSemanticController` |
| **关系工作区** | 按所选数据源分页查看表与关系画布，支持关键词与排序；仅返回两端都位于当前页且可见的关系 | `TableRelationWorkspaceController` |
| **指标口径** | 指标的业务标识（`metric_key`）、公式、时间字段、过滤，以及计算方式、结果类型、单位、倍率和币种。支持逻辑删除（`is_deleted`），前端在「语义管理 / 指标口径」维护 | `MetricController` |
| **同步** | 拉取物理表结构变更到语义层、刷新物理表存在状态 | `TableSemanticSyncController` |

## 3. 同步机制

1. `SchemaReader` 通过 JDBC 读取表、普通视图和列；表额外读取主键与索引。CSV 表是否就绪由调用它的业务服务判断。
2. `service.semantic` 的同步服务比较当前元数据与已保存记录，并在事务中写入变化。同步保留人工描述和业务唯一键，物理描述仅作缺省补充。
3. 管理界面标记缺失或信息不完整的表列，便于补齐。同步会导入或恢复所选对象；「刷新物理状态」只标记缺失，不导入或恢复字段。

| 接口 | 用途 |
| --- | --- |
| `GET /api/semantic/tables/sync/candidates` | 按 `datasourceId` 获取表与普通视图候选，响应含 `objectType`，可分页、关键词过滤与排序 |
| `POST /api/semantic/tables/sync` | 同步选定表或普通视图的物理结构与语义缓存 |
| `POST /api/semantic/tables/sync/physical-status` | 刷新物理缺失状态 |
| `GET /api/semantic/tables/relations/workspace` | 按 `datasourceId`、`page`、`pageSize`、`keyword`、`sortOrder` 获取关系画布 |

关系画布按当前页表节点加载列与可见关系，跨页关系不在当前画布展示；画布不提供 `enabled` 筛选参数。管理列表使用 MyBatis-Plus 数据库分页；同步候选来自 JDBC 元数据，读取后再筛选和分页。

### 表与普通视图

在「语义管理 → 表语义 → 同步表或视图」选择对象；列表、同步候选、关系画布、角色授权和数据证据会区分对象类型。接口使用 `tables` 路径和 `tableName` 字段，普通视图与表共用领域、描述、粒度、业务唯一键、可见性及关系管理。

视图字段来自视图的输出列，不推断底表主键、索引或业务唯一键，也不展开视图定义追溯底表血缘。数据证据以实际查询的视图对象记录来源。底表权限和隐藏列不会自动继承到视图，需单独授权视图及其输出列，见 [普通视图权限](permissions.md#普通视图)。

当前仅支持连接所选 catalog/schema 范围内的普通视图（PostgreSQL 可通过数据源 `schemaName` 指定 schema），不额外支持物化视图或跨库对象发现。连接账号需要具备对应元数据与查询权限；CSV 数据源只允许已就绪的导入表，不开放手工视图。

### 业务唯一键

在「语义管理 → 表语义 → 编辑」中选择一列或一组字段，声明它们共同唯一标识一行。例如订单表的 `tenant_id` 与 `order_no` 可以组成一个业务唯一键。表和普通视图都支持配置，每个对象维护一组键字段。

业务唯一键是管理员声明的业务语义，独立于同步得到的物理主键和索引。保存配置不会创建数据库约束，也不会查询数据验证唯一性或非空性；使用前需确认字段组合确实符合业务粒度。

- 先同步对象及其字段，再从当前存在的字段中选择。字段名不能为空或重复，匹配时忽略首尾空白和大小写，保存时保留已同步字段的实际名称。
- API 提交字段实际名称，不要附加表名前缀、表达式或 SQL 定界符；字段名本身包含的双引号、反引号会保留。
- 同步和刷新物理状态都保留键配置。对象或键字段被标记为物理缺失时，列表显示失效原因；可以清空或重新选择键，也可以保留原键只修改描述等信息。恢复对象或字段后需完整同步。
- 重置表语义会清空业务唯一键。对已标记物理缺失的对象执行重置，还会删除该对象的表列语义及关联逻辑关系。
- 编辑所需权限和组合键的整体过滤规则见 [业务唯一键权限](permissions.md#业务唯一键)。

`PUT /api/semantic/tables` 通过 `businessKeyColumns` 配置业务唯一键，例如：

```json
{
  "datasourceId": 1,
  "tableName": "orders",
  "domain": "trade",
  "tableDescription": "订单",
  "dataGranularity": "每行代表一份订单",
  "businessKeyColumns": ["tenant_id", "order_no"],
  "isVisible": true
}
```

仅 `businessKeyColumns` 支持省略或传 `null` 时保留原配置，传 `[]` 清空，传非空数组替换整组键。其他表语义字段仍按原更新规则处理，不要把此请求当作所有字段均可省略的局部更新。

`GET /api/semantic/tables` 返回的 `businessKeyColumns` 是完整键字段列表，未配置时为 `[]`，任一键字段未授权时为 `null`；`businessKeyInvalidReason` 是物理对象或键字段缺失的原因，无物理失效或无权读取该键时为 `null`。这些状态以最近同步或刷新的物理缓存为准。

## 4. Agent 使用方式

Agent 查询前按需调用语义工具：

1. `get_datasources`：列出当前会话可用的数据源；存在多个数据源时先调用它。
2. `get_domains(datasource_id=...)`：返回可用领域的 `name` 与 `description`，让模型先选业务域。
3. `get_tables(datasource_id=..., domains=[...])` 返回表和视图的名称、领域、描述与数据粒度。粒度说明一行代表的实体或事件，例如“每行一笔订单”。
4. `get_metric_caliber(datasource_id=..., targets=["实付销售额","订单数"], dimension_hints=["城市"])`：检索完整指标名称、别名或 key，只提示匹配的同表维度。核对全部指标后再查询。
5. `get_table_schema(datasource_id=..., table_name=..., target_tables=[...])`：返回指定表的同步字段信息，包括字段名、物理类型、语义类型、主键、字段描述和可见业务键。多表查询可传 `target_tables`，以指标来源表为主表，在字段信息后追加覆盖全部目标表的候选路径，含中间表、按连接顺序排列的字段配对、基数、备注与 JOIN 阻断原因。寻路不受选表时的领域筛选限制。完整单表结构还展示本表出发的可见关系；选定方案后，再读取其他参与表（包括中间表）的 schema。
6. `query_metrics` 按确认的指标 key、维度和筛选条件查询数据，见[执行指标](#执行指标)。

例如 `get_tables(datasource_id=1, hint="收货 城市", top_k=5)` 按表名、描述、数据粒度、领域和可见字段检索。`domains` 限制候选范围。`metadata.items` 中的 `matchedColumns` 列出相关字段（如有），`matchedCount` 和 `truncated` 表示命中表数及是否截断。省略检索参数可浏览目录。

`get_table_schema(datasource_id=1, table_name="orders", hint="实付 支付时间", top_k=8)` 按相关性返回字段，另保留可见主键、完整业务键及返回方案中的主表连接键。`metadata.matchedColumns` 仅列出入选的命中字段，`matchedCount` 和 `columnsTruncated` 表示命中字段总数及是否截断。两个工具的 `hint` 最多 256 字符、32 个不同关键词，可用空格分隔。`top_k` 仅与 `hint` 一起使用，查表默认 5、范围 1–20，查字段默认 12、范围 1–50。

上述工具使用当前会话允许的数据源与可信用户上下文；除列出数据源的 `get_datasources` 外，存在多个数据源时都必须传 `datasource_id`。领域、表、列和关系结果会按授权范围过滤；SQL 执行仍需再次授权，不能通过跳过 schema 工具绕过表列限制。

逻辑外键的新增、修改必须明确指定一对一、一对多、多对一或多对多。服务端检查禁止自连接、两组字段等长、表列可用及权限，并拒绝重复连接，包括反向重复、字段配对相同但顺序不同或基数冲突的配置。编辑时排除当前记录，禁用记录也参与去重。

画布分别显示启用状态和 `invalidReason`。失效原因仅描述定义、表或字段的问题；某个方向不允许 JOIN 不代表整条关系失效。编辑框按顺序预览每一对连接字段，便于确认复合键的含义。

`get_table_schema` 的可选 `target_tables` 接受 1–5 个目标表（至少一个不同于 `table_name`），仅使用已启用、表和完整连接字段均可用且已授权的关系。复合键按位置配对，反向遍历反转基数；多个目标仅在共享表使用同一父关系时合并。自连接和重复表角色不受支持。

每个目标最多查找 3 跳、保留 32 条路径，请求最多展开 10000 次边，合并每个目标最多尝试 1000 种组合。最终返回最多 3 个候选，优先允许执行的方案，再按连接数排序。达到限制返回 `truncated=true`，未找到完整方案返回 `NOT_FOUND_WITHIN_LIMITS`，均不能证明全局不存在其他路径。

`joinPolicyStatus=ALLOWED` 表示每步为多对一或一对一，且声明字段覆盖被连接表完整物理主键。业务唯一键不能替代物理主键。基数未知、一对多、多对多或主键无法证明的方案均返回 `BLOCKED`，不能直接执行。寻路与 SQL 执行共用 JOIN 规则，实际 SQL 仍需重新授权和校验。

最短路径不代表业务口径正确，应结合关系备注、表描述和指标选择，有歧义时澄清。INNER/LEFT JOIN 按口径决定，不用 `SUM(DISTINCT 金额)` 掩盖重复计数。

### 多表查询操作与排障

先在「语义管理 → 逻辑外键」新增关系，选择来源表、目标表和关系基数，再按相同顺序配对两端字段并启用。例如 `orders.customer_id → customers.id` 应声明为多对一；从 `customers` 反向连接 `orders` 会变成一对多，不能保持客户表行粒度。仅登记关系并不代表两个方向均可执行。

调用工具时，以计算指标的主表为 `table_name`，把需要连接的维度表放入 `target_tables`：

```json
{
  "datasource_id": 1,
  "table_name": "orders",
  "target_tables": ["customers", "regions"]
}
```

`get_table_schema` 在主表字段文本后追加 `JOIN plans` JSON。确认候选的 `joinPolicyStatus=ALLOWED`，再读取各目标表和中间表的 schema，按返回的连接顺序和完整字段配对生成 SQL。此处返回关联路径，不返回指标计算结果，也不自动执行 JOIN。

执行器会再次校验 SQL，聊天、外部 REST / CLI 的 `preview_data` 与导出使用同一规则，超级管理员也需满足 JOIN 规则。被拒绝时会返回 `SQL_NOT_ALLOWED`，消息中的 `SQL validation blocked` 和 `Hint` 说明原因及修改方向：

| 提示原因 | 处理方式 |
| --- | --- |
| 没有启用且匹配完整字段的多对一 / 一对一关系 | 检查连接方向、基数、启用状态和复合键配对；主表优先选明细或事件表 |
| 目标主键不完整或无法证明 | 同步目标表物理主键，并在 ON 条件中覆盖全部主键；业务唯一键和普通唯一索引不能替代物理主键 |
| 不支持的 JOIN 类型或条件 | 使用直接表的 `INNER JOIN` / `LEFT JOIN`，ON 仅用明确限定的 `别名.列 = 别名.列`，复合键用 AND 连接 |
| 重复表、别名或派生表 JOIN | 拆成独立查询；当前不支持自连接、同表多角色、派生表 JOIN、CROSS / RIGHT / FULL / NATURAL JOIN、USING、OR 或表达式连接条件 |

候选全为 `BLOCKED` 或搜索达到限制时，先检查关系定义、已同步主键与表列授权；确实需要一对多计算时，应改以明细表为主表或分开查询，按业务粒度汇总。不要反复提交相同 SQL，也不要通过 `SUM(DISTINCT 金额)` 消除重复记录。

`get_table_schema` 只在整组键字段均已同步、物理存在、对 AI 可见且当前用户有权读取时返回该组业务唯一键；未配置或任一条件不满足时在 `metadata` 中返回 `businessKeyColumns: []`，不会把组合键截成部分字段。工具将其作为管理员声明提供给 Agent，不作为数据库已保证唯一性的证明。

### 指标精确查询与澄清

指标工具按 `datasource_id` 检索。`targets` 和 `metric_key` 首次查询时互斥。仅确认后重读时同时传 `metric_key` 和原始 `targets`。省略检索参数时分页浏览目录。`metric_key` 未找到时不回退。同一数据源出现重复有效 key 时返回配置冲突。有权查看未绑定来源的指标时，精确查询该 key 返回 `METRIC_SOURCE_MISSING`。单个目标超过 64 个可读口径、总计超过 128 个不同的可读精确匹配、各歧义组合计超过 128 个候选，或单个目标的建议短语位置超过 4096 个时，工具返回 `METRIC_CANDIDATE_LIMIT_EXCEEDED`，请缩小范围或使用完整 key。

名称和别名统一做 NFKC 全半角归一化、大小写折叠、首尾及连续空白处理。别名支持逗号、顿号、分号、斜杠、竖线和换行，保存时去重；英文短语中的空格不拆分。仅完整名称、显式配置的别名或完整 key 可作为命中。相同目标对应多个可读口径时，按标识、名称、别名顺序展示，仍需用户选择。

例如“净销售额（扣除退款）”的括注是名称的一部分。只查“净销售额”时，如未配置该别名且没有其他完整命中，该指标只作为建议返回。

已知标识时用 `metric_key` 精确查询。否则优先用 `targets` 逐项传完整名称或别名，保留业务限定，只传最终目标。例如“不看退款额，只看净销售额和订单数，按城市分组”传 `{"targets":["净销售额","订单数"],"dimension_hints":["城市"]}`。单个目标也放入 `targets`，不要传问题原句。区分查询日期和指标限定，例如“上月的7日留存率”提取“7日留存率”。重读保留原始输入（原顺序的 `targets`）。`targets` 和 `dimension_hints` 各接受 1–32 个不重复的值，每组最多 4096 个字符。只有按需传入 `dimension_hints` 且具有表结构读取权限时才返回匹配的同表维度。

只有整体 `lookupStatus=RESOLVED` 才能将核对过的 key 交给 `query_metrics`，无需额外传入派生指标依赖的 key。

- `PARTIAL` 表示有目标未完整匹配。查看 `targets` 各项的 `status` 和 `suggestions`。即使其他目标已匹配或有歧义，本批也不会进入确认流程或取得执行口径。保留全部目标，核对缺项后整批重查。用户明确接受替代口径后才能替换对应目标。
- `RESOLVED` 的 `metadata.items` 列出本次确定的指标。每项包含 `metricKey`、`name` 和 `sourceTable`。`matchedTerm` 提供归一化后的命中词，直接按 `metric_key` 检索时为所传 key，`matchedBy` 标明命中的是标识（`KEY`）、正式名称（`NAME`）或别名（`ALIAS`）。无法确定对应词时省略这两项。`valueType`、`unit` 和 `currencyCode` 分别提供已配置的结果类型、单位和币种。可选字段 `description` 提供最多 80 个字符的说明，`calculationType` 标明计算类型。所有基础指标共用同一可见时间列时提供 `timeField`。如果请求了维度，按 `sourceTable` 从 `dimensionsByTable` 获取分组字段，同一张表只列一次。分组使用维度的 `field`，有说明时附带 `name`。
- 同表维度提示需要 `data:schema:read`，只列出有权使用、标记为维度、地点或时间的可见字段，只展示字段名等于提示词或说明包含提示词的字段。缺少维度时传 `dimension_hints` 或查询表结构。一次最多提示 32 个维度，按不同来源表平均分配名额。与同表命中指标 key 同名的字段不会列入提示。`dimensionsTruncated=true` 表示还有更多。其他字段和跨表关联用 `get_table_schema` 核实。
- `AMBIGUOUS` 表示完整匹配到多个可读口径，须请用户明确选择。`candidates` 只列当前组前 3 项，包含 key、名称、简短说明、已配置的结果类型、单位和币种、来源表和可见的共同时间列（如有），`candidateCount` 是当前组的可读候选总数。不同命中词即使候选相同也分别确认，`matchedTerm`（如有）表示当前组的命中词。每次请用户选择一组，同时传入所选 `metric_key` 和原始输入重读。重读会复核当前权限下的全部命中，包括已确认的组和独立指标。若仍需选择，继续确认当前返回的候选。全部确认后，`RESOLVED` 一并返回所选指标和独立命中的指标。
- `REREAD_REQUIRED` 且 `requiresClarification=false` 表示当前组已确认，但重读的 key 或原始输入缺失或不匹配。将 `confirmedMetricKey` 作为 `metric_key`，在同一会话和数据源带原始输入重读，无需再次确认。此时仍不能执行查询。
- `CANCEL_REQUIRED` 表示候选无法恢复或原问题重查超限。用户明确同意取消后才能缩小范围重新检索。聊天中通过 `ask_user` 提问，请用户回复“取消本轮”。取消不会把任何候选标记为已读。
- `NOT_FOUND` 且 `restartRequired=true` 表示本轮选择失效。请在原会话和数据源用原始输入重新检索，省略 `metric_key`。其他未命中情况请核对名称、key 和数据源。

例如，实付销售额配置了别名“实付金额”，订单数配置了别名“订单量”，来源表有可见维度“城市”。调用 `get_metric_caliber(targets=["实付金额","订单量"], dimension_hints=["城市"])` 可得到以下 `metadata`。

```json
{
  "lookupStatus": "RESOLVED",
  "datasourceId": 1,
  "requiresClarification": false,
  "items": [
    {
      "metricKey": "sales_amount",
      "name": "实付销售额",
      "matchedTerm": "实付金额",
      "matchedBy": "ALIAS",
      "valueType": "MONEY",
      "unit": "元",
      "currencyCode": "CNY",
      "sourceTable": "orders",
      "description": "按支付时间汇总已支付订单的实付金额",
      "calculationType": "EXPRESSION",
      "timeField": "paid_at"
    },
    {
      "metricKey": "order_count",
      "name": "订单数",
      "matchedTerm": "订单量",
      "matchedBy": "ALIAS",
      "valueType": "NUMBER",
      "unit": "单",
      "sourceTable": "orders",
      "description": "按已支付订单号去重计数",
      "calculationType": "DISTINCT_COUNT",
      "timeField": "paid_at"
    }
  ],
  "dimensionsByTable": {
    "orders": [{"field": "city", "name": "城市"}]
  }
}
```

同一会话中可将 `{"metric_keys":["sales_amount","order_count"],"dimensions":["city"]}` 交给 `query_metrics`。

澄清按用户和会话隔离。存在歧义时，指标执行、SQL、Python、图表、报告和导出工具返回 `METRIC_CLARIFICATION_REQUIRED`。重复调用、改传其他 key 或切换数据源都不能跳过确认。清空或删除会话会清除待选项和已读版本。

聊天通过 `ask_user` 展示顺序固定的候选。用户可在任一组回复“取消本轮”，放弃整轮澄清且不确认任何候选。确认和取消只接受当前提问的回复。数字回复表示展示的编号，超出范围时须重新选择。数字 key 请写成 `key=1`，其他 key 可直接回复。若 `key=1` 本身也对应另一个候选，请改用展示编号。确认后需带上所选 `metric_key` 和原始输入重读，直到取得 `RESOLVED`。

原问题的可读命中集合、候选分组或相关指标口径变化时，整轮选择失效。用原始输入重查后，若仍有歧义，按新的候选重新确认。若无法找回原始输入，用 `ask_user` 询问用户是否取消本轮。用户明确取消并生效后再按当前需求重新检索。原数据源停用或访问权限撤销后，系统在复核时清除待选项。

外部 Agent 沿用同一 `X-Session-Id` 调用 `confirm_metric_choice`，每次都将当前的 `metadata.choiceId` 原样传入 `choice_id`。参见[外部调用示例](external-agent.md#查询指标口径与关联路径)。

- 用户选定指标后提交 `{"choice_id":"<当前组的 choiceId>","metric_key":"paid_sales"}`。若 `metadata.confirmed=true`，以所选 `metric_key` 和原始输入重读。若为 `false`，仅传原始输入重新检索。每次需要澄清且有候选时都须请用户选择当前组。
- 在任一组选择、重读或重查期间，或收到 `CANCEL_REQUIRED` 时，用户明确同意取消本轮后提交 `{"choice_id":"<当前的 choiceId>","cancel":true}`。等 `metadata.cancelled=true` 后再按用户需求重新检索。

目录、候选和建议只展示当前用户可读取的已绑定来源指标。目录返回 `metric_key`、`name`、`description` 和 `unit`。候选和建议提供 `metricKey`、`name`、简短说明和已配置的 `valueType`、`unit`、`currencyCode`。候选另提供 `sourceTable` 和可见的 `timeField`。说明最多 80 个字符。

每个未匹配的目标最多返回 5 个可读建议，在 `metadata.targets[].suggestions` 按目标读取。简称、词组和名称补全只用于推荐。例如“7日留存率”只找到“留存率”时返回 `PARTIAL`，不能直接改用“留存率”。

- 如果所有目标都没有完整匹配或建议，返回 `NOT_FOUND`。
- 如果存在缺项，已完整匹配的目标在 `targets` 中显示各自的状态，只有整批 `RESOLVED` 才返回可执行的 `items`。

新增或变更业务库表结构后，请先在「语义管理 / 表语义」里同步物理表，再让 Agent 查询。

## 5. 指标业务属性

指标管理支持以下属性：

| API 属性 | 数据库类型 | 配置规则 |
| --- | --- | --- |
| `calculationType` | `VARCHAR(32)` | `EXPRESSION` 普通表达式、`DISTINCT_COUNT` 去重计数、`RATIO` 分子分母计算、`SNAPSHOT` 快照，默认 `EXPRESSION`。该属性描述计算特征；SQL 模式维护 `measureExpr`，FORMULA 模式维护指标引用公式，见第 7 节。 |
| `valueType` | `VARCHAR(16)` | `NUMBER` 普通数值、`MONEY` 金额、`PERCENT` 百分比；空值表示未配置。 |
| `unit` | `VARCHAR(32)` | 标准结果单位，最多32个字符，保存时去除首尾空白。普通数值、金额配置结果类型后必须填写；百分比由后端固定为 `1`，表示无量纲比值。 |
| `resultMultiplier` | `DECIMAL(24,12)` | 标准结果 = 度量表达式原始结果 × 倍率，默认 `1`，必须大于0，最多12位整数和12位小数。Java使用 `BigDecimal`；API以十进制字符串返回，前端也以字符串提交，避免浮点精度丢失。 |
| `currencyCode` | `VARCHAR(3)` | 金额必须填写 JDK 认可的3位币种代码，保存时转为大写；其他结果类型保存时清除币种。仅表示结果币种，不自动执行换汇。 |

例如 `SUM(amount_cent)` 的单位配置为元、倍率配置为 `0.01`、币种配置为 `CNY`；若表达式已除以100，则倍率配置为 `1`，避免重复转换。百分比表达式应返回比值，倍率必须为 `1`，例如 `0.1234` 展示为 `12.34%`，不要提前乘以100。多币种数据必须先过滤到一种币种，或明确表达式中的换汇规则。

去重计数和比率应按目标区间重新计算，快照不可跨时间直接累加。任意 SQL 查询不会自动改写为指标定义；依赖定义与拆解见第 7 节。SQL 口径的零分母、快照时点与缺失处理须在表达式和说明中定义，信息不足时由 Agent 澄清。

### 管理界面

入口为「语义管理 / 指标口径」。列表展示五个业务属性；新增与编辑表单位于 `data-agent-frontend/src/views/metric/components/MetricEditDialog.vue`。

- 新建表单默认普通表达式、普通数值、倍率 `1`，填写单位后保存。
- 名称保留“净额”“实付”等限定。同义词只填口径相同的常用称呼，例如为“净销售额（扣除退款）”补充“退款后销售额”。若含税、币种等限定用于区分指标，建议将它们写在括号前。
- 检索摘要最多展示 80 个字符，把与相近指标的关键区别写在说明开头。
- 选择百分比后，表单将单位设为 `1`、倍率设为 `1`，并禁用这两个输入。切换为其他类型后，需确认单位和倍率符合当前表达式。
- 金额类型显示币种输入；切换为其他类型时清除币种。后端同样校验币种及百分比倍率，直接调用API也受这些规则约束。
- 当前列表关键词搜索只过滤已加载的当前页，可匹配名称、key及同义词，不是跨页搜索。

### API 创建与更新

`POST /api/metric` 创建指标，`PUT /api/metric/{id}` 更新指标，详情与分页查询返回上述属性。创建时 `datasourceId`、`metricKey`、`name` 必填；更新时 `name` 必填，不允许修改 `metricKey` 或数据源。SQL 与 FORMULA 的完整请求见[配置示例](#配置示例)。

更新时未传或为 `null` 的字段通常保留原值，再按最终结果类型校验和归一化。显式提交 `definitionType: "SQL"` 时，`sourceTableId` 以本次请求为准，省略或传 `null` 会清空来源表，需要保留时一起提交；不传 `definitionType` 则保留原来源表。切到 `FORMULA` 会清空来源表、过滤和时间字段。可选文本可以用空串清空，但已配置普通数值或金额的单位不能清空，结果类型不能用空串重置。金额切为普通数值或百分比时会清除原币种。

CSV 托管数据源的 SQL 指标绑定 `sourceTableId` 后，字段由该来源表解析，可用 `SUM(c001)` 或 `SUM(csv_t_<实际后缀>.c001)`；来源表须已就绪，不能跨表或增加数据库名前缀。FORMULA 模式使用 `metric.key` 引用基础指标。具体使用与删除引用规则见 [CSV 导入](csv-import.md)。

## 6. 最佳实践

- **先接数据源，再配语义**：语义依附于物理表，顺序不要反。
- **结构变更后先同步**：字段类型、主键、索引提示来自物理库同步；旧缓存会让 Agent 拿不到最新 schema。
- **优先配置高频指标口径**：把最常问、最容易错的指标（销售额、退款、复购等）口径显式化，收益最高。
- **关系要准**：多表查询的准确率高度依赖表关系配置。
- **根据真实问法维护别名**，定期查看漏匹配、误匹配和反复澄清的脱敏问句。对口径相同的说法补充别名，对容易混淆的口径分别写清差异。

## 7. 指标依赖拆解

`definitionType` 指定 `SQL` 基础口径或 `FORMULA` 引用公式，默认 `SQL`。两种模式用 `measureExpr` 保存表达式，最多 500 字符；SQL 模式通过 `sourceTableId` 绑定来源表并解析物理列依赖。计算方式 `calculationType` 与定义模式相互独立。

- 基础指标配置来源表和聚合表达式，如 `SUM(orders.paid_amount_cent / 100)`、`COUNT(DISTINCT orders.order_id)`，直接引用来源表的物理列。
- 派生指标用 `metric.key` 引用指标标准值，如 `metric.sales_amount / metric.order_count`；支持数字、四则运算、括号及多级指标依赖。依赖须使用同一来源表，各自保留过滤条件和时间字段，派生指标倍率固定为 `1`。
- 保存时自动解析并校验依赖；名称可修改，key 保持稳定。依赖边从当前定义生成，不另存一份。禁止循环、失效引用和跨数据源引用。修改子定义时同步校验受影响的上层定义；被引用对象不能直接删除。

FORMULA 模式至少引用一个指标，不支持 SQL 函数、CASE 或直接引用物理字段。保存时清空派生指标自己的 `sourceTableId`、`filters` 和 `timeField`，来源表由基础指标推导；过滤和时间口径应分别配置在基础指标中。绑定来源表的 SQL 度量及过滤不允许子查询或跨表字段，时间字段须是该来源表的物理列。依赖解析最多支持 32 层、128 个指标节点；超限拒绝保存或读取。

CSV 指标要求来源导入表已就绪，正在删除的表不能再被引用。

派生定义检查来源表和币种兼容性。查询时按各依赖自身的过滤条件、时间字段和目标区间、分组重新计算去重与比率，先应用子指标倍率再组合，并按口径处理零分母和缺失值，不能把 `NULL` 当作 `0`。

### 配置示例

以下假设订单表每行一笔订单，来源表 ID 为 `7`，原始金额以分存储；请替换为实际数据源、表 ID 和字段名。

1. 创建实付销售额 `sales_amount`，使用 SQL 模式、来源表 `orders`、度量 `SUM(orders.paid_amount_cent / 100)`，单位元、倍率 `1`、币种 `CNY`。
2. 创建订单数 `order_count`：SQL 模式、同一来源表、度量 `COUNT(DISTINCT orders.order_id)`，单位单、倍率 `1`。
3. 两个基础指标都配置 `orders.status = 'paid'` 和时间字段 `orders.paid_at`。
4. 创建客单价 `average_order_value`：FORMULA 模式，公式 `metric.sales_amount / metric.order_count`，单位元/单、倍率 `1`、币种 `CNY`。

在「指标口径 → 新增」中选择「基础口径」并绑定来源表，再填写两个基础指标；创建派生指标时切到「引用公式」。来源表选择框只列出已同步、物理存在且对 AI 可见的对象，前端加载还需 `semantic:table:read`。来源表 ID 可从 `GET /api/semantic/tables?datasourceId=1&page=1&pageSize=100` 返回的 `data.items[].id` 取得，不能使用数据源 ID 代替。

例如，调用 `POST /api/metric` 创建上述实付销售额。

```json
{
  "datasourceId": 1,
  "metricKey": "sales_amount",
  "name": "实付销售额",
  "aliases": "实付金额,订单实付金额",
  "description": "按支付时间汇总已支付订单的实付金额",
  "definitionType": "SQL",
  "sourceTableId": 7,
  "measureExpr": "SUM(orders.paid_amount_cent / 100)",
  "filters": "orders.status = 'paid'",
  "timeField": "orders.paid_at",
  "valueType": "MONEY",
  "unit": "元",
  "resultMultiplier": "1",
  "currencyCode": "CNY"
}
```

按第 2、3 步创建 `order_count` 后，再用同一接口创建派生指标：

```json
{
  "datasourceId": 1,
  "metricKey": "average_order_value",
  "name": "客单价",
  "definitionType": "FORMULA",
  "measureExpr": "metric.sales_amount / metric.order_count",
  "calculationType": "RATIO",
  "valueType": "MONEY",
  "unit": "元/单",
  "resultMultiplier": "1",
  "currencyCode": "CNY",
  "description": "按目标区间重算销售额和去重订单数；订单数为0时返回NULL，不把缺失值当作0"
}
```

点击指标的「拆解」可查看派生指标、基础指标、物理列及直接使用方；重复出现的节点标为「共享依赖」。物理列依赖包含度量、过滤和时间字段，依赖图表示定义，不代表已执行查询。

### API 与 Agent

- `GET /api/metric/{id}/dependencies` 返回 `rootId`、`nodes`、`edges`、`usedBy` 和 `definitionHash`。节点类型为 `SQL`、`FORMULA`、`COLUMN`；边从当前指标指向其依赖。`usedBy` 仅包含可读取的直接使用方，不是所有间接上游。
- `get_metric_caliber` 省略检索参数时分页列出已绑定来源且可访问的指标。每页最多 20 个可读指标。`hasMore=true` 时优先将 `nextCursor` 作为下次的 `cursor`。游标对应的口径失效时从首页重新查询。存在歧义时需按[指标精确查询与澄清](#指标精确查询与澄清)确认。依赖子项变化会改变闭包版本，使待确认的口径选择失效。本轮选择失效时须按原问题重新检索。
- `query_metrics` 按本会话已读取且版本一致的口径查询，`preview_data` 用于普通 SELECT 查询。模型看到最多 100 行预览，完整有界结果保存在 `result_id` 中；快照默认最多 10000 行。Python、图表和导出复用未截断的结果引用，数据证据记录同一 SQL 查询流程。

拆解接口要求 `semantic:metric:read`，并检查整个依赖闭包涉及的表列授权。受限用户查看 SQL 指标的拆解图前须绑定来源表。直接使用方中无法读取的指标不会返回。详见 [指标定义与依赖权限](permissions.md#指标定义与依赖)。

### 执行指标

在同一用户、会话和数据源下，先调用 `get_metric_caliber`，确保要查询的每个指标都已取得 `RESOLVED`。目录和候选不能用于执行。派生指标版本包含全部依赖，无需单独确认未请求输出的依赖。外部调用应复用同一 `X-Session-Id`。任一指标未读取、被重新创建或依赖口径变化时，整批查询会被拒绝，重新读取对应口径后再执行。每次执行仍会检查当前权限。

确认指标后，向 `query_metrics` 提交结构化参数。参数名和 JSON 类型须与工具定义一致，未知参数和同一 JSON 对象内的重复字段会被拒绝。每次查询最多 32 个指标、32 个维度、32 个排序字段和 64 个过滤条件。每个条件最多 1000 个过滤值，所有条件合计最多 4096 个值。枚举使用名称，`datasource_id` 和 `limit` 使用整数。度量的聚合参数及固定过滤条件中不能包含聚合函数。例如按月查询指定地区的销售额和客单价，假设上面的订单表另有 `region` 和 `city` 字段。

```json
{
  "datasource_id": 1,
  "metric_keys": ["sales_amount", "average_order_value"],
  "dimensions": ["city"],
  "time_range": {"start": "2026-01-01", "end": "2026-07-01"},
  "time_grain": "MONTH",
  "filters": [{"field": "region", "operator": "EQ", "value": "华东"}],
  "order_by": [{"field": "sales_amount", "direction": "DESC"}],
  "limit": 10
}
```

- `metric_keys` 必填，一次最多 32 个不同指标，所有基础指标必须来自同一张表。返回值已应用倍率，`metricFormats` 按 key 提供已配置的结果类型、单位和币种。派生公式分母为零时返回 `NULL`。暂不支持快照指标、未绑定来源或无法安全展开的表达式。
- `dimensions` 和 `filters` 使用来源表字段，跨表时用 `表名.字段名`。仅接受唯一可用的关联方案，按左连接保留主表行，再应用筛选。分组列以物理列名输出，不能重名。
- 附加过滤与指标固定过滤取交集。`IN` 和 `NOT_IN` 的值为非空数组，`BETWEEN` 使用两个边界值，判空时省略 `value`。其他比较使用单值，具体操作符见工具参数。数值、布尔和文本应使用对应的 JSON 类型，数组中每个值都须匹配字段类型。日期采用 YYYY-MM-DD，日期时间可用 ISO 本地日期时间字符串。未知物理类型仅支持判空。BIT 字段仅在明确为 BIT(1) 时接受布尔值。未标明位数时请重新同步表结构。
- 高精度过滤请直接在 REST 请求体中提交原始 JSON 数字，避免客户端先转成浮点数再发送。服务端按十进制读取，无法恢复发送前已经舍入的数字。小数位数或向右补零的位数最多为 1000。
- `time_range` 包含起始日期，不含结束日期。时间筛选和分桶要求物理列为日期或日期时间类型，不能使用整数时间戳或文本列。时间分桶要求基础指标的时间字段一致，支持 MySQL 和 OceanBase 的日、周、月、季、年，输出 `time_bucket`，周一为一周的开始。
- `order_by` 引用输出列。`limit` 需要同时指定排序，限制的是全部分组的总条数。示例返回销售额最高的 10 个城市与月份组合。

#### 同比和月环比

指定 `comparison` 时必须提供 `time_range`，起止均为月初，结束日不包含在内。所有基础指标必须使用相同时间字段，不能同时传 `time_grain`。`YOY` 将完整自然月区间与上一年同期比较，`MOM` 将单个自然月与上一个自然月比较。

```json
{
  "datasource_id": 1,
  "metric_keys": ["sales_amount"],
  "dimensions": ["city"],
  "time_range": {"start": "2026-03-01", "end": "2026-04-01"},
  "comparison": "MOM",
  "order_by": [{"field": "sales_amount_growth", "direction": "DESC"}]
}
```

示例按城市返回 3 月的 `sales_amount`、2 月的 `sales_amount_previous` 和增长率 `sales_amount_growth`。维度和附加过滤对两期都生效，各期独立计算去重、倍率和派生公式。增长率为本期值除以比较期值再减 1，`0.15` 表示增长 15%。比较期值为零或任一期为 `NULL` 时，增长率为 `NULL`。仅一侧有数据的分组仍会保留，缺失侧按指标自身的聚合语义计算。

回答的数据证据区分已读取、已执行和已复用的口径。Python 分析和导出复用指标快照时，历史详情同样核对来源指标的当前权限和版本。依赖项标明所属根指标，版本对应整个根指标口径。生成执行证据时会重新检查快照归属、来源表列权限和关联规则。检查未通过时仅标记执行未确认。执行记录可通过调用 ID 与 SQL 记录对应。普通用户查看历史详情时还会重验当前权限及口径版本，详见[历史证据权限](permissions.md)。
