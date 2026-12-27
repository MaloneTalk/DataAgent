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

import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** Identity and definition version offered to the user, without an entire metric snapshot. */
public record MetricChoiceBo(Integer id, String metricKey, String definitionHash) {
    /** 需要用户操作时绑定提问，否则将下一步指令交回模型。 */
    public record Prompt(String text, boolean retryLookup) {
        public static Prompt ask(String question) {
            return new Prompt(question, false);
        }

        public static Prompt retry(String instruction) {
            return new Prompt(instruction, true);
        }
    }

    /** 复核原问题时复用同一次检索得到的可读定义，只有 pending 需要持久化。 */
    public record Snapshot(Pending pending, Map<MetricChoiceBo, MetricResolutionBo> available) {}

    /** 逐组澄清只保存命中词、标识与版本。已选项和独立命中等所有组完成后再写入已读版本。 */
    public record Pending(
            long searchVersion,
            String hintHash,
            String matchHash,
            String choiceId,
            List<MetricChoiceBo> selected,
            List<Group<MetricChoiceBo>> groups) {
        /** 保留原问题的摘要，只有在同一数据源重查该问题才能解除阻塞。 */
        public static Pending restart(String hintHash) {
            return hintHash.isEmpty()
                    ? cancelRequest()
                    : new Pending(0, hintHash, "", "", List.of(), List.of());
        }

        /** 原问题无法恢复时，单独绑定取消请求，旧的确认标识不能用于取消。 */
        public static Pending cancelRequest() {
            return new Pending(0, "", "", UUID.randomUUID().toString(), List.of(), List.of());
        }

        public boolean cancelRequired() {
            return groups.isEmpty() && hintHash.isEmpty();
        }

        /** 旧候选只有版本列表，首次读取时须在会话锁内重新绑定。 */
        public static Pending legacy(List<MetricChoiceBo> choices) {
            var groups =
                    choices.isEmpty()
                            ? List.<Group<MetricChoiceBo>>of()
                            : List.of(new Group<>("", choices, List.of()));
            return new Pending(0, "", "", "", List.of(), groups);
        }

        /** 新的一组或新一版候选必须使用不同的确认标识，即使候选 key 完全相同。 */
        public static Pending start(
                long version,
                String hintHash,
                String matchHash,
                List<MetricChoiceBo> selected,
                List<Group<MetricChoiceBo>> groups) {
            return new Pending(
                    version,
                    hintHash,
                    matchHash,
                    groups.isEmpty() ? "" : UUID.randomUUID().toString(),
                    selected,
                    groups);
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
