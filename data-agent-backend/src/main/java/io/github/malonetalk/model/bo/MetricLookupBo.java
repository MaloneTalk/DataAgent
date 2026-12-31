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
import java.util.function.Function;
import lombok.With;

/** 只有精确或完整短语命中才能确认，建议不能写入会话的已读版本。 */
public record MetricLookupBo(
        Status status,
        List<MetricResolutionBo> resolutions,
        List<Group<MetricResolutionBo>> conflicts,
        @With List<MetricInfoBo> suggestions) {
    public static MetricLookupBo resolved(List<MetricResolutionBo> resolutions) {
        return new MetricLookupBo(Status.RESOLVED, resolutions, List.of(), List.of());
    }

    public static MetricLookupBo ambiguous(
            List<MetricResolutionBo> selected, List<Group<MetricResolutionBo>> conflicts) {
        return new MetricLookupBo(Status.AMBIGUOUS, selected, conflicts, List.of());
    }

    public static MetricLookupBo notFound() {
        return new MetricLookupBo(Status.NOT_FOUND, List.of(), List.of(), List.of());
    }

    /** 按 key 保存可读的独立命中和歧义分组。 */
    public record Matches(List<String> candidates, List<Group<String>> conflicts) {}

    /** 同词下的字段顺序只影响展示，不能据此跳过同名确认。 */
    public enum MatchField {
        KEY,
        NAME,
        SHORT_NAME,
        ALIAS
    }

    public record TermKey(String key, MatchField field) {}

    public record Match(String term, MatchField field) {}

    /** 名称或别名在归一化问题中的半开区间。 */
    public record Hit(int start, String term, List<String> keys) {
        public int end() {
            return start + term.length();
        }

        public boolean disjoint(Hit other) {
            return end() <= other.start() || start >= other.end();
        }
    }

    /** 仅链式交叉命中需要保留原区间，选择后可继续处理没有重叠的词。 */
    public record Group<T>(String term, List<T> candidates, List<Hit> overlaps) {
        public <R> Group<R> map(Function<T, R> mapper) {
            return new Group<>(term, candidates.stream().map(mapper).toList(), overlaps);
        }
    }

    public enum Status {
        RESOLVED,
        AMBIGUOUS,
        REREAD_REQUIRED,
        CANCEL_REQUIRED,
        NOT_FOUND;

        public boolean requiresClarification() {
            return this == AMBIGUOUS || this == CANCEL_REQUIRED;
        }
    }
}
