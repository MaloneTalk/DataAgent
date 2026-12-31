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

import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.po.DatasourcePo;

public interface MetricExecutionService {
    /**
     * 解析并执行已配置指标，按会话保存结果快照。
     * @param datasource 当前会话已授权的数据源
     * @param request 指标、维度、时间和附加筛选
     * @param context 当前调用者、会话及取消句柄
     * @return 有界预览、指标证据与结果引用
     */
    ToolResultBo execute(
            DatasourcePo datasource, MetricExecutionRequestBo request, ToolCallContext context);
}
