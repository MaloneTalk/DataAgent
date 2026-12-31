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
package io.github.malonetalk.model.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 角色功能权限变更快照。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "role_capability_log", autoResultMap = true)
public class RoleCapabilityLogPo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer roleId;
    private String operatorName;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> beforeCodes;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> afterCodes;
}
