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
package io.github.malonetalk.helper.metric;

import io.github.malonetalk.enums.MetricCalculationType;
import io.github.malonetalk.enums.MetricValueType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.utils.SemanticUtils;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 创建与修改共用的指标值归一化；仅修改传入定义，不查询依赖或写数据库。 */
@Component
public class MetricValueHelper {

    /** 原地填充计算类型、倍率、单位和币种并校验约束；失败时调用方不能继续持久化该对象。 */
    public void normalize(MetricInfoPo metric) {
        metric.setCalculationType(
                Optional.ofNullable(metric.getCalculationType())
                        .orElse(MetricCalculationType.EXPRESSION));
        normalizeMultiplier(metric);
        normalizeUnit(metric);
        normalizeCurrency(metric);
    }

    private void normalizeMultiplier(MetricInfoPo metric) {
        BigDecimal multiplier =
                Optional.ofNullable(metric.getResultMultiplier()).orElse(BigDecimal.ONE);
        if (multiplier.signum() <= 0
                || multiplier.scale() > 12
                || multiplier.precision() - multiplier.scale() > 12) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("结果倍率必须为正数，最多12位整数和12位小数")
                    .toException();
        }
        metric.setResultMultiplier(multiplier);
    }

    private void normalizeUnit(MetricInfoPo metric) {
        metric.setUnit(SemanticUtils.trimToNull(metric.getUnit()));
        if (metric.getValueType() == MetricValueType.PERCENT) {
            if (metric.getResultMultiplier().compareTo(BigDecimal.ONE) != 0) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("百分比指标的结果倍率必须为1，展示时再乘以100")
                        .toException();
            }
            // 百分比在存储和计算时仍为比率，乘以 100 只发生在展示边界。
            metric.setUnit("1");
        } else if (metric.getValueType() != null && !StringUtils.hasText(metric.getUnit())) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("请填写标准结果单位")
                    .toException();
        }
    }

    private void normalizeCurrency(MetricInfoPo metric) {
        if (metric.getValueType() != MetricValueType.MONEY) {
            metric.setCurrencyCode(null);
            return;
        }
        String currency =
                Optional.ofNullable(SemanticUtils.trimToNull(metric.getCurrencyCode()))
                        .map(code -> code.toUpperCase(Locale.ROOT))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                .message("金额指标必须填写币种")
                                                .toException());
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("不支持的币种代码: " + currency)
                    .toException();
        }
        metric.setCurrencyCode(currency);
    }
}
