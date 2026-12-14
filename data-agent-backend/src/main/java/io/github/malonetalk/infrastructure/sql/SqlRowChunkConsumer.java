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
package io.github.malonetalk.infrastructure.sql;

import java.util.List;

/** 流式 JDBC 查询回调：首次提供列名与空行集，之后按批次返回有序行值。 */
@FunctionalInterface
public interface SqlRowChunkConsumer {
    /** 接收列名和当前批次行；回调实现必须同步处理数据，不可缓存全部批次。 */
    void accept(List<String> columns, List<List<Object>> rows);
}
