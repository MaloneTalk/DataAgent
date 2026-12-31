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

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import java.util.Arrays;
import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum LogicalTableRelationType {
    FOREIGN_KEY("foreign_key"),
    ONE_TO_ONE("one_to_one"),
    ONE_TO_MANY("one_to_many"),
    MANY_TO_ONE("many_to_one"),
    MANY_TO_MANY("many_to_many");

    private final String code;

    @JsonValue
    public String getCode() {
        return code;
    }

    @JsonCreator
    public static LogicalTableRelationType fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.INVALID_RELATION_TYPE)
                    .message("relationType cannot be blank.")
                    .toException();
        }
        return Arrays.stream(values())
                .filter(value -> value.code.equalsIgnoreCase(code))
                .findFirst()
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.INVALID_RELATION_TYPE)
                                        .message("Unknown relationType: " + code)
                                        .toException());
    }
}
