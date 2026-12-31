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

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(
        value = "answer_provenance",
        autoResultMap = true,
        excludeProperty = {"creatorId", "createTime", "updaterId", "updateTime", "isDeleted"})
public class AnswerProvenancePo extends BasePo {

    @TableId(type = IdType.INPUT)
    private String answerId;

    private String sessionId;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String datasourcesJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sqlExecutionsJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String metricReferencesJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String pythonExecutionsJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String tablesJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String warningsJson;
}
