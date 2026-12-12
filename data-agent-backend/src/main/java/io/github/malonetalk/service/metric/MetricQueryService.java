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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.dto.MetricQueryDto;
import java.util.Optional;

/** 指标口径检索、详情与分页读取。 */
public interface MetricQueryService {

    /** 按明确 key 或自然语言提示检索指标口径；明确 key 未命中时不退化为模糊匹配。 */
    MetricLookupBo lookupCaliber(
            Integer datasourceId, Optional<String> metricKey, Optional<String> hint);

    /** 读取指定指标的业务定义，不存在时报告错误。 */
    MetricInfoBo getById(Integer id);

    /** 按查询条件分页读取指标业务定义，不执行定义修改或依赖校验。 */
    IPage<MetricInfoBo> page(MetricQueryDto dto);
}
