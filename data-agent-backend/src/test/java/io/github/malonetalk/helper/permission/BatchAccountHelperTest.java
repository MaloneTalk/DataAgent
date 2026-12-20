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
package io.github.malonetalk.helper.permission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import io.github.malonetalk.model.dto.BatchCreateUserDto.Account;
import io.github.malonetalk.model.dto.BatchCreateUserDto.PasswordMode;
import io.github.malonetalk.model.dto.BatchCreateUserDto.UsernameMode;
import java.util.List;
import org.junit.jupiter.api.Test;

class BatchAccountHelperTest {

    @Test
    void generatedModeBuildsSequentialUsernamesAndDisplayNames() {
        var dto =
                new BatchCreateUserDto(
                        2,
                        UsernameMode.GENERATED,
                        "analyst_",
                        2,
                        "分析员",
                        null,
                        PasswordMode.UNIFORM,
                        "Init@2026",
                        null);

        var accounts = BatchAccountHelper.resolve(dto);

        assertEquals(2, accounts.size());
        assertEquals("analyst_01", accounts.get(0).username());
        assertEquals("分析员01", accounts.get(0).displayName());
        assertEquals("Init@2026", accounts.get(0).initialPassword());
        assertEquals("analyst_02", accounts.get(1).username());
        assertEquals("分析员02", accounts.get(1).displayName());
    }

    @Test
    void prefixPasswordModeGeneratesDistinctPasswordsWithFixedSuffixLength() {
        var dto =
                new BatchCreateUserDto(
                        2,
                        UsernameMode.GENERATED,
                        "user_",
                        3,
                        null,
                        null,
                        PasswordMode.PREFIX,
                        null,
                        "Init@2026_");

        var accounts = BatchAccountHelper.resolve(dto);

        assertEquals(3L, accounts.stream().map(a -> a.initialPassword()).distinct().count());
        for (var account : accounts) {
            assertTrue(account.initialPassword().startsWith("Init@2026_"));
            assertEquals("Init@2026_".length() + 8, account.initialPassword().length());
            assertEquals(account.username(), account.displayName());
            assertNotEquals("Init@2026_", account.initialPassword());
        }
    }

    @Test
    void listModeDefaultsDisplayNameAndRejectsCaseInsensitiveDuplicates() {
        var dto =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.LIST,
                        null,
                        null,
                        null,
                        List.of(new Account("Alice", null), new Account("alice", "Alice")),
                        PasswordMode.UNIFORM,
                        "Init@2026",
                        null);

        var exception =
                assertThrows(BusinessException.class, () -> BatchAccountHelper.resolve(dto));
        assertEquals(ErrorCode.BAD_REQUEST, exception.getErrorCode());
    }

    @Test
    void listModeUsesUsernameWhenDisplayNameIsMissing() {
        var dto =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.LIST,
                        null,
                        null,
                        null,
                        List.of(new Account("alice", null), new Account("bob", "Bob")),
                        PasswordMode.UNIFORM,
                        "Init@2026",
                        null);

        var accounts = BatchAccountHelper.resolve(dto);

        assertEquals("alice", accounts.get(0).displayName());
        assertEquals("Bob", accounts.get(1).displayName());
    }

    @Test
    void invalidPasswordLengthOrBytesIsRejected() {
        var shortPassword =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.GENERATED,
                        "u_",
                        1,
                        null,
                        null,
                        PasswordMode.UNIFORM,
                        "12345",
                        null);
        var tooManyBytes =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.GENERATED,
                        "u_",
                        1,
                        null,
                        null,
                        PasswordMode.UNIFORM,
                        "密".repeat(25),
                        null);

        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> BatchAccountHelper.resolve(shortPassword))
                        .getErrorCode());
        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> BatchAccountHelper.resolve(tooManyBytes))
                        .getErrorCode());
    }

    @Test
    void invalidModeFieldsAreRejected() {
        var invalidCount =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.GENERATED,
                        "u_",
                        0,
                        null,
                        null,
                        PasswordMode.UNIFORM,
                        "Init@2026",
                        null);
        var missingAccounts =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.LIST,
                        null,
                        null,
                        null,
                        List.of(),
                        PasswordMode.UNIFORM,
                        "Init@2026",
                        null);
        var missingPassword =
                new BatchCreateUserDto(
                        0,
                        UsernameMode.GENERATED,
                        "u_",
                        1,
                        null,
                        null,
                        PasswordMode.UNIFORM,
                        null,
                        null);

        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> BatchAccountHelper.resolve(invalidCount))
                        .getErrorCode());
        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> BatchAccountHelper.resolve(missingAccounts))
                        .getErrorCode());
        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> BatchAccountHelper.resolve(missingPassword))
                        .getErrorCode());
    }
}
