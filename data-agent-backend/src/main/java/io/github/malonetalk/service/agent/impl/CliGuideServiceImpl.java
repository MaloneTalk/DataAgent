/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.service.agent.impl;

import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.AgentClient;
import io.github.malonetalk.model.converter.ClientToolPresentationConverter;
import io.github.malonetalk.properties.ClientCompatibilityProperties;
import io.github.malonetalk.service.agent.CliGuideService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CliGuideServiceImpl implements CliGuideService {
    private static final String METRIC_RULES =
"""
- 已知单个 key 时可用 metric_key 精确检索。其他情况用 targets 逐项传完整名称、别名或 key，保留口径限定，排除日期、分组、筛选和否定项。需要同表维度时传 dimension_hints。重读和重查时保留原始输入及顺序。
- 仅在整批 RESOLVED 后查询。核对 items 的名称、说明、valueType、unit 和 currencyCode。如有维度提示，按 sourceTable 取 dimensionsByTable 中的 field。建议项须经用户确认后重新检索。
- PARTIAL 或 NOT_FOUND 时检查 targets 每项的 status 和 suggestions。保留“7日留存率”的“7日”等限定，核对缺项后整批重查。不能只执行已命中部分。仅 AMBIGUOUS 时展示当前组命中词和候选差异，请用户明确选择。
- 在同一会话调用 `%s`，传入当前组的 choiceId 作为 choice_id 和用户选定的 metric_key。
- 当前组没有合适的指标、遇到 CANCEL_REQUIRED 或找不回原始输入时，请用户决定是否取消本轮。用户明确同意后用同一确认工具传当前 choice_id 和 cancel=true，省略 metric_key。cancelled=true 后可重新检索。
- 确认成功后用选定的 metric_key 和原始输入重读。REREAD_REQUIRED 时使用 confirmedMetricKey 和原始输入重读，无需再次询问。
- confirmed=false 或 restartRequired=true 时在同一数据源用原始输入重查，省略 metric_key。NOT_FOUND 时核对名称和数据源。
""";

    private static final String CLI_SKILL_CONTENT =
"""
## 推荐问数流程

1. 获取数据源：

   ~~~bash
   data-agent-cli tools call get_datasources --input '{}'
   ~~~

2. 获取领域：

   ~~~bash
   data-agent-cli tools call get_domains --input '{"datasource_id":1}'
   ~~~

3. 在指定领域按业务词查表，省略检索参数浏览目录。

   ~~~bash
   data-agent-cli tools call get_tables --input '{"datasource_id":1,"domains":["sales"],"hint":"订单 实付","top_k":5}'
   ~~~

4. 指标场景先检索 key 和维度。省略检索参数可查看目录。续查时将 nextCursor 传给 cursor。在相同会话（会话 ID 区分大小写）和数据源下，一次可检索多个独立指标，每个要输出的 key 都须先取得 RESOLVED。口径变化后重新读取。完整自然月区间同比可传 comparison=YOY，单个自然月环比传 MOM，不能同时指定 time_grain。

   ~~~bash
   data-agent-cli tools call get_metric_caliber --input '{"datasource_id":1,"metric_key":"sales_amount"}'
   data-agent-cli tools call query_metrics --input '{"datasource_id":1,"metric_keys":["sales_amount"],"time_range":{"start":"2026-01-01","end":"2026-02-01"}}'
   ~~~

5. 获取主表字段。可用 hint 和 top_k 聚焦相关字段，省略两项查看完整结构。多表场景传 target_tables 查询关联路径：

   ~~~bash
   data-agent-cli tools call get_table_schema --input '{"datasource_id":1,"table_name":"orders","target_tables":["regions"]}'
   ~~~

   仅使用 joinPolicyStatus=ALLOWED 的方案，结合关系备注和指标口径选择；有歧义时先询问用户。
   truncated=true 表示可能省略其他路径，NOT_FOUND_WITHIN_LIMITS 不代表全局不存在关联。

6. 查看选定方案中其他参与表的结构，包括中间表（以下以 customers 为例）：

   ~~~bash
   data-agent-cli tools call get_table_schema --input '{"datasource_id":1,"table_name":"customers"}'
   ~~~

7. 普通查询使用 SELECT，使用完整配对字段，按业务含义选择 INNER/LEFT JOIN。已配置指标使用 query_metrics。
   preview_data 返回有限预览：

   ~~~bash
   data-agent-cli tools call preview_data --input '{"datasource_id":1,"sql":"SELECT ..."}'
   ~~~

8. 检查查询结果的 truncated。为 true 时结果不完整，应调整 SQL 范围或聚合后重新查询。
   预览只展示前 100 行不等于结果被截断；不要把预览行当成完整结果做统计。
   不要伪造数据，不用 SUM(DISTINCT 金额) 掩盖重复计数。

## 参数规则

- 工具参数统一通过 --input 传 JSON。
- 多数据源时必须传 datasource_id；只有一个可选数据源时可以省略。
- 不要伪造 tool name、参数名或字段名。
- preview_data 只允许 SELECT，不支持 INSERT/UPDATE/DELETE 等写操作。
- query_metrics 和 preview_data 展示最多 100 行、16000 字符的预览，只返回有限预览结果。
- truncated=true 的结果不完整，不要根据部分样本推断全量统计或给出完整结论。
- 不同数据源的同名表不能混用。
%s

## 示例：完整一次查询

~~~bash
data-agent-cli auth status

data-agent-cli tools list

data-agent-cli tools call get_domains \\
  --input '{"datasource_id":1}' \\
  --json

data-agent-cli tools call get_tables \\
  --input '{"datasource_id":1,"domains":["sales"]}' \\
  --json

data-agent-cli tools call get_table_schema \\
  --input '{"datasource_id":1,"table_name":"orders"}' \\
  --json

data-agent-cli tools call preview_data \\
  --input '{"datasource_id":1,"sql":"SELECT region, SUM(amount) FROM orders GROUP BY region"}' \\
  --json
~~~
""";

    private static final String DSH_SKILL_CONTENT =
"""
## 推荐问数流程

1. 获取数据源：调用 `dataagent_get_datasources`。
2. 获取领域：调用 `dataagent_get_domains`，参数示例 `{"datasource_id":1}`。
3. 按业务词查表：调用 `dataagent_get_tables`，参数示例 `{"datasource_id":1,"domains":["sales"],"hint":"订单 实付","top_k":5}`。
4. 指标场景先检索指标 key、来源表和维度：调用 `dataagent_get_metric_caliber`，参数示例 `{"datasource_id":1,"targets":["GMV"],"dimension_hints":["城市"]}`。
5. 获取主表字段。可用 hint 和 top_k 聚焦相关字段，省略两项查看完整结构。多表场景传 target_tables 查询关联路径：
   调用 `dataagent_get_table_schema`，参数示例 `{"datasource_id":1,"table_name":"orders","target_tables":["regions"]}`。
   仅使用 joinPolicyStatus=ALLOWED 的方案，结合关系备注和指标口径选择；有歧义时先询问用户。
   truncated=true 表示可能省略其他路径，NOT_FOUND_WITHIN_LIMITS 不代表全局不存在关联。
6. 查看选定方案中其他参与表的结构，包括中间表（以下以 customers 为例）：
   调用 `dataagent_get_table_schema`，参数示例 `{"datasource_id":1,"table_name":"customers"}`。
7. 已配置指标须在同一会话和数据源下取得 RESOLVED，再调用 `dataagent_query_metrics`，参数示例 `{"datasource_id":1,"metric_keys":["sales_amount"]}`。口径变化后重新读取。
   普通 SELECT 使用完整配对字段，按业务含义选择 INNER/LEFT JOIN。调用 `dataagent_preview_data`，参数示例 `{"datasource_id":1,"sql":"SELECT ..."}`。
8. 检查查询结果的 truncated。为 true 时结果不完整，应调整 SQL 范围或聚合后重新查询。
   预览只展示前 100 行不等于结果被截断；不要把预览行当成完整结果做统计。
   不要伪造数据，不用 SUM(DISTINCT 金额) 掩盖重复计数。
9. 未截断结果需要完整数据时，使用相同会话调用 `dataagent_export_result` 导出 CSV 到工作区，再读取本地文件分析；不要把完整 CSV 打印到对话。

## 参数规则

- 工具调用自动沿用当前 DSH 会话，无需传递 session id；参数按各工具 JSON Schema 传入。
- 多数据源时必须传 datasource_id；只有一个可选数据源时可以省略。
- 不要伪造 tool name、参数名或字段名。
- `dataagent_preview_data` 只允许 SELECT，不支持 INSERT/UPDATE/DELETE 等写操作。
- `dataagent_query_metrics` 和 `dataagent_preview_data` 展示最多 100 行、16000 字符的预览，只返回有限预览结果。
- truncated=true 的结果不完整，不要根据部分样本推断全量统计或给出完整结论。
- 不同数据源的同名表不能混用。
%s
""";

    private final ClientCompatibilityProperties compatibilityProperties;

    @Override
    public String skill(AgentClient client) {
        var tool =
                ClientToolPresentationConverter.toolClientName(
                        client, ToolCallConstants.CONFIRM_METRIC_CHOICE);
        var guide = client == AgentClient.DSH ? DSH_SKILL_CONTENT : CLI_SKILL_CONTENT;
        return guide.formatted(METRIC_RULES.formatted(tool).stripTrailing());
    }

    @Override
    public String minVersion(AgentClient client) {
        return client == AgentClient.DSH
                ? compatibilityProperties.getMinDshVersion()
                : compatibilityProperties.getMinCliVersion();
    }

    @Override
    public List<String> features() {
        return List.of("resultExport", "semanticMaintenance");
    }
}
