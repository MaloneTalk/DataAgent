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
package io.github.malonetalk.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.github.malonetalk.enums.ColumnSemanticType;
import io.github.malonetalk.model.po.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(
        value = "column_info",
        autoResultMap = true,
        excludeProperty = {"creatorId", "updaterId", "isDeleted"})
public class ColumnInfo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private Integer datasourceId;
    private Integer tableId;

    @TableField(exist = false)
    private String tableName;

    private String columnName;
    private String physicalColumnDescription;
    private String typeName;
    private Boolean primaryKey;
    private String indexInfo;
    private String columnDescription;
    private ColumnSemanticType semanticType;
    private Boolean isVisible;
    private Boolean physicalStatus;
}
