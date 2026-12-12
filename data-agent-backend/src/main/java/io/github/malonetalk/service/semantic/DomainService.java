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

import io.github.malonetalk.model.bo.DomainPromptResponse;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.dto.DomainCreateRequest;
import io.github.malonetalk.model.dto.DomainPageQuery;
import io.github.malonetalk.model.dto.DomainUpdateRequest;
import io.github.malonetalk.model.po.DomainInfo;
import java.util.List;

/** 业务领域业务契约；实现与事务边界位于 impl 包。 */
public interface DomainService {

    /** 按关键字和排序条件分页读取业务领域；返回领域条目及分页总数。 */
    PageResponse<DomainInfo> getDomainPage(DomainPageQuery query);

    /** 读取指定业务领域；记录不存在时返回 null，由 HTTP 入口转换为资源不存在响应。 */
    DomainInfo findById(Integer id);

    /** 规范化领域名称并检查重名后创建领域，返回已保存的名称、描述和审计信息。 */
    DomainInfo create(DomainCreateRequest request);

    /** 更新领域名称和描述；禁止改名为保留名称或修改默认领域名称，改名时同步关联表的领域。 */
    DomainInfo update(Integer id, DomainUpdateRequest request);

    /** 删除未被表语义引用的业务领域；默认领域、仍有引用或不存在的领域均拒绝删除。 */
    void delete(Integer id);

    /** 读取已配置领域名称，去重并按忽略大小写的顺序排序，供领域选择器使用。 */
    List<String> listDomainNames();

    /** 读取供分析提示使用的领域名称与描述。 */
    List<DomainPromptResponse> listDomainPrompts();
}
