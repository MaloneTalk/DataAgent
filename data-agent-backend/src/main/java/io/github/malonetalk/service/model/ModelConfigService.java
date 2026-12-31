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
import io.github.malonetalk.model.bo.AvailableModelBo;
import io.github.malonetalk.model.bo.ModelConfigItemBo;
import io.github.malonetalk.model.bo.ModelTestResultBo;
import io.github.malonetalk.model.dto.ModelConfigRequest;
import io.github.malonetalk.model.dto.ModelConfigTestRequest;
import io.github.malonetalk.spi.model.ModelConfigBo;
import java.util.List;

/** 模型配置业务契约；区分全局共享配置和当前用户私有配置，并解析会话实际使用的模型。 */
public interface ModelConfigService {

    /** 查询全部全局共享模型配置，供拥有全局模型查看权限的用户管理。 */
    List<ModelConfigItemBo> listShared();

    /** 读取指定共享配置的管理视图；不存在、已删除或属于私有配置时返回资源不存在。 */
    ModelConfigItemBo requireSharedById(Integer id);

    /** 使用启用接入点创建共享配置；API Key 按 Provider 要求校验，初始状态为启用。 */
    ModelConfigItemBo createShared(ModelConfigRequest request);

    /** 更新共享配置并保留原启停状态；API Key 留空时沿用已保存值。 */
    ModelConfigItemBo updateShared(Integer id, ModelConfigRequest request);

    /** 删除共享配置；已有会话对它的引用在后续对话时按模型不可用处理。 */
    void deleteShared(Integer id);

    /** 切换共享配置的启用状态；只有启用配置可用于新建会话。 */
    void updateSharedStatus(Integer id, Status status);

    /** 测试共享草稿或已保存共享配置的连接，不保存配置也不返回密钥。 */
    ModelTestResultBo testShared(ModelConfigTestRequest request);

    /** 查询当前用户的私有模型配置，不返回其他用户配置。 */
    List<ModelConfigItemBo> listMine(int userId);

    /** 使用启用接入点创建当前用户的私有配置；不接收 baseUrl 字段。 */
    ModelConfigItemBo createMine(int userId, ModelConfigRequest request);

    /** 更新属于当前用户的私有配置，API Key 留空时沿用已保存值。 */
    ModelConfigItemBo updateMine(int userId, Integer id, ModelConfigRequest request);

    /** 删除属于当前用户的私有配置；非本人记录按资源不存在处理。 */
    void deleteMine(int userId, Integer id);

    /** 切换当前用户私有配置的启用状态；非本人记录按资源不存在处理。 */
    void updateMineStatus(int userId, Integer id, Status status);

    /** 测试当前用户的私有草稿或已保存配置；只能使用启用的管理员接入点和本人配置。 */
    ModelTestResultBo testMine(int userId, ModelConfigTestRequest request);

    /** 返回当前用户可用的模型：启用的共享配置和本人启用的私有配置，均要求接入点启用。 */
    List<AvailableModelBo> listAvailable(int userId);

    /**
     * 解析并校验当前用户在会话中选中的模型配置，组装运行时配置。
     *
     * @param userId 当前会话所属用户，用于校验共享或私有归属
     * @param modelConfigId 会话绑定的模型配置 ID；为空表示老会话未绑定模型
     * @throws io.github.malonetalk.exception.BusinessException 配置缺失、停用、无权使用或接入点不可用时抛出
     */
    ModelConfigBo requireUsableConfig(int userId, Integer modelConfigId);
}
