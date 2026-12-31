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

import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.MetricCreateDto;
import io.github.malonetalk.model.dto.MetricUpdateDto;

/** 指标定义的事务写入能力。 */
public interface MetricService {

    /** 在数据源写锁内规范化指标定义，按传入用户校验来源表列权限及 CSV 引用就绪状态，保存并返回新指标。 */
    MetricInfoBo create(MetricCreateDto dto, UserContextBo user);

    /** 取得数据源锁并重读指标，按传入用户权限校验新定义及依赖后原子保存修改，返回更新后的指标。 */
    MetricInfoBo update(Integer id, MetricUpdateDto dto, UserContextBo user);

    /**
     * 在数据源写锁内确认没有派生指标引用后删除指定指标。
     * @param id 待删除的指标 ID
     * @param userId 已通过删除权限校验的操作人 ID，用于记录提交结果
     */
    void delete(Integer id, Integer userId);
}
