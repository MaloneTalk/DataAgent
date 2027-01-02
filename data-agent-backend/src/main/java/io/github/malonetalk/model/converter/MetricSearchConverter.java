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

import static io.github.malonetalk.common.SemanticConstants.METRIC_HINT_LIMIT;
import static io.github.malonetalk.common.SemanticConstants.METRIC_QUERY_LIMIT;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.MetricSearchBo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/** 校验并归一化指标目标和维度提示，保留目标顺序。 */
public final class MetricSearchConverter {
    private MetricSearchConverter() {}

    public static MetricSearchBo search(
            String hint, List<String> targets, List<String> dimensionHints) {
        if (targets != null && hint != null)
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                    .format("targets")
                    .message("targets 与 hint 只能提供一项")
                    .toException();
        return new MetricSearchBo(
                Optional.ofNullable(hint),
                terms(targets, "targets"),
                terms(dimensionHints, "dimension_hints"));
    }

    private static List<String> terms(List<String> values, String field) {
        if (values == null) return List.of();
        if (values.isEmpty() || values.size() > METRIC_QUERY_LIMIT)
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                    .format(field)
                    .message(field + " 须包含 1 至 " + METRIC_QUERY_LIMIT + " 项")
                    .toException();
        var distinct = new LinkedHashSet<String>();
        int remaining = METRIC_HINT_LIMIT;
        for (String value : values) {
            String normalized =
                    value == null || value.length() > remaining
                            ? ""
                            : MetricAliasUtils.normalize(value);
            if (normalized.isBlank() || !distinct.add(normalized))
                throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                        .format(field)
                        .message(field + " 各项不能空白或重复，合计最多 " + METRIC_HINT_LIMIT + " 个字符")
                        .toException();
            remaining -= value.length();
        }
        return List.copyOf(distinct);
    }
}
