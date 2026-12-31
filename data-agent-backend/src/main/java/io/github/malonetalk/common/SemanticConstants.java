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
package io.github.malonetalk.common;

import io.github.malonetalk.enums.LogicalTableRelationType;

public final class SemanticConstants {

    public static final String DEFAULT_DOMAIN = "default";
    public static final int METRIC_QUERY_LIMIT = 32;
    public static final int METRIC_GROUP_LIMIT = 64;
    public static final int METRIC_CANDIDATE_LIMIT = 128;
    public static final int METRIC_HINT_LIMIT = 4096;
    public static final int METRIC_CANDIDATE_DISPLAY_LIMIT = 3;
    public static final String RELATION_TYPE_FOREIGN_KEY =
            LogicalTableRelationType.FOREIGN_KEY.getCode();
    public static final String RELATION_SOURCE_LOGICAL = "logical";

    private SemanticConstants() {}
}
