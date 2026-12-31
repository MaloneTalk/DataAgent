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
package io.github.malonetalk.model.converter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.BatchCreateUserBo;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import java.util.List;
import org.junit.jupiter.api.Test;

class BatchUserConverterTest {

    private final BatchUserConverter converter = new BatchUserConverter();

    @Test
    void mapsRawModeFieldsAndAccountsToBusinessEnumValues() {
        var dto =
                new BatchCreateUserDto(
                        2,
                        "LIST",
                        null,
                        null,
                        null,
                        List.of(new BatchCreateUserDto.Account("alice", "Alice")),
                        "PREFIX",
                        null,
                        "Init@2026_");

        BatchCreateUserBo result = converter.toBo(dto);

        assertEquals(2, result.roleId());
        assertEquals(BatchCreateUserBo.UsernameMode.LIST, result.usernameMode());
        assertEquals(BatchCreateUserBo.PasswordMode.PREFIX, result.passwordMode());
        assertEquals("Init@2026_", result.passwordPrefix());
        assertEquals(1, result.accounts().size());
        assertEquals("alice", result.accounts().get(0).username());
        assertEquals("Alice", result.accounts().get(0).displayName());
    }

    @Test
    void acceptsPaddedAndLowerCaseModeValues() {
        var dto =
                new BatchCreateUserDto(
                        0, " generated ", "user_", 1, null, null, "uniform", "Init@2026", null);

        BatchCreateUserBo result = converter.toBo(dto);

        assertEquals(BatchCreateUserBo.UsernameMode.GENERATED, result.usernameMode());
        assertEquals(BatchCreateUserBo.PasswordMode.UNIFORM, result.passwordMode());
    }

    @Test
    void rejectsUnknownModeValuesWithBusinessError() {
        var invalidUsernameMode =
                new BatchCreateUserDto(
                        0, "CSV", "user_", 1, null, null, "UNIFORM", "Init@2026", null);
        var invalidPasswordMode =
                new BatchCreateUserDto(
                        0, "GENERATED", "user_", 1, null, null, "RANDOM", "Init@2026", null);

        var usernameException =
                assertThrows(BusinessException.class, () -> converter.toBo(invalidUsernameMode));
        var passwordException =
                assertThrows(BusinessException.class, () -> converter.toBo(invalidPasswordMode));

        assertEquals(ErrorCode.BAD_REQUEST, usernameException.getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, passwordException.getErrorCode());
        assertTrue(usernameException.getMessage().contains("usernameMode"));
        assertTrue(passwordException.getMessage().contains("passwordMode"));
    }
}
