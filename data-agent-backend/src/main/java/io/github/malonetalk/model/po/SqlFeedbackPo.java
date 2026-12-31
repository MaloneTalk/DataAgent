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
import io.github.malonetalk.enums.SqlFeedbackVote;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 只保存反馈和证据引用，删除回答证据时级联清除。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sql_feedback")
public class SqlFeedbackPo extends BasePo {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String sessionId;
    private String answerId;
    private String callId;
    private Integer userId;
    private SqlFeedbackVote vote;
}
