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
import io.github.malonetalk.model.po.SysUserIdentityPo;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysUserIdentityMapper extends AuditableMapper<SysUserIdentityPo> {

    default SysUserIdentityPo selectByExternalIdentity(String provider, String externalUserId) {
        return selectOne(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .eq(SysUserIdentityPo::getProvider, provider)
                        .eq(SysUserIdentityPo::getExternalUserId, externalUserId));
    }

    default SysUserIdentityPo selectByUserAndProvider(Integer userId, String provider) {
        return selectOne(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .eq(SysUserIdentityPo::getUserId, userId)
                        .eq(SysUserIdentityPo::getProvider, provider));
    }

    default List<SysUserIdentityPo> selectByUserId(Integer userId) {
        return selectList(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .eq(SysUserIdentityPo::getUserId, userId)
                        .orderByAsc(SysUserIdentityPo::getId));
    }

    default long countByProvider(String provider) {
        return selectCount(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .eq(SysUserIdentityPo::getProvider, provider));
    }

    default List<SysUserIdentityPo> selectByProvider(String provider) {
        return selectList(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .eq(SysUserIdentityPo::getProvider, provider)
                        .orderByAsc(SysUserIdentityPo::getId));
    }

    default List<SysUserIdentityPo> selectByUserIds(Collection<Integer> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return selectList(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .in(SysUserIdentityPo::getUserId, userIds)
                        .orderByAsc(SysUserIdentityPo::getId));
    }
}
