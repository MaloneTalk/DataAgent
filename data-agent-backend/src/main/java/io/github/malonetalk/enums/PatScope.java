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
package io.github.malonetalk.enums;

/** PAT 能力位掩码：一个令牌可同时具备多个范围。 */
public enum PatScope {
    QUERY(1),
    SEMANTIC_MAINTAIN(2);

    private final int bit;

    PatScope(int bit) {
        this.bit = bit;
    }

    public int bit() {
        return bit;
    }

    public static int all() {
        return QUERY.bit | SEMANTIC_MAINTAIN.bit;
    }

    public static boolean has(Integer scope, PatScope required) {
        int mask = scope == null ? QUERY.bit : scope;
        return (mask & required.bit) != 0;
    }

    public static boolean isValid(Integer scope) {
        return scope != null && scope > 0 && (scope & ~all()) == 0;
    }
}
