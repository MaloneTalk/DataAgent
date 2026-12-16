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
package io.github.malonetalk.spi.model;

import io.agentscope.core.model.Model;
import io.github.malonetalk.model.bo.ModelConfigBo;
import io.github.malonetalk.model.bo.ModelProviderDescriptorBo;
import java.util.List;

/** 模型工厂跨层契约：按配置创建模型并暴露已注册 Provider 的能力信息。 */
public interface ModelFactory {

    /** 按运行时配置创建模型；提供商标识为空或未注册时抛出业务异常。 */
    Model getInstance(ModelConfigBo config);

    /** 返回已注册 Provider 的能力描述，不包含任何凭证。 */
    List<ModelProviderDescriptorBo> providers();
}
