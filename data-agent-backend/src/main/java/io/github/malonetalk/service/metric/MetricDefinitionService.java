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
package io.github.malonetalk.service.metric;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.MetricInfoPo;
import java.util.List;
import java.util.Optional;

/** 指标依赖解析、权限校验与定义有效性检查。 */
public interface MetricDefinitionService {

    /**
     * 使用当前数据源的权限范围精确读取指标闭包，未找到返回空，重复或无权访问时拒绝。
     * @param includeDimensions 仅在返回口径且有表结构读取权限时附带维度提示
     */
    Optional<MetricResolutionBo> findAuthorized(
            Integer datasourceId,
            String metricKey,
            DataPermissionScopeBo scope,
            boolean includeDimensions);

    /**
     * 在同一份定义快照中按顺序解析全部指标，任一失败则拒绝整批执行。
     * @param datasourceId 待查询的数据源
     * @param metricKeys 已确认的指标标识
     * @param scope 为当前调用者和该数据源加载的查询权限范围，仅在本次编译中复用
     */
    MetricResolutionBo.Batch resolveAuthorizedBatch(
            Integer datasourceId, List<String> metricKeys, DataPermissionScopeBo scope);

    /**
     * 按请求顺序返回已绑定来源且所有依赖可读的口径，跳过失效定义。
     * @param scope 当前用户在该数据源的权限范围，同一次查询的候选批次共用
     * @param includeDimensions 仅在返回口径且有表结构读取权限时附带维度提示
     */
    List<MetricResolutionBo> readableDefinitions(
            Integer datasourceId,
            List<String> metricKeys,
            DataPermissionScopeBo scope,
            boolean includeDimensions);

    /** 校验传入用户对指标来源表列的权限，返回依赖图及该用户可见的直接使用方；指标不存在时拒绝查询。 */
    MetricDependencyGraphBo graph(Integer metricId, UserContextBo user);

    /** 在调用方持有数据源写锁时，按传入用户权限校验待保存定义及受影响的依赖，返回解析结果，不写入指标记录。 */
    MetricResolutionBo validateMetric(MetricInfoPo candidate, UserContextBo user);

    /** 检查指标是否仍被其他派生定义引用；存在引用时拒绝删除。 */
    void requireUnreferenced(MetricInfoPo metric);
}
