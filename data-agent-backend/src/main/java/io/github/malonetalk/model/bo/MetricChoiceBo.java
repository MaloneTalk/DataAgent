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
import java.util.UUID;
import java.util.stream.Stream;

/** Identity and definition version offered to the user, without an entire metric snapshot. */
public record MetricChoiceBo(Integer id, String metricKey, String definitionHash) {
    /** 只有待选组可以向用户提问，失效或已确认时将下一步指令交回模型。 */
    public record Prompt(String text, boolean retryLookup) {
        public static Prompt ask(String question) {
            return new Prompt(question, false);
        }

        public static Prompt retry(String instruction) {
            return new Prompt(instruction, true);
        }
    }

    /** 逐组澄清只保存命中词、标识与版本。已选项和独立命中等所有组完成后再写入已读版本。 */
    public record Pending(
            long searchVersion,
            String hintHash,
            String choiceId,
            List<MetricChoiceBo> selected,
            List<Group<MetricChoiceBo>> groups) {
        /** 保留原问题的摘要，只有在同一数据源重查该问题才能解除阻塞。 */
        public static Pending restart(String hintHash) {
            return new Pending(0, hintHash, "", List.of(), List.of());
        }

        /** 新的一组或新一版候选必须使用不同的确认标识，即使候选 key 完全相同。 */
        public static Pending start(
                long version,
                String hintHash,
                List<MetricChoiceBo> selected,
                List<Group<MetricChoiceBo>> groups) {
            return new Pending(
                    version,
                    hintHash,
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
