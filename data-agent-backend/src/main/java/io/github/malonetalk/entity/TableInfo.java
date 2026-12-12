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

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.github.malonetalk.model.po.BasePo;
import java.util.List;
import java.util.Optional;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(
        value = "table_info",
        autoResultMap = true,
        excludeProperty = {"creatorId", "updaterId", "isDeleted"})
public class TableInfo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String tableName;
    private String objectType;
    private String physicalTableDescription;
    private String tableDescription;
    private String dataGranularity;

    @TableField(
            value = "business_key_columns_json",
            typeHandler = JacksonTypeHandler.class,
            updateStrategy = FieldStrategy.NEVER)
    private List<String> businessKeyColumns;

    private String domain;
    private Integer datasourceId;
    private Boolean isVisible;
    private Boolean physicalStatus;

    public List<String> getBusinessKeyColumns() {
        return Optional.ofNullable(businessKeyColumns).orElseGet(List::of);
    }
}
