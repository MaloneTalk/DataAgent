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

import static io.github.malonetalk.common.SemanticConstants.METRIC_QUERY_LIMIT;
import static io.github.malonetalk.utils.RequestAssertUtils.requireNonNull;
import static io.github.malonetalk.utils.RequestAssertUtils.requireNotBlank;
import static io.github.malonetalk.utils.RequestAssertUtils.requireNotEmpty;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import java.math.BigDecimal;
import java.util.List;
import java.util.TreeSet;

/** 在依赖解析、路径搜索和 AST 构造之前限制输入规模，编译时再校验实际展开长度。 */
public final class MetricQueryValidation {
    private static final int MAX_SQL_LENGTH = 256 * 1024;

    private MetricQueryValidation() {}

    public static void validate(MetricExecutionRequestBo request) {
        requireNotEmpty(request.metricKeys(), "metric_keys 不能为空");
        var keys = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (String key : request.metricKeys()) {
            if (!keys.add(requireNotBlank(key, "指标 key 不能为空")) || keys.size() > METRIC_QUERY_LIMIT)
                throw invalid("一次最多查询 " + METRIC_QUERY_LIMIT + " 个不重复的指标");
        }
        if (request.dimensions().size() > 32 || request.orderBy().size() > 32)
            throw invalid("维度和排序字段分别最多 32 个");
        if (request.filters().size() > 64) throw invalid("过滤条件最多 64 个");
        int count = 0;
        long length = 0;
        for (String key : keys) length += key.length();
        for (var field : request.dimensions())
            length += requireNotBlank(field, "维度字段不能为空").length();
        for (var order : request.orderBy()) {
            requireNonNull(order, "排序项不能为空");
            length += requireNotBlank(order.field(), "排序字段不能为空").length();
        }
        requireLength(length);
        for (var filter : request.filters()) {
            requireNonNull(filter, "过滤条件不能为空");
            length += requireNotBlank(filter.field(), "过滤字段不能为空").length();
            requireLength(length);
            var value = filter.value();
            if (value == null) continue;
            var values = value instanceof List<?> list ? list : List.of(value);
            if (values.size() > 1000) throw invalid("单个过滤条件最多 1000 个值");
            count += values.size();
            if (count > 4096) throw invalid("过滤值总数最多 4096 个");
            for (var item : values) {
                // 不对未校验的集合调用 toString，也不提前展开科学计数法。
                if (item instanceof String text) {
                    length += text.length() + 2L;
                    requireLength(length);
                    length += text.chars().filter(c -> c == '\'').count();
                } else if (item instanceof BigDecimal number)
                    length +=
                            Math.max(number.precision(), (long) number.scale())
                                    + Math.max(0L, -(long) number.scale());
                else if (item instanceof Number number) length += number.toString().length();
                requireLength(length);
            }
        }
    }

    static BusinessException invalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }

    static void requireLength(long length) {
        if (length > MAX_SQL_LENGTH) throw invalid("指标查询过长，请减少指标或过滤条件");
    }
}
