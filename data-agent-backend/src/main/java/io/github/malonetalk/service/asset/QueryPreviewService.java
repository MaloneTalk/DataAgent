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
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;

/** Publishes a bounded query result and returns its public preview. */
public interface QueryPreviewService {
    /**
     * 对已选定数据源执行表列授权和 JOIN 校验，按配置的行数、字节上限保存结果快照。
     * 返回 Result ID、前 100 行预览和统计；公开元数据不包含授权列清单，截断结果仍标记并保存。
     * 调用方须先确认数据源属于当前工具上下文，并完成指标口径澄清。
     * @param metricReferences 本次实际执行的指标及版本，仅保存在私有快照中，普通查询传空列表
     */
    ToolResultBo preview(
            DatasourcePo datasource,
            String sql,
            ToolCallContext context,
            List<MetricUse> metricReferences);
}
