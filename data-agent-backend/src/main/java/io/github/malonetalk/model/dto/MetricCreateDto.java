/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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
package io.github.malonetalk.model.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.malonetalk.enums.MetricCalculationType;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.enums.MetricValueType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.Builder;

/** 创建指标口径。只暴露客户端可编辑字段,id/时间/逻辑删除由系统控制。 */
@Builder
public record MetricCreateDto(
        @NotNull(message = "datasourceId 不能为空")
                @Min(value = 1, message = "datasourceId 必须为正数")
                @JsonPropertyDescription("数据源 ID")
                Integer datasourceId,
        @NotBlank(message = "metricKey 不能为空")
                @JsonPropertyDescription("稳定标识，如 sales；创建后不可修改，同一数据源内不可重复")
                String metricKey,
        @NotBlank(message = "name 不能为空") @JsonPropertyDescription("名称保留口径限定，如净销售额（扣除退款）")
                String name,
        @JsonPropertyDescription("仅填写同一口径的别名，用逗号分隔，如净销售额,退款后销售额") String aliases,
        @JsonPropertyDescription("定义模式：SQL 基础口径或 FORMULA 引用同一来源表的指标公式")
                MetricDefinitionType definitionType,
        @JsonPropertyDescription("来源表 ID，仅 SQL 模式使用；可通过语义表列表获取") Integer sourceTableId,
        @Size(max = 500, message = "measureExpr 最多500个字符")
                @JsonPropertyDescription(
                        "度量表达式或引用公式；SQL 示例 SUM(orders.amount_cent / 100)，FORMULA 示例"
                                + " metric.sales_amount / metric.order_count；依赖保留自身过滤条件和时间口径")
                String measureExpr,
        @JsonPropertyDescription("过滤条件，如 status='paid' AND is_test=0；仅 SQL 模式使用") String filters,
        @JsonPropertyDescription("时间字段，如 settle_time；仅 SQL 模式使用") String timeField,
        @JsonPropertyDescription(
                        "计算方式：EXPRESSION 普通表达式、DISTINCT_COUNT 去重计数、RATIO 分子分母计算、SNAPSHOT 快照")
                MetricCalculationType calculationType,
        @JsonPropertyDescription("结果类型：NUMBER 普通数值、MONEY 金额、PERCENT 百分比") MetricValueType valueType,
        @Size(max = 32, message = "unit 最多32个字符")
                @JsonPropertyDescription("标准结果单位，如 元、人、次；PERCENT 固定为 1 表示无量纲比值")
                String unit,
        @DecimalMin(value = "0", inclusive = false, message = "resultMultiplier 必须大于0")
                @Digits(integer = 12, fraction = 12, message = "resultMultiplier 最多12位整数和12位小数")
                @JsonPropertyDescription("标准结果 = 度量表达式原始结果 × 倍率，如分转元填 0.01；FORMULA 和 PERCENT 固定为 1")
                BigDecimal resultMultiplier,
        @Pattern(regexp = "^$|[A-Za-z]{3}", message = "currencyCode 必须为3位币种代码")
                @JsonPropertyDescription("3位币种代码，如 CNY、USD；MONEY 类型必填")
                String currencyCode,
        @JsonPropertyDescription("先写与相近指标的区别，再说明统计范围和时间依据") String description) {}
