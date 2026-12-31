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
package io.github.malonetalk.annotation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Base64;

/** {@link Base64Encoded} 的校验器：校验 Base64 格式，并可选地校验解码后字节数。 */
public class Base64EncodedValidator implements ConstraintValidator<Base64Encoded, String> {

    private int bytes;

    @Override
    public void initialize(Base64Encoded annotation) {
        this.bytes = annotation.bytes();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isEmpty()) {
            // 空值交给 @NotBlank 或 fail-closed 逻辑处理，此处只负责格式。
            return true;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(value);
            return bytes < 0 || decoded.length == bytes;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
