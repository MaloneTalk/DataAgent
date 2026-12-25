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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 数据源检索快照。只保留规范化检索词和原始 key，技术标识不参与自然语言短语匹配。 */
public record MetricSearchIndexBo(
        long version, Map<String, List<String>> terms, Map<String, List<String>> keys) {
    public MetricSearchIndexBo {
        terms = freeze(terms);
        keys = freeze(keys);
    }

    // 同分时按目录顺序展示，Map.copyOf 不保证迭代顺序。
    private static Map<String, List<String>> freeze(Map<String, List<String>> entries) {
        var copy = new LinkedHashMap<String, List<String>>();
        entries.forEach((term, values) -> copy.put(term, List.copyOf(values)));
        return Collections.unmodifiableMap(copy);
    }
}
