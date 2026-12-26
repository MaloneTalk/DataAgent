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

import java.util.List;
import java.util.function.Function;

/** 只有精确或完整短语命中才能确认，建议不能写入会话的已读版本。 */
public record MetricLookupBo(
        Status status,
        List<MetricResolutionBo> resolutions,
        List<Group<MetricResolutionBo>> conflicts,
        List<MetricInfoBo> suggestions) {
    public static MetricLookupBo resolved(List<MetricResolutionBo> resolutions) {
        return new MetricLookupBo(Status.RESOLVED, resolutions, List.of(), List.of());
    }

    public static MetricLookupBo ambiguous(
            List<MetricResolutionBo> selected, List<Group<MetricResolutionBo>> conflicts) {
        return new MetricLookupBo(Status.AMBIGUOUS, selected, conflicts, List.of());
    }

    public static MetricLookupBo notFound(List<MetricInfoBo> suggestions) {
        return new MetricLookupBo(Status.NOT_FOUND, List.of(), List.of(), suggestions);
    }

    /** 同一批候选可能命中不同的词，必须按词分别确认。 */
    public record Group<T>(String term, List<T> candidates) {
        public <R> Group<R> map(Function<T, R> mapper) {
            return new Group<>(term, candidates.stream().map(mapper).toList());
        }
    }

    public boolean requiresClarification() {
        return status == Status.AMBIGUOUS;
    }

    public enum Status {
        RESOLVED,
        AMBIGUOUS,
        REREAD_REQUIRED,
        NOT_FOUND
    }
}
