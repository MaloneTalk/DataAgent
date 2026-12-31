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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.BatchCreateUserBo;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 将批量创建请求的原始模式字符串解析为业务枚举；非法模式值作为请求参数错误返回。 */
@Component
public class BatchUserConverter {

    /** 转换请求 DTO；模式字符串允许首尾空白并忽略大小写，未知值抛出 BAD_REQUEST 业务异常。 */
    public BatchCreateUserBo toBo(BatchCreateUserDto dto) {
        if (dto == null) {
            throw badRequest("批量创建请求不能为空");
        }
        return new BatchCreateUserBo(
                dto.roleId(),
                parseUsernameMode(dto.usernameMode()),
                dto.usernamePrefix(),
                dto.count(),
                dto.displayNamePrefix(),
                dto.accounts() == null
                        ? null
                        : dto.accounts().stream()
                                .map(
                                        account ->
                                                new BatchCreateUserBo.Account(
                                                        account.username(), account.displayName()))
                                .toList(),
                parsePasswordMode(dto.passwordMode()),
                dto.password(),
                dto.passwordPrefix());
    }

    private BatchCreateUserBo.UsernameMode parseUsernameMode(String value) {
        if (value == null || value.isBlank()) {
            throw badRequest("usernameMode 不能为空");
        }
        return parseEnum(
                value, BatchCreateUserBo.UsernameMode.class, "usernameMode 只能为 GENERATED 或 LIST");
    }

    private BatchCreateUserBo.PasswordMode parsePasswordMode(String value) {
        if (value == null || value.isBlank()) {
            throw badRequest("passwordMode 不能为空");
        }
        return parseEnum(
                value, BatchCreateUserBo.PasswordMode.class, "passwordMode 只能为 UNIFORM 或 PREFIX");
    }

    private <E extends Enum<E>> E parseEnum(String value, Class<E> type, String message) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw badRequest(message);
        }
    }

    private RuntimeException badRequest(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }
}
