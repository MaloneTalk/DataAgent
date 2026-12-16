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

/** 单一模型提供商适配契约；实现由 Spring 注册，供 Agent 装配和配置测试共用。 */
public interface ModelProvider {

    /** 稳定提供商标识，前后端与配置持久化共同使用。 */
    String provider();

    /** 该提供商是否必须配置 API Key。 */
    default boolean requiresApiKey() {
        return true;
    }

    /** 该提供商是否支持自定义接入地址。 */
    default boolean supportsBaseUrl() {
        return true;
    }

    /** 该提供商是否支持思考开关。 */
    default boolean supportsThinking() {
        return false;
    }

    /** 按运行时配置创建 SDK 模型实例。 */
    Model createModel(ModelConfigBo config);
}
