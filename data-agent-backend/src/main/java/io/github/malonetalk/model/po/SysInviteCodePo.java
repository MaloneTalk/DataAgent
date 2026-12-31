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
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 注册邀请码：按角色限制使用次数和有效期，使用明文编码供管理员查看和分发。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_invite_code")
public class SysInviteCodePo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String code;
    private Integer roleId;
    private Integer maxUses;
    private Integer usedCount;
    private LocalDateTime expireTime;
    private Integer status;
}
