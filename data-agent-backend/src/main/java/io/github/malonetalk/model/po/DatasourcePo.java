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

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("datasource")
public class DatasourcePo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Integer id;

    // 仅指标写事务维护，普通数据源编辑不能覆盖索引版本。
    @TableField(select = false, updateStrategy = FieldStrategy.NEVER)
    private Long metricSearchVersion;

    private String name;
    private String type;
    private Integer driverId;
    private String sourceType;
    private String host;
    private Integer port;
    private String databaseName;
    private String schemaName;
    private String username;
    private String password;
    private String connectionUrl;
    private String status;
    private String testStatus;
    private String description;
}
