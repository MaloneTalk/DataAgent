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
import io.github.malonetalk.model.po.ThirdPartyAuthProviderPo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ThirdPartyAuthProviderMapper extends AuditableMapper<ThirdPartyAuthProviderPo> {

    default List<ThirdPartyAuthProviderPo> selectAllOrdered() {
        return selectList(
                Wrappers.<ThirdPartyAuthProviderPo>lambdaQuery()
                        .orderByDesc(ThirdPartyAuthProviderPo::getCreateTime));
    }

    default List<ThirdPartyAuthProviderPo> selectEnabled() {
        return selectList(
                Wrappers.<ThirdPartyAuthProviderPo>lambdaQuery()
                        .eq(ThirdPartyAuthProviderPo::getStatus, Status.ACTIVE.getCode())
                        .orderByDesc(ThirdPartyAuthProviderPo::getCreateTime));
    }

    default ThirdPartyAuthProviderPo selectByCode(String code) {
        return selectOne(
                Wrappers.<ThirdPartyAuthProviderPo>lambdaQuery()
                        .eq(ThirdPartyAuthProviderPo::getCode, code));
    }

    /** 绑定事务内锁定平台配置行，串行化同一平台的绑定/解绑检查。 */
    default ThirdPartyAuthProviderPo lockByCode(String code) {
        return selectOne(
                Wrappers.<ThirdPartyAuthProviderPo>lambdaQuery()
                        .eq(ThirdPartyAuthProviderPo::getCode, code)
                        .last("FOR UPDATE"));
    }
}
