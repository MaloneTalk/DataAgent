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

    /** 按请求顺序返回仍可访问的候选及定义版本，供澄清选择和后续版本校验使用。 */
    Map<MetricChoiceBo, MetricInfoBo> availableChoices(
            Integer datasourceId, List<String> metricKeys, UserContextBo user);

    /** 读取指标定义依赖图及当前用户可见的直接使用方。 */
    MetricDependencyGraphBo graph(Integer metricId);

    /** 在调用方持有数据源写锁时校验待保存定义及受影响的依赖，不写入指标记录。 */
    MetricResolutionBo validateMetric(MetricInfoPo candidate);

    /** 检查指标是否仍被其他派生定义引用；存在引用时拒绝删除。 */
    void requireUnreferenced(MetricInfoPo metric);
}
