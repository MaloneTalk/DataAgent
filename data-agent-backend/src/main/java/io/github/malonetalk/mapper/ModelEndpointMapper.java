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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.po.ModelEndpointPo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ModelEndpointMapper extends AuditableMapper<ModelEndpointPo> {

    /** 查询全部接入点，按创建时间倒序供管理列表展示。 */
    default List<ModelEndpointPo> selectAllOrdered() {
        return selectList(
                Wrappers.<ModelEndpointPo>lambdaQuery()
                        .orderByDesc(ModelEndpointPo::getCreateTime));
    }

    /** 查询启用接入点，供普通用户创建私有配置和选择模型。 */
    default List<ModelEndpointPo> selectEnabled() {
        return selectList(
                Wrappers.<ModelEndpointPo>lambdaQuery()
                        .eq(ModelEndpointPo::getStatus, Status.ACTIVE.getCode())
                        .orderByDesc(ModelEndpointPo::getCreateTime));
    }

    /** 按名称查询接入点，用于唯一性校验。 */
    default ModelEndpointPo selectByName(String name) {
        return selectOne(
                Wrappers.<ModelEndpointPo>lambdaQuery().eq(ModelEndpointPo::getName, name));
    }
}
