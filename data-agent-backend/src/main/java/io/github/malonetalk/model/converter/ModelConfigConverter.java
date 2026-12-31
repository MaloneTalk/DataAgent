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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AvailableModelBo;
import io.github.malonetalk.model.bo.ModelConfigItemBo;
import io.github.malonetalk.model.bo.ModelTestResultBo;
import io.github.malonetalk.model.po.ModelConfigPo;
import io.github.malonetalk.model.po.ModelEndpointPo;
import io.github.malonetalk.model.vo.AvailableModelVo;
import io.github.malonetalk.model.vo.ModelConfigResponse;
import io.github.malonetalk.model.vo.ModelEndpointOptionVo;
import io.github.malonetalk.model.vo.ModelEndpointResponse;
import io.github.malonetalk.model.vo.ModelProviderVo;
import io.github.malonetalk.model.vo.ModelTestResultVo;
import io.github.malonetalk.spi.model.ModelConfigBo;
import io.github.malonetalk.spi.model.ModelProviderDescriptorBo;
import io.github.malonetalk.utils.CredentialEncryptor;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 模型配置与接入点的字段组装；只做结构转换和密钥存在性判断，不访问服务或 Mapper。 */
@Component
@RequiredArgsConstructor
public class ModelConfigConverter {

    private final CredentialEncryptor encryption;

    public ModelEndpointResponse toEndpointResponse(ModelEndpointPo po) {
        return new ModelEndpointResponse(
                po.getId(),
                po.getName(),
                po.getProvider(),
                po.getBaseUrl(),
                po.getStatus(),
                po.getDescription(),
                po.getCreateTime(),
                po.getUpdateTime());
    }

    public ModelEndpointOptionVo toEndpointOption(ModelEndpointPo po) {
        return new ModelEndpointOptionVo(
                po.getId(), po.getName(), po.getProvider(), po.getBaseUrl());
    }

    public ModelConfigItemBo toItemBo(ModelConfigPo po, ModelEndpointPo endpoint) {
        return new ModelConfigItemBo(
                po.getId(),
                po.getName(),
                po.getEndpointId(),
                endpoint == null ? null : endpoint.getName(),
                endpoint == null ? null : endpoint.getProvider(),
                endpoint == null ? null : endpoint.getBaseUrl(),
                po.getModelName(),
                StringUtils.hasText(po.getApiKey()),
                po.getThinkingEnabled(),
                po.getStatus(),
                po.getDescription(),
                po.getCreateTime(),
                po.getUpdateTime());
    }

    public ModelConfigResponse toConfigResponse(ModelConfigItemBo bo) {
        return new ModelConfigResponse(
                bo.id(),
                bo.name(),
                bo.endpointId(),
                bo.endpointName(),
                bo.provider(),
                bo.baseUrl(),
                bo.modelName(),
                bo.hasApiKey(),
                bo.thinkingEnabled(),
                bo.status(),
                bo.description(),
                bo.createTime(),
                bo.updateTime());
    }

    public ModelConfigBo toConfigBo(ModelConfigPo config, ModelEndpointPo endpoint) {
        return ModelConfigBo.builder()
                .provider(endpoint.getProvider())
                .modelName(config.getModelName())
                .baseUrl(endpoint.getBaseUrl())
                // apiKey 库中为密文，交给模型调用前还原为明文。
                .apiKey(encryption.decrypt(config.getApiKey(), ErrorType.MODEL_API_KEY_INVALID))
                .thinkingEnabled(config.getThinkingEnabled())
                .build();
    }

    public AvailableModelBo toAvailableBo(ModelConfigPo config, ModelEndpointPo endpoint) {
        return new AvailableModelBo(
                config.getId(),
                config.getName(),
                endpoint.getProvider(),
                config.getModelName(),
                Objects.equals(config.getOwnerUserId(), 0));
    }

    public AvailableModelVo toAvailableVo(AvailableModelBo bo) {
        return new AvailableModelVo(bo.id(), bo.name(), bo.provider(), bo.modelName(), bo.shared());
    }

    public ModelProviderVo toProviderVo(ModelProviderDescriptorBo bo) {
        return new ModelProviderVo(
                bo.provider(), bo.requiresApiKey(), bo.supportsBaseUrl(), bo.supportsThinking());
    }

    public ModelTestResultVo toTestResultVo(ModelTestResultBo bo) {
        return new ModelTestResultVo(bo.success(), bo.message(), bo.latencyMs());
    }
}
