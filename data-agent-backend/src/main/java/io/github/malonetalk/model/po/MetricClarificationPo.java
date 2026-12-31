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
import lombok.Data;
import lombok.EqualsAndHashCode;

/** One outstanding metric choice per user/session, independent of model memory. */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("metric_clarification")
public class MetricClarificationPo extends BasePo {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer userId;
    private String sessionId;
    private Integer datasourceId;
    private String candidatesJson;
    private String resolvedMetricsJson;
    private String confirmedMetricKey;
    private String questionToolCallId;
}
