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

/** CLI/外部 Agent 浏览器验证会话；状态保存在数据库以支持多实例轮询。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("second_factor_verification")
public class SecondFactorVerificationPo extends BasePo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String verificationId;
    private Integer userId;
    private Long patId;
    private String pollSecretHash;
    private String userCode;
    private String status;
    private LocalDateTime expiresAt;
    private LocalDateTime approvedAt;
    private LocalDateTime consumedAt;
}
