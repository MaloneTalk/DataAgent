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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.entity.DomainInfo;
import io.github.malonetalk.model.bo.DomainPromptResponse;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.dto.DomainCreateRequest;
import io.github.malonetalk.model.dto.DomainPageQuery;
import io.github.malonetalk.model.dto.DomainUpdateRequest;
import java.util.List;

/** 业务领域业务契约；实现与事务边界位于 impl 包。 */
public interface DomainService {

    /** 按条件分页读取业务领域。 */
    PageResponse<DomainInfo> getDomainPage(DomainPageQuery query);

    /** 按 ID 查询记录，返回约定的业务数据。 */
    DomainInfo findById(Integer id);

    /** 校验业务输入并创建业务领域记录。 */
    DomainInfo create(DomainCreateRequest request);

    /** 校验业务约束并更新业务领域记录。 */
    DomainInfo update(Integer id, DomainUpdateRequest request);

    /** 检查关联约束后删除业务领域记录。 */
    void delete(Integer id);

    /** 读取可用的业务领域名称。 */
    List<String> listDomainNames();

    /** 读取供分析提示使用的领域名称与描述。 */
    List<DomainPromptResponse> listDomainPrompts();
}
