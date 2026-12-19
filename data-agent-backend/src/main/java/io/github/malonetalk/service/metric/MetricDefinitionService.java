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
package io.github.malonetalk.service.metric;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.MetricInfoPo;
import java.util.List;
import java.util.Map;

/** 指标依赖解析、权限校验与定义有效性检查。 */
public interface MetricDefinitionService {

    /** 解析指标定义依赖闭包，并按当前用户数据权限检查来源表和字段。 */
    MetricResolutionBo resolveAuthorized(
            Integer datasourceId, String metricKey, UserContextBo user);

    /**
     * 在同一份定义快照中按顺序解析全部指标，任一失败则拒绝整批执行。
     * @param datasourceId 待查询的数据源
     * @param metricKeys 已确认的指标标识
     * @param scope 为当前调用者和该数据源加载的查询权限范围，仅在本次编译中复用
     */
    MetricResolutionBo.Batch resolveAuthorizedBatch(
            Integer datasourceId, List<String> metricKeys, DataPermissionScopeBo scope);

    /** 按目录顺序返回来源及依赖可读的指标，跳过失效口径，不生成澄清版本。 */
    List<MetricInfoBo> readableMetrics(
            Integer datasourceId, List<String> metricKeys, UserContextBo user);

    /** 按请求顺序返回仍可访问的候选及定义版本，供澄清选择和后续版本校验使用。 */
    Map<MetricChoiceBo, MetricInfoBo> availableChoices(
            Integer datasourceId, List<String> metricKeys, UserContextBo user);

    /** 校验传入用户对指标来源表列的权限，返回依赖图及该用户可见的直接使用方；指标不存在时拒绝查询。 */
    MetricDependencyGraphBo graph(Integer metricId, UserContextBo user);

    /** 在调用方持有数据源写锁时，按传入用户权限校验待保存定义及受影响的依赖，返回解析结果，不写入指标记录。 */
    MetricResolutionBo validateMetric(MetricInfoPo candidate, UserContextBo user);

    /** 检查指标是否仍被其他派生定义引用；存在引用时拒绝删除。 */
    void requireUnreferenced(MetricInfoPo metric);
}
