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
package io.github.malonetalk.model.converter;

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_DISPLAY_LIMIT;

import io.github.malonetalk.enums.MetricCalculationType;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.enums.MetricValueType;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSummaryBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class MetricPromptConverter {
    /** 将调用方已确定的单个指标组装为已解析结果，保证口径文本与候选字段指向同一定义。 */
    public MetricLookupBo toResolvedLookup(MetricResolutionBo resolution) {
        var root = resolution.root();
        String text =
                resolution.tableName().isPresent() ? formatDefinition(resolution) : convert(root);
        return new MetricLookupBo(MetricLookupBo.Status.RESOLVED, text, List.of(resolution), false);
    }

    /** 组装候选列表及说明文本；是否需要用户澄清由调用方决定，不在转换时重新匹配或选择指标。 */
    public MetricLookupBo toCandidateLookup(
            List<MetricResolutionBo> candidates, boolean requiresClarification) {
        return new MetricLookupBo(
                MetricLookupBo.Status.AMBIGUOUS,
                formatCandidates(
                        candidates.stream().map(MetricResolutionBo::root).toList(),
                        requiresClarification),
                candidates,
                requiresClarification);
    }

    /** 目录仅提供发现指标所需的摘要，避免被当成已执行的指标证据。 */
    public ToolResultBo catalog(
            List<MetricSummaryBo> items, Optional<Integer> page, boolean hasMore) {
        String text =
                items.stream()
                        .map(
                                m ->
                                        m.metricKey()
                                                + " "
                                                + m.name()
                                                + " "
                                                + Objects.toString(m.unit(), "")
                                                + " "
                                                + Objects.toString(m.description(), ""))
                        .collect(Collectors.joining("\n"));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("items", items);
        metadata.put("hasMore", hasMore);
        page.ifPresent(number -> metadata.put("page", number));
        String heading = page.map(p -> "指标目录第 " + p + " 页").orElse("指标目录续页");
        String next = "已到末页";
        if (hasMore) {
            String cursor = items.get(items.size() - 1).metricKey();
            metadata.put("nextCursor", cursor);
            next = "下一页请传 cursor=" + cursor;
        }
        return new ToolResultBo(heading + "，" + next + "\n" + text, metadata);
    }

    private String formatDefinition(MetricResolutionBo resolution) {
        return resolution.metrics().stream().map(this::convert).collect(Collectors.joining("\n"))
                + "\n来源表: "
                + resolution.tableName().orElse("未配置")
                + "\n以上为指标定义，尚未执行计算。metric.key 引用指标标准结果。"
                + "请将已确认的 metric_key 交给 query_metrics 执行，保留配置口径。"
                + "预览文本最多展示前100行，不代表快照只有100行；不能把定义当作查询结果，也不能汇总展示内容冒充总体。"
                + "truncated=true 时须先调整查询范围或聚合粒度；文本省略不等于快照截断。\n";
    }

    public String convert(MetricInfoBo metric) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("指标口径: %s (%s)%n", metric.getName(), metric.getMetricKey()));
        if (metric.getAliases() != null) {
            sb.append(String.format("同义词: %s%n", metric.getAliases()));
        }
        if (metric.getMeasureExpr() != null) {
            boolean formula = metric.getDefinitionType() == MetricDefinitionType.FORMULA;
            sb.append(String.format("%s: %s%n", formula ? "派生公式" : "度量", metric.getMeasureExpr()));
            if (formula) sb.append("引用依赖指标的标准结果；执行时已应用各指标的结果倍率。\n");
        }
        if (metric.getFilters() != null) {
            sb.append(String.format("过滤: %s%n", metric.getFilters()));
        }
        if (metric.getTimeField() != null) {
            sb.append(String.format("时间字段: %s%n", metric.getTimeField()));
        }
        appendBusinessProperties(sb, metric);
        if (metric.getDescription() != null) {
            sb.append(String.format("说明: %s%n", metric.getDescription()));
        }
        return sb.toString();
    }

    private void appendBusinessProperties(StringBuilder sb, MetricInfoBo metric) {
        MetricCalculationType calculation =
                Optional.ofNullable(metric.getCalculationType())
                        .orElse(MetricCalculationType.EXPRESSION);
        sb.append("计算方式: ").append(calculation.getDescription()).append('\n');
        sb.append("结果类型: ")
                .append(
                        Optional.ofNullable(metric.getValueType())
                                .map(MetricValueType::getDescription)
                                .orElse("未配置"))
                .append('\n');
        sb.append("标准结果单位: ").append(Objects.toString(metric.getUnit(), "未配置")).append('\n');
        sb.append("结果换算: 标准结果 = 度量表达式原始结果 × ")
                .append(
                        Objects.requireNonNullElse(metric.getResultMultiplier(), BigDecimal.ONE)
                                .toPlainString())
                .append("；仅换算一次。\n");
        if (metric.getValueType() == MetricValueType.MONEY) {
            sb.append("币种: ")
                    .append(Objects.toString(metric.getCurrencyCode(), "未配置"))
                    .append("；仅汇总同币种数据，混合币种须先过滤或明确换汇规则。\n");
        }
        if (metric.getValueType() == MetricValueType.PERCENT) {
            sb.append("百分比以比值计算，展示时乘以100并添加%，例如0.1234展示为12.34%；不要重复换算。\n");
        }
        switch (calculation) {
            case DISTINCT_COUNT -> sb.append("去重计数应在目标区间重新去重，不可相加每日去重结果。\n");
            case RATIO -> sb.append("分子分母应按目标区间重新计算，不可直接求和或简单平均每日比率；零分母规则以表达式及说明为准。\n");
            case SNAPSHOT -> sb.append("快照不可跨时间直接相加；快照时点及缺失处理须按表达式与说明确认，未明确时先澄清。\n");
            case EXPRESSION -> {}
        }
    }

    public String formatNotFound(String hint, List<MetricInfoBo> suggestions) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("未找到与\"%s\"匹配的指标口径。请确认指标名称,或在指标口径管理中定义它。%n", hint));
        if (!suggestions.isEmpty()) {
            sb.append("可选的已有指标: ");
            sb.append(
                    suggestions.stream()
                            .map(m -> m.getName() + "(" + m.getMetricKey() + ")")
                            .collect(Collectors.joining(", ")));
        } else {
            sb.append("暂无可推荐的指标口径。");
        }
        return sb.toString();
    }

    public String formatCandidates(List<MetricInfoBo> candidates, boolean requiresClarification) {
        StringBuilder text =
                new StringBuilder(
                        requiresClarification
                                ? "存在同名或别名冲突的指标。必须先调用 ask_user，请用户选择编号或"
                                        + " metricKey；确认前不能执行查询、分析、图表、报告或导出。\n"
                                : "问题涉及多个独立指标，请按每个指标名称分别调用本工具，不要要求用户二选一。\n");
        appendCandidates(text, candidates);
        text.append("确认后使用 metric_key 精确读取完整口径。不要根据候选顺序选择第一名。\n");
        return text.toString();
    }

    public String formatChoiceQuestion(List<MetricInfoBo> candidates) {
        StringBuilder text = new StringBuilder("请选择本次使用的指标口径，回复编号或完整 metricKey：\n");
        appendCandidates(text, candidates);
        return text.toString();
    }

    private void appendCandidates(StringBuilder text, List<MetricInfoBo> candidates) {
        for (int i = 0; i < Math.min(candidates.size(), METRIC_CANDIDATE_DISPLAY_LIMIT); i++) {
            MetricInfoBo metric = candidates.get(i);
            text.append(i + 1)
                    .append(". ")
                    .append(metric.getName())
                    .append(" [")
                    .append(metric.getMetricKey())
                    .append("]")
                    .append("；时间字段：")
                    .append(Objects.toString(metric.getTimeField(), "未配置"))
                    .append("；过滤：")
                    .append(Objects.toString(metric.getFilters(), "未配置"))
                    .append("；说明：")
                    .append(Objects.toString(metric.getDescription(), "未配置"))
                    .append('\n');
        }
        if (candidates.size() > METRIC_CANDIDATE_DISPLAY_LIMIT)
            text.append("共有 ")
                    .append(candidates.size())
                    .append(" 个候选，仅显示前")
                    .append(METRIC_CANDIDATE_DISPLAY_LIMIT)
                    .append("个；其他候选请使用已知的完整 key。\n");
    }
}
