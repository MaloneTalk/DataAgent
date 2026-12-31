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

import io.github.malonetalk.enums.SqlColumnType;
import java.util.List;

/** 每张表显式选择行范围，只有 ALL 可以没有条件。 */
public record RowPolicyBo(Mode mode, List<Condition> conditions) {
    public static final RowPolicyBo INVALID = new RowPolicyBo(Mode.INVALID, List.of());
    public static final int MAX_PARAMETERS = 4096;

    public enum Mode {
        ALL,
        FILTERED,
        // 仅供管理员修复损坏或缺失的配置，不能提交或用于查询。
        INVALID
    }

    public enum Operator {
        EQ,
        IN
    }

    public enum Source {
        FIXED,
        CURRENT_USER_ID
    }

    /** 实际生效的条件，仅在授权和绑定期间持有。 */
    public record Resolved(
            String column, Operator operator, Source source, SqlColumnType type, List<?> values) {}

    public record Condition(String column, Operator operator, Source source, List<String> values) {}
}
