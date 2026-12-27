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
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.MetricQueryDto;
import java.util.Optional;

/** 指标口径检索、详情与分页读取。 */
public interface MetricQueryService {

    /**
     * 浏览当前用户有权访问的指标摘要，不改变会话澄清状态。
     * @param datasourceId 当前会话内的数据源
     * @param context 当前调用者与会话数据源范围
     * @param page 从 1 开始的目录页码，省略时默认首页
     * @param cursor 上一页返回的最后一个可读指标 key，续查时省略 page
     * @return 本页可见摘要和翻页信息
     */
    ToolResultBo catalog(
            Integer datasourceId,
            ToolCallContext context,
            Optional<Integer> page,
            Optional<String> cursor);

    /**
     * 仅在可读指标中决定命中、歧义和建议，独立指标可一次命中多个。
     * @param datasourceId 当前会话可用的数据源
     * @param metricKey 数据源内精确匹配的 key，优先于提示且不回退到模糊匹配
     * @param hint 名称、别名、key 或问题，最多 4096 个字符
     * @param user 当前调用者
     * @param includeDimensions 当前调用者是否可读取来源表的维度提示
     * @return 命中定义、待澄清候选或未命中的相关建议
     */
    MetricLookupBo lookupCaliber(
            Integer datasourceId,
            Optional<String> metricKey,
            Optional<String> hint,
            UserContextBo user,
            boolean includeDimensions);

    /**
     * 读取当前事务快照中的检索版本，供同一数据源的检索和澄清复核使用。
     * @param datasourceId 已获授权的数据源
     * @return 当前检索版本，数据源不存在时为空
     */
    Optional<Long> searchVersion(Integer datasourceId);

    /** 读取指定指标的业务定义，不存在时报告错误。 */
    MetricInfoBo getById(Integer id);

    /** 按查询条件分页读取指标业务定义，不执行定义修改或依赖校验。 */
    IPage<MetricInfoBo> page(MetricQueryDto dto);
}
