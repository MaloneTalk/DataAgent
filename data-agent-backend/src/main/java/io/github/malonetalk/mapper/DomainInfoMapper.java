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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.dto.DomainPageQuery;
import io.github.malonetalk.model.po.DomainInfo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DomainInfoMapper extends AuditableMapper<DomainInfo> {

    default List<DomainInfo> selectAll() {
        return selectList(
                Wrappers.<DomainInfo>lambdaQuery()
                        .orderByAsc(DomainInfo::getName, DomainInfo::getId));
    }

    default IPage<DomainInfo> selectPage(
            IPage<DomainInfo> page, DomainPageQuery query, boolean sortDescending) {
        return selectPage(
                page,
                Wrappers.<DomainInfo>lambdaQuery()
                        .apply(
                                query.keyword() != null && !query.keyword().isEmpty(),
                                "LOWER(name) LIKE CONCAT('%', LOWER({0}), '%')",
                                query.keyword())
                        .orderBy(true, !sortDescending, DomainInfo::getName, DomainInfo::getId));
    }

    default DomainInfo selectByIdForUpdate(Integer id) {
        return selectOne(
                Wrappers.<DomainInfo>lambdaQuery()
                        .eq(DomainInfo::getId, id)
                        .last("LIMIT 1 FOR UPDATE"));
    }

    default DomainInfo selectByName(String name) {
        return selectOne(
                Wrappers.<DomainInfo>lambdaQuery()
                        .apply("LOWER(name) = LOWER({0})", name)
                        .last("LIMIT 1"));
    }
}
