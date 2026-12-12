# 交互图表

聊天中的 `generate_chart` 工具可以将本会话 `execute_sql` 或 `execute_python` 的真实结果绘制成图表。前端使用 ECharts 展示，支持柱状图、折线图、饼图和散点图。

## 使用方式

先接入并激活数据源、同步表或普通视图，再用自然语言说明统计口径和图表类型，例如：

- “统计上个月各区域销售额，用柱状图展示。”
- “按月汇总今年销售额和退款额，画成折线图。”
- “把刚才的区域销售额改成饼图。”

Agent 先在 SQL 中完成聚合、筛选与排序，再使用返回的 `Result ID` 指定字段绘图。修改图表类型时可以复用本会话的同一份结果；修改统计口径或获取最新数据时应重新执行 SQL。绘图读取已保存的查询快照，不会重新查询数据库。

普通用户需要 `analysis:chat:use`、`data:schema:read`、`analysis:sql:execute` 及目标表或视图的访问权限；当前没有单独的图表权限点。绘图前会重新检查数据源范围、SQL 权限和表列权限。详见 [权限说明](permissions.md)。

## 工具参数

以下是 Agent 调用 `generate_chart` 的参数示例；`result_id` 必须替换为本会话 `execute_sql` 或 `execute_python` 返回的值，字段名必须与结果列名或别名完全一致：

```json
{
  "result_id": "<execute_sql 返回的 Result ID>",
  "chart_type": "bar",
  "title": "各区域销售额",
  "x_field": "region",
  "y_fields": ["sales"],
  "series_field": ""
}
```

| 参数 | 必填 | 说明 |
| --- | --- | --- |
| `result_id` | 是 | 本会话内的 SQL 或 Python 结果引用，不能引用其他会话的结果 |
| `chart_type` | 是 | `bar`、`line`、`pie` 或 `scatter` |
| `title` | 是 | 图表标题 |
| `x_field` | 是 | 分类字段；散点图中为数值横轴 |
| `y_fields` | 是 | 非空且不重复的数值字段列表 |
| `series_field` | 否 | 分组字段；省略或空字符串表示不分组 |

工具只接受结果引用和字段映射，不接受模型手写的数据、JavaScript 代码或任意 ECharts 配置。

## 图表与数据限制

| 类型 | 数据要求 |
| --- | --- |
| 柱状图 / 折线图 | 可使用多个指标和可选分组；同一个横轴值与分组值的组合只能有一行。指标允许部分值为 NULL，但每个指标至少有一个有效数值 |
| 饼图 | 只允许一个指标、不允许分组；指标必须为非负数且至少一个值大于 0，不能有 NULL；分类值不能重复 |
| 散点图 | 横轴和各指标必须为有限数值，不能有 NULL；允许重复坐标 |

所有类型都要求横轴字段非 NULL；启用分组时分组字段也不能为 NULL。分组数量乘以指标数量最多为 20 条系列；无分组时按一个分组计算。

绘图结果必须非空且未截断，最多 2000 行。更大的结果先在 SQL 或 Python 中按业务维度聚合、筛选，再绘图；完整明细通过文件导出。不要只截取部分记录来绘制声称覆盖全量数据的图表。

`execute_sql` 执行一次查询并保存完整结果，返回给模型的只是最多 50 行、16000 字符的预览，以及列类型、空值数和数值范围等基础统计。统计仅覆盖已保存的行；未截断时总行数准确，触及快照上限时总行数未知。预览省略后续行不代表快照被截断，Python 会读取完整快照。

新快照使用本地 JSONL 文件和 `result_snapshot` 元数据表，工具 metadata 不再保存完整行数据。默认目录为 `.local/analysis-results`，默认 TTL 为 24 小时。配置项如下：

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `analysis-results.directory` | `.local/analysis-results` | 托管快照与导出文件目录 |
| `analysis-results.max-rows` | `10000` | SQL 和 Python 的结果行数上限，最多可设为 `50000` |
| `analysis-results.max-bytes` | `67108864` | 结果文件大小限制，默认 64 MiB |
| `analysis-results.ttl-hours` | `24` | 快照及导出文件的保留时间 |
| `analysis-results.python-command` | `python3` | 本机 Python 可执行命令 |

启动前执行 `sql/migration.sql`。容器部署需持久化托管目录；多实例部署必须让各实例访问同一目录。过期或文件丢失后需重新查询，旧引用不会自动重跑 SQL。历史消息中已有的内联快照仍可读取。

外置派生结果继承来源的到期时间，计算不会延长原数据的保留期。图表只携带实际使用的字段，绘图数据同时受 2000 行和 256 KiB 限制，避免大明细再次进入会话。

## Python 与报告复用

`execute_python` 必须传单个 `result_id` 和 `code`，服务端将对应快照完整注入为 `data`、`columns`。例如 `result = [{"total": sum(row["sales"] for row in data)}]`。禁止在代码中重抄查询数据；返回的 `result` 必须是字段一致、值为 JSON 标量的字典行列表，非有限数值会报错。计算结果保存为新的 Result ID，只向模型返回精简预览；新 ID 可继续计算、绘图或用于报告。截断的快照不能进入这些步骤。

小数输入使用 Python `Decimal`，结果 JSON、CSV 和 Java 读回保留小数精度。回归、相关性等需要浮点近似的计算须显式转换，例如 `df[fields].astype(float)`；Decimal 运算的舍入策略由计算代码设置。Excel 对超出安全精度的小数使用文本单元格，避免导出时静默改变数值。

可选 `output_format` 为 `csv`、`xlsx` 或 `json`，服务端直接从经过验证的 `result` 生成文件，返回 `/api/results/{resultId}/download`。导出需要 `asset:export:create`，下载需要 `asset:export:download`，同时检查归属和当前数据权限。文件存放在托管目录，前端可下载到用户电脑，不随 Python 临时工作目录删除。原有 `export_table` 仍是独立的 10000 行 CSV 导出，不改变其 SQL 查询和数据库存储方式。

`generate_chart` 返回图表自己的 Result ID。报告正文用 `{{chart:图表Result ID}}` 插入已有图表，`{{result:SQL或Python的Result ID}}` 插入最多 200 行的结果表；更大明细先聚合或导出文件。服务端重新授权并展开引用，不接受模型手写的 ECharts 配置。每份引用保留数据源、原始及实际执行 SQL（含筛选条件）、查询时间、截断状态，Python 结果另保留上游引用与计算代码；报告来源附录沿引用收录全部上游步骤。查询时间表示快照获取时间，不代表源表的最新更新时间；更新数据需重新执行 SQL。

服务端校验数据引用、权限、执行状态和结果结构；Python 公式与报告文字结论仍需按业务口径审阅，保留的代码用于追溯计算过程。

Excel 将超过 15 位的整数和公式样式字符串作为文本写入；CSV 保留原始文本表示。下载卡片读取服务端的 `toolResult.downloadUrl`，不把 Python 预览中的普通 URL 当作导出文件。Python 执行权限只应授予可信用户：子进程使用后端的系统账号，`-I` 不提供文件系统沙箱。

## 流式传输与历史

成功绘图沿用 `tool_result` 事件：`toolResult.name` 为 `generate_chart`，`toolResult.chart` 包含 `resultId`、`sourceResultId`、`spec` 和 `rows`，没有独立的 `chart` SSE 事件。`spec` 使用 `chartType`、`title`、`xField`、`yFields`、`seriesField` 等驼峰字段名。

图表随工具结果保存到会话，历史回放会重新渲染。图表展示在聊天消息中，当前没有独立的图表资产页，也未通过 `/agent/**` REST 接口暴露 `generate_chart`。外部接入能力见 [外部 Agent 接入](external-agent.md)。

## 常见问题

| 现象 | 处理方式 |
| --- | --- |
| 找不到或已过期的 Result ID | 确认引用来自当前会话且托管文件仍可访问；过期、缺失或超限时重新查询 |
| 结果被截断 | 缩小范围或在 SQL 中聚合后重新绘图 |
| 维度重复 | 在 SQL 中按 `x_field` 和可选的 `series_field` 聚合 |
| 指标不是数值 | 先在 SQL 中转换为数值；金额和百分号等展示文本不适合作为指标列 |
| 系列超过 20 条 | 减少指标或分组数量 |
| 改图时权限被拒绝 | 检查当前数据源状态、SQL 权限和表列授权；历史快照不会绕过当前权限 |

实现入口：后端 `GenerateChartTool`、`ChartService`、`ChartConverter`；前端 `ChatChart.vue` 与 `utils/chartOption.ts`。
