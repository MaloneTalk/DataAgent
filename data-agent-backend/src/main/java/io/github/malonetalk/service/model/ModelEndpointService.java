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
package io.github.malonetalk.service.model;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.dto.ModelEndpointRequest;
import io.github.malonetalk.model.po.ModelEndpointPo;
import java.util.List;

/** 管理员维护模型接入点白名单的业务契约；普通用户只能读取启用项。 */
public interface ModelEndpointService {

    /** 查询全部接入点，供拥有全局模型查看权限的用户管理。 */
    List<ModelEndpointPo> findAll();

    /** 查询已启用的接入点，供普通用户创建私有模型配置时选择；不暴露停用项。 */
    List<ModelEndpointPo> findEnabled();

    /** 按 ID 读取接入点；不存在时抛出资源不存在异常。 */
    ModelEndpointPo requireById(Integer id);

    /** 按 ID 读取启用接入点；停用、删除或不存在时抛出不可用错误。 */
    ModelEndpointPo requireEnabled(Integer id);

    /** 校验 Provider 和 baseUrl 合法且名称唯一后创建接入点，初始状态为启用。 */
    ModelEndpointPo create(ModelEndpointRequest request);

    /** 更新接入点名称、Provider、baseUrl 和描述，保留既有启停状态；已被模型配置引用时仍允许改配置。 */
    ModelEndpointPo update(Integer id, ModelEndpointRequest request);

    /** 删除未被任何模型配置引用的接入点；存在引用或以当前状态不可删除时抛出冲突错误。 */
    void deleteById(Integer id);

    /** 启用或停用接入点；停用后引用它的模型配置不再可用于创建会话和对话。 */
    void updateStatus(Integer id, Status status);
}
