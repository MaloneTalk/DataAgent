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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.With;

/** Identity and definition version offered to the user, without an entire metric snapshot. */
public record MetricChoiceBo(Integer id, String metricKey, String definitionHash) {
    /** 复核原问题时复用同一次检索得到的可读定义，只有 pending 需要持久化。 */
    public record Snapshot(Pending pending, Map<MetricChoiceBo, MetricResolutionBo> available) {}

    /** 逐组澄清只保存命中词、标识与版本。已选项和独立命中等所有组完成后再写入已读版本。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Pending(
            String hintHash,
            String matchHash,
            @With String choiceId,
            List<MetricChoiceBo> selected,
            List<Group<MetricChoiceBo>> groups) {
        /** 失效后仍需按原问题重查。没有原问题摘要时只能由用户取消。 */
        public static Pending restart(String hintHash) {
            return new Pending(hintHash, "", "", List.of(), List.of());
        }

        public static Pending cancelRequest() {
            return restart("");
        }

        public boolean cancelRequired() {
            return groups.isEmpty() && selected.isEmpty() && hintHash.isEmpty();
        }

        /** 正在等用户选指标时不能跳过选择。等待重读或重查时，原问题丢失可由用户明确取消。 */
        public boolean canCancel(String confirmedKey) {
            return groups.isEmpty() || !confirmedKey.isEmpty();
        }

        /** 旧候选只有版本列表，首次读取时须在会话锁内重新绑定。 */
        public static Pending legacy(List<MetricChoiceBo> choices) {
            var groups =
                    choices.isEmpty()
                            ? List.<Group<MetricChoiceBo>>of()
                            : List.of(new Group<>("", choices, List.of()));
            return new Pending("", "", "", List.of(), groups);
        }

        public Stream<MetricChoiceBo> all() {
            return Stream.concat(
                    selected.stream(),
                    groups.stream().flatMap(group -> group.candidates().stream()));
        }

        public List<MetricChoiceBo> current() {
            return groups.isEmpty() ? List.of() : groups.get(0).candidates();
        }
    }
}
