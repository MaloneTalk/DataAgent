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
package io.github.malonetalk.model.bo;

import java.util.List;
import java.util.Optional;
import lombok.Builder;

/** 指标查询结构化参数。日期范围右端不包含在内，排序只引用输出列。 */
@Builder
public record MetricExecutionRequestBo(
        List<String> metricKeys,
        List<String> dimensions,
        Optional<TimeRange> timeRange,
        Optional<Grain> timeGrain,
        Optional<Comparison> comparison,
        List<Filter> filters,
        List<Order> orderBy,
        Optional<Integer> limit) {
    public record TimeRange(String start, String end) {}

    public enum Comparison {
        YOY,
        MOM
    }

    public enum Grain {
        DAY,
        WEEK,
        MONTH,
        QUARTER,
        YEAR
    }

    public record Filter(String field, Operator operator, Object value) {}

    public enum Operator {
        EQ,
        NE,
        GT,
        GTE,
        LT,
        LTE,
        IN,
        NOT_IN,
        BETWEEN,
        IS_NULL,
        IS_NOT_NULL
    }

    public record Order(String field, Direction direction) {}

    public enum Direction {
        ASC,
        DESC
    }
}
