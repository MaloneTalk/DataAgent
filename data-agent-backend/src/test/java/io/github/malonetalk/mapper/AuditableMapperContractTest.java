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
package io.github.malonetalk.mapper;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/** 保护 AGENTS.md 约定的 wrapper 删除审计例外，防止被按原子性规则误删。 */
class AuditableMapperContractTest {

    @Test
    void keepsAuditedWrapperDeleteOverride() throws NoSuchMethodException {
        var method = AuditableMapper.class.getDeclaredMethod("delete", Wrapper.class);
        assertTrue(
                Modifier.isPublic(method.getModifiers()) && method.isDefault(),
                "AuditableMapper#delete(Wrapper) must remain a default override for audit fill");
    }
}
