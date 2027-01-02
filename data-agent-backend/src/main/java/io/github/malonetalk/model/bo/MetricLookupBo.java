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
package io.github.malonetalk.model.bo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.function.Function;

/** 只有完整匹配才能确认，建议不能写入会话的已读版本。 */
public record MetricLookupBo(
        Status status,
        List<MetricResolutionBo> resolutions,
        List<Group<MetricResolutionBo>> conflicts,
        List<Target> targets) {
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

    /** 缺项时逐项解释匹配情况，建议只用于展示，不能进入候选或已读记录。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Target(String target, Status status, List<MetricCandidateBo> suggestions) {}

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
    }

    /** 保留原有会话序列化格式。带有交叉区间的历史候选须按完整目标重新检索。 */
    public record Group<T>(String term, List<T> candidates, List<Hit> overlaps) {
        public <R> Group<R> map(Function<T, R> mapper) {
            return new Group<>(term, candidates.stream().map(mapper).toList(), overlaps);
        }
    }

    public enum Status {
        RESOLVED,
        PARTIAL,
        AMBIGUOUS,
        REREAD_REQUIRED,
        CANCEL_REQUIRED,
        NOT_FOUND;

        public boolean requiresClarification() {
            return this == AMBIGUOUS || this == CANCEL_REQUIRED;
        }
    }
}
