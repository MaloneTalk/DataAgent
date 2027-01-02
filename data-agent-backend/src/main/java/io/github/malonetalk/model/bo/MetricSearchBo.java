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
import java.util.Optional;

/** 单个目标和多目标均按完整词匹配。维度提示只筛选同表维度，不改变命中集合或确认范围。 */
public record MetricSearchBo(
        Optional<String> hint, List<String> targets, List<String> dimensionHints) {
    public List<String> queries() {
        return targets.isEmpty() ? hint.stream().toList() : targets;
    }
}
