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
import io.github.malonetalk.model.po.ModelConfigPo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ModelConfigMapper extends AuditableMapper<ModelConfigPo> {

    default List<ModelConfigPo> selectSharedOrdered() {
        return selectList(
                Wrappers.<ModelConfigPo>lambdaQuery()
                        .eq(ModelConfigPo::getOwnerUserId, 0)
                        .orderByDesc(ModelConfigPo::getCreateTime));
    }

    default List<ModelConfigPo> selectByOwnerOrdered(int ownerUserId) {
        return selectList(
                Wrappers.<ModelConfigPo>lambdaQuery()
                        .eq(ModelConfigPo::getOwnerUserId, ownerUserId)
                        .orderByDesc(ModelConfigPo::getCreateTime));
    }

    /** 查询指定用户可用配置：启用的共享配置和启用的私有配置，接入点状态由 Service 二次校验。 */
    default List<ModelConfigPo> selectAvailable(int ownerUserId) {
        return selectList(
                Wrappers.<ModelConfigPo>lambdaQuery()
                        .eq(ModelConfigPo::getStatus, Status.ACTIVE.getCode())
                        .and(
                                wrapper ->
                                        wrapper.eq(ModelConfigPo::getOwnerUserId, 0)
                                                .or()
                                                .eq(ModelConfigPo::getOwnerUserId, ownerUserId))
                        .orderByDesc(ModelConfigPo::getCreateTime));
    }

    default ModelConfigPo selectByOwnerAndName(int ownerUserId, String name) {
        return selectOne(
                Wrappers.<ModelConfigPo>lambdaQuery()
                        .eq(ModelConfigPo::getOwnerUserId, ownerUserId)
                        .eq(ModelConfigPo::getName, name));
    }

    default long countByEndpointId(Integer endpointId) {
        return selectCount(
                Wrappers.<ModelConfigPo>lambdaQuery().eq(ModelConfigPo::getEndpointId, endpointId));
    }
}
