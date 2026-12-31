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

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 表或视图不可用的展示原因，区分物理缺失与语义隐藏。 */
@Getter
@AllArgsConstructor
public enum TableInvalidReasonEnum {
    PHYSICAL_TABLE_NOT_FOUND("数据库对象不存在或当前连接账号不可见"),
    TABLE_HIDDEN("表或视图已隐藏");

    /** 返回给语义管理界面的原因说明。 */
    private final String reason;
}
