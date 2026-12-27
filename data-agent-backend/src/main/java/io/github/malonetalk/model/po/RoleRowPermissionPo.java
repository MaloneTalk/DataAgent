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
package io.github.malonetalk.model.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 每条记录至多一个固定值，同表的 expectedRows 用于发现部分授权丢失。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("role_row_permission")
public class RoleRowPermissionPo extends BasePo {
    @TableId(type = IdType.AUTO)
    private Integer id;

    private Integer roleId;
    private Integer datasourceId;
    private String tableName;
    private String scopeMode;
    private Integer conditionNo;
    private String columnName;
    private String operatorCode;
    private String valueSource;
    private String valueText;
    private Integer expectedRows;
}
