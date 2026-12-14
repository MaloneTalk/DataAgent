# 交互图表

聊天中的 `generate_chart` 工具可以将本会话 `preview_data` 或 `execute_python` 的真实结果绘制成图表。聊天与报告统一使用 ECharts 6.1.0，支持柱状图、折线图、饼图、散点图，以及双轴组合图、堆叠柱状图、横向柱状图、热力图和瀑布图。

## 使用方式

先接入并激活数据源、同步表或普通视图，再用自然语言说明统计口径和图表类型，例如：

- “统计上个月各区域销售额，用柱状图展示。”
- “按月汇总今年销售额和退款额，画成折线图。”
- “把刚才的区域销售额改成饼图。”
- “按月展示销售额柱形和转化率折线，转化率使用右轴。”
- “把已计算的 cohort 留存率画成热力图，缺失月份留空。”
- “按期初、新增、流失、期末的顺序画瀑布图。”

Agent 先在 SQL 中完成聚合、筛选与排序，再使用返回的 `Result ID` 指定字段绘图。修改图表类型时可以复用本会话的同一份结果；修改统计口径或获取最新数据时应重新执行 SQL。绘图读取已保存的查询快照，不会重新查询数据库。

普通用户需要 `analysis:chat:use`、`data:schema:read`、`analysis:sql:execute` 及目标表或视图的访问权限；当前没有单独的图表权限点。绘图前会重新检查数据源范围、SQL 权限和表列权限。详见 [权限说明](permissions.md)。

## 工具参数

以下是 Agent 调用 `generate_chart` 的参数示例；`result_id` 必须替换为本会话 `preview_data` 或 `execute_python` 返回的值，字段名必须与结果列名或别名完全一致：

```json
{
  "result_id": "<preview_data 返回的 Result ID>",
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
| `chart_type` | 是 | `bar`、`line`、`pie`、`scatter`、`combo`、`stacked_bar`、`horizontal_bar`、`heatmap` 或 `waterfall` |
| `title` | 是 | 图表标题 |
| `x_field` | 是 | 分类字段；散点图中为数值横轴 |
| `y_fields` | 是 | 非空且不重复的数值字段列表 |
| `series_field` | 否 | 分组字段；省略或空字符串表示不分组 |
| `options` | 否 | 下表列出的图表选项；内部字段使用 camelCase，省略时采用各自默认行为 |

顶层字段沿用 `result_id`、`chart_type`、`x_field` 等 snake_case；`options` 内使用 `lineFields`、`heatmapYField` 等 camelCase。工具只接受结果引用、字段映射和这些明确选项，不接受模型手写的数据、JavaScript 代码或任意 ECharts 配置。

| `options` 字段 | 适用范围与含义 |
| --- | --- |
| `lineFields` | `combo` 必填；`y_fields` 的非空真子集。所选指标绘制折线并使用右轴，其余指标绘制柱形并使用左轴 |
| `heatmapYField` | `heatmap` 必填；第二个类别字段，横向类别仍由 `x_field` 指定；`y_fields` 只放一个数值指标 |
| `totalField` | `waterfall` 可选；布尔或数值 `0` / `1` 列，不能与 `x_field` 或 `y_fields` 重叠。`true` / `1` 表示该行数值是绝对累计值，`false` / `0` 表示增减量；省略时所有行都是从 0 开始累计的增减量 |
| `referenceLines` | 可选参考线数组，最多 10 项；每项为 `{field, type, value?, label?}`。`field` 指向 `y_fields` 中的指标，`type` 为 `constant`、`average`、`min`、`max`；`constant` 必须提供数值 `value`，其他类型禁止传 `value`，`label` 可选。饼图和热力图不支持，瀑布图仅支持表示累计值的 `constant` |
| `dataZoom` | 布尔值，默认 `false`；启用数据缩放，饼图不支持 |

`average`、`min`、`max` 按单条绘制系列的数据计算；有分组时分别作用于各组，不按堆叠后的总高度统计。组合图参考线随对应指标使用左轴或右轴。若需要堆叠总计的均值、留存率、相关系数等业务结果，应先在 SQL 或 Python 中计算。

## 扩展图表示例

以下均为 `generate_chart` 参数。将 `result_id` 替换为本会话已有且未截断的查询或 Python 结果引用；示例只映射已存在的列，不把数据行作为工具参数传入。

### 双轴组合图：`combo`

输入列：`month` 为月份，`revenue` 为销售额，`conversion_rate` 为已计算的转化率。两类指标单位不同，销售额用左轴柱形，转化率用右轴折线；`lineFields` 必须至少选一个指标，也必须至少留下一个柱形指标。可选 `series_field` 继续按分组拆分系列，分组数乘以指标数不能超过 20。

```json
{
  "result_id": "<Result ID>",
  "chart_type": "combo",
  "title": "月度销售额与转化率",
  "x_field": "month",
  "y_fields": ["revenue", "conversion_rate"],
  "options": {
    "lineFields": ["conversion_rate"],
    "referenceLines": [{"field": "conversion_rate", "type": "constant", "value": 0.2, "label": "目标转化率"}],
    "dataZoom": true
  }
}
```

### 堆叠柱状图：`stacked_bar`

输入列：`month` 为月份，`online_sales`、`store_sales` 为可相加、单位一致的线上与门店销售额。所有绘制系列使用同一个 stack。下例参考线是线上销售额这条系列的均值，不是线上加门店的合计均值。

```json
{
  "result_id": "<Result ID>",
  "chart_type": "stacked_bar",
  "title": "月度渠道销售构成",
  "x_field": "month",
  "y_fields": ["online_sales", "store_sales"],
  "options": {"referenceLines": [{"field": "online_sales", "type": "average", "label": "线上均值"}]}
}
```

### 横向柱状图：`horizontal_bar`

输入列：`product` 为商品类别，`sales` 为销售额。字段含义与普通柱状图相同；渲染时类别轴移到纵轴、数值轴移到横轴，`x_field` 仍填写类别列。需要排名时先在 SQL 或 Python 中排好顺序。

```json
{
  "result_id": "<Result ID>",
  "chart_type": "horizontal_bar",
  "title": "商品销售额排名",
  "x_field": "product",
  "y_fields": ["sales"],
  "options": {"dataZoom": true}
}
```

### 热力图：`heatmap`

输入列：`cohort` 为用户批次，`month_index` 为观察月份类别，`retention_rate` 为已计算的留存率。`heatmapYField` 表示第二类别轴，不替代 `y_fields` 的数值指标；热力图禁止 `series_field`。同一对类别坐标只能有一行，按最终展示字符串判断重复；例如数值 `1` 与字符串 `"1"` 不能作为不同类别重复占据同一位置。热力图只绘制一条系列，第二维超过 20 个类别不会触发 20 系列限制；总行数和字节限制仍生效。缺失组合和 NULL 数值留空，不自动补 0。留存率或相关系数必须先由 SQL / Python 计算，图表工具只负责展示。

```json
{
  "result_id": "<Result ID>",
  "chart_type": "heatmap",
  "title": "各批次用户留存率",
  "x_field": "cohort",
  "y_fields": ["retention_rate"],
  "options": {"heatmapYField": "month_index", "dataZoom": true}
}
```

### 瀑布图：`waterfall`

输入列：`step` 为步骤名称，`amount` 为唯一数值指标，`is_total` 标记该行是绝对累计值还是增减量。瀑布图只接受一个 `y_fields` 指标，不允许 `series_field` 分组。例如下面的四行应事先按展示顺序存入结果：

| `step` | `amount` | `is_total` | 含义 |
| --- | --- | --- | --- |
| 期初 | 100 | true | 累计值从 100 开始 |
| 新增 | 30 | false | 在前值上增加 30 |
| 退款 | -10 | false | 在前值上减少 10 |
| 期末 | 120 | true | 绝对累计值为 120，不再额外加 120 |

```json
{
  "result_id": "<Result ID>",
  "chart_type": "waterfall",
  "title": "本期金额变动",
  "x_field": "step",
  "y_fields": ["amount"],
  "options": {
    "totalField": "is_total",
    "referenceLines": [{"field": "amount", "type": "constant", "value": 120, "label": "目标累计值"}]
  }
}
```

瀑布图严格沿用结果行顺序，不自动排序，也不自动追加期初或总计行。省略 `totalField` 时每一行都作为增减量，从 0 累计。工具只计算柱形绘制所需的偏移；增减项的业务口径、归因与总计应由 SQL / Python 或已确认的数据定义提供。

ECharts 的绘制方法可参考官方[堆叠柱状图](https://echarts.apache.org/handbook/en/how-to/chart-types/bar/stacked-bar/)与[瀑布图](https://echarts.apache.org/handbook/en/how-to/chart-types/bar/waterfall/)说明；调用本工具时使用上述字段映射和 `options`。

## 图表与数据限制

| 类型 | 数据要求 |
| --- | --- |
| 柱状图 / 折线图 / 堆叠柱状图 / 横向柱状图 | 可使用多个指标和可选分组；同一个类别值与分组值的组合只能有一行。指标允许部分值为 NULL，但每个指标至少有一个有效数值 |
| 组合图 | `lineFields` 是 `y_fields` 的非空真子集；折线使用右轴，其他指标使用左轴柱形。允许分组，同类别与分组组合不能重复，分组数乘指标数最多 20 |
| 饼图 | 只允许一个指标、不允许分组；指标必须为非负数且至少一个值大于 0，不能有 NULL；分类值不能重复 |
| 散点图 | 横轴和各指标必须为有限数值，不能有 NULL；允许重复坐标 |
| 热力图 | 两个非 NULL 类别字段和一个数值指标，不支持分组；按最终展示字符串拒绝重复坐标，缺失或 NULL 值留空，不补 0 |
| 瀑布图 | 一个数值指标且不分组，沿结果行顺序计算绘图偏移；`totalField` 的 true / 1 为绝对累计值，false / 0 为增减量；只支持常量累计值参考线 |

所有类型都要求 `x_field` 非 NULL；启用分组时分组字段也不能为 NULL。支持分组的图表按分组数量乘以指标数量计算，最多 20 条系列；无分组时按一个分组计算。热力图的两维类别属于同一条系列，不以第二维类别数量计算系列数。

绘图结果必须非空且未截断，最多 2000 行。更大的结果先在 SQL 或 Python 中按业务维度聚合、筛选，再绘图；完整明细可用 `export_table` 从已有结果导出。不要只截取部分记录来绘制声称覆盖全量数据的图表。

`preview_data` 保存受行数和文件大小限制的查询结果，返回 `result_id`、摘要及最多 100 行、16000 字符的预览。预览省略不代表快照被截断；以 `truncated` 为准。只有未截断快照才能作为 Python、图表、报告和导出的完整输入。

会话历史保存预览和结果引用，完整数据留在快照文件中。Python 结果在不超过 100 行且完整文本不超过 16000 字符时全部展示；否则导出完整文件，只返回摘要和下载链接。

快照按会话保存，不写数据库，也不自动过期或定时清理。读取时同时检查会话、用户及当前数据权限，其他会话的 Result ID 不可用。目录结构为：

```text
analysis-results.directory/
└── sessions/{sessionKey}/            # sessionId 的 SHA-256 摘要
    ├── results/{resultId}/
    │   ├── metadata.json            # 归属与来源
    │   ├── rows.jsonl               # 结果行
    │   └── 附件文件                  # CSV / XLSX / JSON
    └── charts/{chartId}.json        # 图表规格与源 Result ID
```

配置项如下：

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `analysis-results.directory` | `.local/analysis-results` | 快照元信息、行数据与结果附件的托管目录 |
| `analysis-results.max-rows` | `10000` | 查询、Python 快照及表格导出的行数上限，最大可设 `50000` |
| `analysis-results.max-bytes` | `67108864` | 结果文件大小限制，默认 64 MiB |
| `analysis-results.python-command` | `python3` | 本机 Python 可执行命令 |
| `analysis-results.export-chunk-rows` | `100` | 外部 PAT 流式 SQL 导出每批行数 |
| `analysis-results.export-max-rows` | `1000000` | 外部 PAT 流式 SQL 导出总行数上限 |
| `analysis-results.export-max-bytes` | `536870912` | 外部 PAT 流式 SQL 导出 NDJSON 总字节数上限，默认 512 MiB |
| `analysis-results.export-timeout-seconds` | `300` | 外部 PAT 流式 SQL 导出查询超时时间 |

部署和备份需保留完整结果目录，多实例必须共享访问。缺少元信息或行数据文件时需重新查询；读取结果引用不会自动重跑 SQL。

图表描述只保存源 Result ID、规格和归属。展示时重新授权并从源快照提取绘图字段，响应最多 2000 行、256 KiB。

## Python 与报告复用

`execute_python(result_id, code)` 将本会话未截断的快照完整注入为 `data`、`columns`。例如 `result = [{"total": sum(row["sales"] for row in data)}]` 会统计所有已保存行，无需重新查询或手工复制数据。输出 `result` 必须是字段一致、值为 JSON 标量的字典行列表，数值必须有限。结果保存为新的 Result ID，可继续计算、绘图、导出或用于报告。

分析结果必须赋给 `result`，不要通过 `print` 或 stdout 返回，也不要打印输入或数据行。stdout / stderr 只留在临时执行目录，不返回工具结果或会话；失败仅返回受限的异常类型、代码位置和固定校验提示。

小数输入使用 Python `Decimal`，结果 JSON、CSV 和 Java 读回保留小数精度。回归、相关性等需要浮点近似的计算须显式转换，例如 `df[fields].astype(float)`；Decimal 运算的舍入策略由计算代码设置。Excel 对超出安全精度的小数使用文本单元格，避免导出时静默改变数值。

可选 `output_format` 为 `csv`、`xlsx` 或 `json`，附件保存在对应结果目录。下载地址形如 `/api/results/{resultId}/download?format=csv&sessionId={encodedSessionId}`，必须携带当前会话 ID。导出需要 `asset:export:create`，下载需要 `asset:export:download`，并重新检查归属与数据权限。未指定 `format` 时选择最初生成的格式。

超过展示范围时自动导出同样需要 `asset:export:create`，不会因为自动触发而跳过权限。缺少权限时返回错误，不创建越权附件，也不退回部分行；可将计算结果聚合到完整展示范围内，或取得导出权限后重试。

下载已有结果可直接调用 `export_table(result_id, title)`，不必运行 Python。输入必须来自本会话且未截断，行数不能超过 `analysis-results.max-rows`。生成的 CSV 作为该 Result ID 的附件保存，不重新查询数据库：

```json
{
  "result_id": "<preview_data 或 execute_python 返回的 Result ID>",
  "title": "各区域销售额"
}
```

典型流程是 `preview_data` → `execute_python(result_id, code)` → 使用新 Result ID 绘图或写报告；若只需 CSV，则直接 `preview_data` → `export_table(result_id, title)`。Python 的 `output_format` 用于同时导出本次计算结果。Python 与导出工具都只用于内置聊天，不对 REST / CLI 暴露。

在「表格导出 → 结果文件」按会话查看和下载附件。删除某个 CSV / XLSX / JSON 附件会保留快照数据，仍可继续分析。附件列表来自文件系统，先按权限筛选再分页。

`generate_chart` 返回独立于源快照的图表 Result ID。报告正文用 `{{chart:图表Result ID}}` 插入已有图表，`{{result:SQL或Python的Result ID}}` 插入最多 200 行的结果表；更大明细先聚合或导出文件。服务端重新授权并展开引用，不接受模型手写的 ECharts 配置。报告生成后作为独立成品保存在 `report.content`，包含当时已渲染的图表与表格，与源快照文件独立保存。每份引用保留数据源、原始及实际执行 SQL（含筛选条件）、查询时间、截断状态，Python 结果另保留上游引用与计算代码；报告来源附录沿引用收录全部上游步骤。查询时间表示快照获取时间，不代表源表的最新更新时间；更新数据需重新执行 SQL。

服务端校验数据引用、权限、执行状态和结果结构；Python 公式与报告文字结论仍需按业务口径审阅，保留的代码用于追溯计算过程。

Excel 将超过 15 位的整数和公式样式字符串作为文本写入；CSV 保留原始文本表示。下载卡片读取服务端的 `toolResult.downloadUrl`，不把 Python 结果文本中的普通 URL 当作导出文件。Python 执行权限只应授予可信用户：子进程使用后端的系统账号，`-I` 不提供文件系统沙箱。

## 流式传输与历史

成功绘图沿用 `tool_result` 事件，没有独立的 `chart` SSE 事件。会话持久化的 `metadata.chart` 只保存 `resultId`、`sourceResultId`、`storedExternally`，不保存 `rows`。服务端向前端发送 SSE 或读取会话历史时，重新检查当前用户与数据源权限，再从源快照临时补齐 `toolResult.chart` 的 `spec` 和投影 `rows`。这些行只用于本次前端展示响应，不写回会话历史，也不作为模型上下文保存。`spec` 包含 `chartType`、`title`、`xField`、`yFields`、`seriesField` 和可选的 `options`；其中字段均使用 camelCase。

历史回放根据图表引用重新授权并读取源快照，源数据缺失或无权访问时显示不可用说明。图表展示在聊天消息中，没有独立的图表资产页，也不通过 `/agent/**` REST 暴露，外部接入见[外部 Agent 接入](external-agent.md)。

## 常见问题

| 现象 | 处理方式 |
| --- | --- |
| 找不到或不可用的 Result ID | 确认引用来自当前会话且托管文件仍可访问；缺失或超限时重新查询 |
| 结果被截断 | 按业务范围筛选或在 SQL 中聚合后重新调用 `preview_data`，确认快照未截断后再绘图；只省略预览行无需重新查询 |
| 维度重复 | 普通分类图按 `x_field` 和可选的 `series_field` 聚合；热力图按 `x_field` 与 `options.heatmapYField` 的双轴坐标聚合，并检查展示字符串是否重合 |
| 指标不是数值 | 先在 SQL 中转换为数值；金额和百分号等展示文本不适合作为指标列 |
| 系列超过 20 条 | 减少指标或分组数量 |
| 改图时权限被拒绝 | 检查当前数据源状态、SQL 权限和表列授权；历史快照不会绕过当前权限 |

实现入口：后端工具委托 `ChartService`，实现位于 `ChartServiceImpl`；前端 `ChatChart.vue` 调用 `utils/chartOption.ts`，具体图表构建函数位于 `utils/chart/`。
