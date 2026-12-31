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
package io.github.malonetalk.helper.permission;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.BatchCreateUserBo;
import io.github.malonetalk.model.bo.BatchCreatedUserBo;
import io.github.malonetalk.utils.RandomCodeUtils;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 将已解析模式的批量创建业务请求归一化为账号计划，校验字段长度和最终密码，不访问持久层。 */
public final class BatchAccountHelper {

    private static final int MAX_BATCH_SIZE = 100;
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final int PASSWORD_RANDOM_SUFFIX_LENGTH = 8;
    private static final int MAX_FIELD_LENGTH = 64;

    private BatchAccountHelper() {}

    /** 按用户名模式和密码模式生成账号计划，重复用户名、非法长度或缺失模式字段时抛出业务错误。 */
    public static List<BatchCreatedUserBo> resolve(BatchCreateUserBo dto) {
        if (dto == null || dto.roleId() == null) {
            throw badRequest("批量创建请求不能为空");
        }
        if (dto.usernameMode() == null) {
            throw badRequest("usernameMode 不能为空");
        }
        if (dto.passwordMode() == null) {
            throw badRequest("passwordMode 不能为空");
        }
        List<AccountPlan> accounts = resolveAccounts(dto);
        String uniformPassword =
                dto.passwordMode() == BatchCreateUserBo.PasswordMode.UNIFORM
                        ? requireValidPassword(dto.password())
                        : null;
        Set<String> normalizedUsernames = new HashSet<>();
        List<BatchCreatedUserBo> result = new ArrayList<>(accounts.size());
        for (AccountPlan account : accounts) {
            if (!normalizedUsernames.add(account.username().toLowerCase(Locale.ROOT))) {
                throw badRequest("用户名 '" + account.username() + "' 在本次批量创建中重复");
            }
            String password =
                    uniformPassword != null
                            ? uniformPassword
                            : resolveGeneratedPassword(dto.passwordPrefix());
            result.add(new BatchCreatedUserBo(account.username(), account.displayName(), password));
        }
        return result;
    }

    private static List<AccountPlan> resolveAccounts(BatchCreateUserBo dto) {
        return switch (dto.usernameMode()) {
            case GENERATED -> resolveGeneratedAccounts(dto);
            case LIST -> resolveListedAccounts(dto);
        };
    }

    private static List<AccountPlan> resolveGeneratedAccounts(BatchCreateUserBo dto) {
        if (dto.count() == null || dto.count() < 1 || dto.count() > MAX_BATCH_SIZE) {
            throw badRequest("count 必须在 1 到 " + MAX_BATCH_SIZE + " 之间");
        }
        String prefix = requireText(dto.usernamePrefix(), "usernamePrefix 不能为空");
        if (prefix.length() > MAX_FIELD_LENGTH) {
            throw badRequest("usernamePrefix 不能超过 64 字");
        }
        int width = Math.max(2, String.valueOf(dto.count()).length());
        String displayPrefix =
                dto.displayNamePrefix() == null || dto.displayNamePrefix().isBlank()
                        ? null
                        : dto.displayNamePrefix();
        if (displayPrefix != null && displayPrefix.length() > MAX_FIELD_LENGTH) {
            throw badRequest("displayNamePrefix 不能超过 64 字");
        }
        List<AccountPlan> accounts = new ArrayList<>(dto.count());
        for (int i = 1; i <= dto.count(); i++) {
            String suffix = String.format("%0" + width + "d", i);
            String username = prefix + suffix;
            if (username.length() > MAX_FIELD_LENGTH) {
                throw badRequest("生成的用户名不能超过 64 字");
            }
            String displayName = displayPrefix == null ? username : displayPrefix + suffix;
            if (displayName.length() > MAX_FIELD_LENGTH) {
                throw badRequest("生成的显示名不能超过 64 字");
            }
            accounts.add(new AccountPlan(username, displayName));
        }
        return accounts;
    }

    private static List<AccountPlan> resolveListedAccounts(BatchCreateUserBo dto) {
        if (dto.accounts() == null
                || dto.accounts().isEmpty()
                || dto.accounts().size() > MAX_BATCH_SIZE) {
            throw badRequest("accounts 数量必须在 1 到 " + MAX_BATCH_SIZE + " 之间");
        }
        List<AccountPlan> accounts = new ArrayList<>(dto.accounts().size());
        for (BatchCreateUserBo.Account item : dto.accounts()) {
            if (item == null) {
                throw badRequest("accounts 不能包含空项");
            }
            String username = requireField(item.username(), "username");
            String displayName =
                    item.displayName() == null || item.displayName().isBlank()
                            ? username
                            : requireField(item.displayName(), "displayName");
            accounts.add(new AccountPlan(username, displayName));
        }
        return accounts;
    }

    private static String resolveGeneratedPassword(String passwordPrefix) {
        String prefix = requireText(passwordPrefix, "passwordPrefix 不能为空");
        return validatePassword(
                prefix + RandomCodeUtils.alphanumeric(PASSWORD_RANDOM_SUFFIX_LENGTH));
    }

    private static String requireValidPassword(String password) {
        if (password == null || password.isBlank()) {
            throw badRequest("password 不能为空");
        }
        return validatePassword(password);
    }

    private static String validatePassword(String password) {
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw badRequest("密码长度至少 6 位");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw badRequest("密码不能超过 72 字节");
        }
        return password;
    }

    private static String requireField(String value, String field) {
        String text = requireText(value, field + " 不能为空");
        if (text.length() > MAX_FIELD_LENGTH) {
            throw badRequest(field + " 不能超过 64 字");
        }
        return text;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw badRequest(message);
        }
        return value;
    }

    private static RuntimeException badRequest(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }

    private record AccountPlan(String username, String displayName) {}
}
