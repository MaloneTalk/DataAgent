---
name: data-query
description: 查询业务数据时核对指标口径、选择多表关联方案，复用查询结果进行分析、绘图、报告或导出。
---

# 业务数据查询与分析

## 确认范围和口径

1. 数据源未确定时用 `get_datasources` 查看可选范围。存在多个数据源时，按来源分别传 `datasource_id`，同一条 SQL 只使用一个数据源。
2. 按需用 `get_domains` 和 `get_tables` 查找相关表，核对每行代表的业务对象。`get_tables` 可用 `hint` 和 `top_k` 按业务词检索，结合 `matchedColumns` 和数据粒度核对表。`get_table_schema` 可用 `hint` 和 `top_k` 筛选字段，不传检索词和目标表时读取完整字段、业务键和可见出向关系。日期、星期、节假日、调休和日期差优先用 `get_date_info` 确认。
3. 先辨认用户真正要查的指标，保留“实付”“净额”等口径限定，区分时间、分组、筛选条件和明确排除的指标。例如“按城市看卖了多少钱、下了多少单”要找销售额和订单数，城市是分组维度。
4. 用 `get_metric_caliber` 检索。已知标识时用 `metric_key` 精确查询。否则优先用 `targets` 逐项传完整名称或别名，保留业务限定，只传最终目标。例如“不看退款额，只看净销售额和订单数，按城市分组”传 `{"targets":["净销售额","订单数"],"dimension_hints":["城市"]}`。单个目标也放入 `targets`，不要传问题原句。区分查询日期和指标限定，例如“上月的7日留存率”提取“7日留存率”。重读保留原始输入（原顺序的 `targets`）。浏览目录时省略检索参数，有下一页时传 `nextCursor` 作为 `cursor`。
   - `PARTIAL` 表示有目标未完整匹配。查看 `targets` 各项的 `status` 和 `suggestions`。即使其他目标已匹配或有歧义，本批也不会进入确认流程或取得执行口径。保留全部目标，核对缺项后整批重查。用户明确接受替代口径后才能替换对应目标。
   - 仅在整批 `RESOLVED` 后逐项核对名称、说明、`valueType`、`unit` 和 `currencyCode`（如有），例如不能用毛利金额回答毛利率。
   - 核对 `RESOLVED` 时要看名称括号内的限定。`NOT_FOUND` 且未要求重查时可换同口径的名称或别名，保留其他目标整批重查。
   - `AMBIGUOUS` 表示完整匹配到多个可读口径，须请用户明确选择。用 `ask_user` 展示当前命中词、候选编号、key、简短说明、已配置的结果类型、单位和币种、来源表和可见时间列。数字表示编号，数字 key 请用户写成 `key=数字`，若有歧义请用展示编号。按用户选定的 `metric_key` 和原始输入重读，逐组确认。
   - `REREAD_REQUIRED` 时用 `confirmedMetricKey` 作为 `metric_key`，带原始输入重读，无需重复询问。
   - `restartRequired=true` 时在原会话和数据源仅用原始输入重查，省略 `metric_key`。
   - 用户可在任一组回复“取消本轮”放弃整轮澄清。当前组没有合适的指标、遇到 `CANCEL_REQUIRED` 或无法找回原始输入时，用 `ask_user` 询问是否取消。仅在用户明确取消并生效后开始新一轮。

## 执行已定义指标

在同一会话和数据源下确认 `RESOLVED` 的指标覆盖全部目标，再用 `query_metrics` 传入用户需要的 `metric_keys`。版本变化时重新读取口径。完整自然月区间同比用 `comparison=YOY`，单个自然月环比用 `comparison=MOM`，均要求相同时间字段，不能同时分桶。`_previous` 是比较期值，`_growth` 是增长率比值。仅传 `dimension_hints` 才返回匹配的可见同表维度。分组时按 `sourceTable` 查找 `dimensionsByTable`，将目标字段的 `field` 传入 `dimensions`。其他分组和过滤字段用 `get_table_schema` 核实，跨表字段写成 `表名.字段名`。时间范围 `time_range` 含起始日期、不含结束日期。同一来源的指标可以一起查询。结果已应用倍率，不重复换算，不把 NULL 当作零。口径无法执行时说明原因，不用手写 SQL 替代。

## 编写普通只读 SELECT

- 按指标口径和数据粒度选主表，用 `get_table_schema` 核实字段。多表查询以主表为 `table_name`，用 `target_tables` 获取候选关联方案。
- 只选 `joinPolicyStatus=ALLOWED` 且业务含义匹配的方案。结合表描述和关系备注判断，仍有歧义就用 `ask_user` 澄清。找不到路径或路径搜索被截断时，不猜测未声明的关联。
- 逐表核对字段，包括中间表。按方案顺序使用全部配对键，根据是否保留未匹配的主表记录选择 LEFT 或 INNER JOIN。一对多、多对多或基数未知时先检查重复计数风险，不能用 `SUM(DISTINCT 金额)` 去重。

## 核实结果并交付

普通 SELECT 用 `preview_data` 执行。结果为空时检查筛选条件。预览省略行或缩短单元格不代表快照截断。若查询返回 `truncated=true`，先聚合或缩小范围再查。即使未截断，结果也只覆盖 SQL 指定的范围。

- **统计分析**优先在 SQL 中聚合，或用 `execute_python` 处理完整快照。读取 `data` 和 `columns`，把计算行赋给 `result`，后续改用返回的新 Result ID。小结果完整告知用户，大结果提供工具返回的下载链接。
- **绘图**前完成聚合和排序，再将真实字段映射到 `generate_chart`。只改展示方式时复用原数据的 `result_id`。图表或报告表格超限时先聚合或筛选，并明确说明范围。
- **报告**用 `generate_report` 保存。正文用 `{{chart:图表Result ID}}` 引用图表，用 `{{result:Result ID}}` 引用查询或计算表格。
- **下载**已有结果的 CSV 时调用 `export_table(result_id, title)`，继续分析仍用原 ID。计算时需要指定文件格式可传 `execute_python` 的 `output_format`。
