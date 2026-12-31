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
package io.github.malonetalk.service.metric;

import io.github.malonetalk.model.po.MetricInfoPo;
import java.util.Set;

/** 指标表达式的保守表血缘判断。 */
public interface MetricTableReferenceService {

    /** 保守判断指标表达式是否可能引用指定表；无法确定血缘时返回 true 以阻止误删。 */
    boolean mayReference(MetricInfoPo metric, String table, Set<String> knownTables);

    /** 要求指标表达式中的表引用能够明确解析且全部属于已就绪集合，否则拒绝保存。 */
    void requireReadyTables(MetricInfoPo metric, Set<String> readyTables);
}
