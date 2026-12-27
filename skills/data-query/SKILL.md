---
name: data-query
description: 查询业务数据时核对指标口径、选择多表关联方案，复用查询结果进行分析、绘图、报告或导出。
---

# 业务数据查询与分析

## 确认范围和口径

1. 数据源未确定时用 `get_datasources` 查看可选范围。存在多个数据源时，按来源分别传 `datasource_id`，同一条 SQL 只使用一个数据源。
2. 按需用 `get_domains` 和 `get_tables` 查找相关表，核对每行代表的业务对象。日期、星期、节假日、调休和日期差优先用 `get_date_info` 确认。
3. 先辨认用户真正要查的指标，保留“实付”“净额”等口径限定，区分时间、分组、筛选条件和明确排除的指标。例如“按城市看卖了多少钱、下了多少单”要找销售额和订单数，城市是分组维度。
4. 用 `get_metric_caliber` 检索。已知 `metric_key` 时精确查询，否则用 `hint` 传目标名称或别名。工具按词匹配，只有提到的指标都要查时才传原句。结合上下文处理否定、排除和纠正。例如“不看退款额，只看净销售额”传 `净销售额`，而“不含税销售额”保留完整名称。重读或重查时，从调用历史找回触发本轮澄清时实际传入的 `hint`。浏览目录时省略两项，有下一页时传 `nextCursor` 作为 `cursor`，省略 `page`。
   - `RESOLVED` 可能只命中部分目标。按原问题逐项核对名称、命中词 `matchedTerm`、命中来源 `matchedBy`、说明、`valueType`、`unit` 和 `currencyCode`（如有），例如不能用毛利金额回答毛利率。只对遗漏或口径不符的目标用完整名称或别名补查。若 `matchedTerm` 只命中部分名称，核实说明能否证明其余限定。例如补查“净销售额”只命中“销售额”，即使单位相同也不能直接采用。仍不明确时用 `ask_user` 澄清。
   - 核对 `RESOLVED` 时要看名称括号内的限定，剔除用户明确排除的指标。若有 `suggestions`，核对其中更完整的名称。`NOT_FOUND` 且未要求重查时可换名称或别名补查。两种结果中的建议都须经用户确认后按 `metric_key` 重新检索，不能直接执行。
   - `AMBIGUOUS` 时用 `ask_user` 展示当前命中词、候选编号、key、简短说明、已配置的结果类型、单位和币种、来源表和可见时间列。数字表示编号，数字 key 请用户写成 `key=数字`，若有歧义请用展示编号。按用户选定的 `metric_key` 和原始 `hint` 重读，逐组确认。
   - `REREAD_REQUIRED` 时用 `confirmedMetricKey` 作为 `metric_key`，带原始 `hint` 重读，无需重复询问。
   - `restartRequired=true` 时在原会话和数据源仅用原始 `hint` 重查，省略 `metric_key`。
   - 用户可在任一组回复“取消本轮”放弃整轮澄清。当前组没有合适的指标、遇到 `CANCEL_REQUIRED` 或无法找回原始 `hint` 时，用 `ask_user` 询问是否取消。仅在用户明确取消并生效后开始新一轮。

## 执行已定义指标

在同一会话和数据源下确认 `RESOLVED` 的指标覆盖全部目标，再用 `query_metrics` 传入用户需要的 `metric_keys`。版本变化时重新读取口径。完整自然月区间同比用 `comparison=YOY`，单个自然月环比用 `comparison=MOM`，均要求相同时间字段，不能同时分桶。`_previous` 是比较期值，`_growth` 是增长率比值。同表分组按 `sourceTable` 查找 `dimensionsByTable`，将目标字段的 `field` 传入 `dimensions`。其他分组和过滤字段用 `get_table_schema` 核实，跨表字段写成 `表名.字段名`。时间范围 `time_range` 含起始日期、不含结束日期。同一来源的指标可以一起查询。结果已应用倍率，不重复换算，不把 NULL 当作零。口径无法执行时说明原因，不用手写 SQL 替代。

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
