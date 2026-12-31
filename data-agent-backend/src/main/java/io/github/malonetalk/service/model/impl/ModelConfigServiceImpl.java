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
package io.github.malonetalk.service.model.impl;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.ModelConfigMapper;
import io.github.malonetalk.model.bo.AvailableModelBo;
import io.github.malonetalk.model.bo.ModelConfigItemBo;
import io.github.malonetalk.model.bo.ModelTestResultBo;
import io.github.malonetalk.model.converter.ModelConfigConverter;
import io.github.malonetalk.model.dto.ModelConfigRequest;
import io.github.malonetalk.model.dto.ModelConfigTestRequest;
import io.github.malonetalk.model.po.ModelConfigPo;
import io.github.malonetalk.model.po.ModelEndpointPo;
import io.github.malonetalk.service.model.ModelConfigService;
import io.github.malonetalk.service.model.ModelEndpointService;
import io.github.malonetalk.spi.model.ModelConfigBo;
import io.github.malonetalk.spi.model.ModelFactory;
import io.github.malonetalk.spi.model.ModelProviderDescriptorBo;
import io.github.malonetalk.utils.CredentialEncryptor;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 模型配置管理：共享配置和私有配置使用相同字段规则，通过所有权和作用域隔离访问。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelConfigServiceImpl implements ModelConfigService {
    private static final int SHARED_OWNER_ID = 0;

    private final ModelConfigMapper configMapper;
    private final ModelEndpointService endpointService;
    private final ModelFactory modelFactory;
    private final ModelConfigConverter converter;
    private final ModelConnectionTester connectionTester;
    private final CredentialEncryptor encryption;

    @Override
    public List<ModelConfigItemBo> listShared() {
        return toItems(configMapper.selectSharedOrdered());
    }

    @Override
    public ModelConfigItemBo requireSharedById(Integer id) {
        ModelConfigPo po = requireScoped(id, SHARED_OWNER_ID);
        return toItem(po);
    }

    @Transactional
    @Override
    public ModelConfigItemBo createShared(ModelConfigRequest request) {
        return create(SHARED_OWNER_ID, request);
    }

    @Transactional
    @Override
    public ModelConfigItemBo updateShared(Integer id, ModelConfigRequest request) {
        return update(SHARED_OWNER_ID, id, request);
    }

    @Transactional
    @Override
    public void deleteShared(Integer id) {
        delete(SHARED_OWNER_ID, id);
    }

    @Transactional
    @Override
    public void updateSharedStatus(Integer id, Status status) {
        updateStatus(SHARED_OWNER_ID, id, status);
    }

    @Override
    public ModelTestResultBo testShared(ModelConfigTestRequest request) {
        return test(SHARED_OWNER_ID, request);
    }

    @Override
    public List<ModelConfigItemBo> listMine(int userId) {
        return toItems(configMapper.selectByOwnerOrdered(userId));
    }

    @Transactional
    @Override
    public ModelConfigItemBo createMine(int userId, ModelConfigRequest request) {
        return create(userId, request);
    }

    @Transactional
    @Override
    public ModelConfigItemBo updateMine(int userId, Integer id, ModelConfigRequest request) {
        return update(userId, id, request);
    }

    @Transactional
    @Override
    public void deleteMine(int userId, Integer id) {
        delete(userId, id);
    }

    @Transactional
    @Override
    public void updateMineStatus(int userId, Integer id, Status status) {
        updateStatus(userId, id, status);
    }

    @Override
    public ModelTestResultBo testMine(int userId, ModelConfigTestRequest request) {
        return test(userId, request);
    }

    @Override
    public List<AvailableModelBo> listAvailable(int userId) {
        Map<Integer, ModelEndpointPo> endpoints = endpointMap();
        Set<String> providers = supportedProviders();
        return configMapper.selectAvailable(userId).stream()
                .filter(
                        config -> {
                            ModelEndpointPo endpoint = endpoints.get(config.getEndpointId());
                            return endpoint != null
                                    && Status.ACTIVE.getCode().equals(endpoint.getStatus())
                                    && providers.contains(endpoint.getProvider());
                        })
                .map(
                        config ->
                                converter.toAvailableBo(
                                        config, endpoints.get(config.getEndpointId())))
                .toList();
    }

    @Override
    public ModelConfigBo requireUsableConfig(int userId, Integer modelConfigId) {
        if (modelConfigId == null) {
            throw modelUnavailable(
                    ErrorType.MODEL_NOT_CONFIGURED,
                    "Session has no model configuration; create a new session.");
        }
        ModelConfigPo config = configMapper.selectById(modelConfigId);
        if (config == null
                || !Status.ACTIVE.getCode().equals(config.getStatus())
                || (!Objects.equals(config.getOwnerUserId(), SHARED_OWNER_ID)
                        && !Objects.equals(config.getOwnerUserId(), userId))) {
            throw modelUnavailable(
                    ErrorType.BOUND_MODEL_UNAVAILABLE,
                    "The model configuration bound to this session is unavailable.");
        }
        ModelEndpointPo endpoint;
        try {
            endpoint = endpointService.requireEnabled(config.getEndpointId());
        } catch (BusinessException exception) {
            throw modelUnavailable(
                    ErrorType.BOUND_MODEL_UNAVAILABLE,
                    "The model endpoint bound to this session is unavailable.");
        }
        if (!supportedProviders().contains(endpoint.getProvider())) {
            throw modelUnavailable(
                    ErrorType.BOUND_MODEL_UNAVAILABLE,
                    "The model provider bound to this session is unavailable.");
        }
        return converter.toConfigBo(config, endpoint);
    }

    private ModelConfigItemBo create(int ownerUserId, ModelConfigRequest request) {
        ModelEndpointPo endpoint = endpointService.requireEnabled(request.endpointId());
        requireUniqueName(ownerUserId, request.name().strip(), Optional.empty());
        String apiKey = trimToNull(request.apiKey());
        validateApiKey(endpoint, apiKey);
        ModelConfigPo config = new ModelConfigPo();
        config.setName(request.name().strip());
        config.setOwnerUserId(ownerUserId);
        config.setEndpointId(endpoint.getId());
        config.setModelName(request.modelName().strip());
        // apiKey 来自请求明文，入库前加密。
        config.setApiKey(encryption.encrypt(apiKey));
        config.setThinkingEnabled(Boolean.TRUE.equals(request.thinkingEnabled()));
        config.setStatus(Status.ACTIVE.getCode());
        config.setDescription(trimToNull(request.description()));
        requireSuccess(configMapper.insert(config), "Failed to create model configuration.");
        log.info(
                "operation=model.config.create outcome=completed configId={} ownerUserId={}"
                        + " provider={}",
                config.getId(),
                ownerUserId,
                LogValueUtils.identifier(endpoint.getProvider()));
        return converter.toItemBo(config, endpoint);
    }

    private ModelConfigItemBo update(int ownerUserId, Integer id, ModelConfigRequest request) {
        ModelConfigPo config = requireScoped(id, ownerUserId);
        ModelEndpointPo endpoint = endpointService.requireEnabled(request.endpointId());
        requireUniqueName(ownerUserId, request.name().strip(), Optional.of(id));
        boolean apiKeyProvided = StringUtils.hasText(request.apiKey());
        boolean clearApiKey = Boolean.TRUE.equals(request.clearApiKey());
        // 复用时验证原凭证确实可读，重填或清除时允许覆盖无法解密的旧值。
        String apiKey;
        if (apiKeyProvided) {
            apiKey = request.apiKey().strip();
        } else if (clearApiKey) {
            apiKey = null;
        } else {
            apiKey = encryption.decrypt(config.getApiKey(), ErrorType.MODEL_API_KEY_INVALID);
        }
        validateApiKey(endpoint, apiKey);
        config.setName(request.name().strip());
        config.setEndpointId(endpoint.getId());
        config.setModelName(request.modelName().strip());
        // 仅当请求提供了新的明文 apiKey 或明确清除时更新；否则沿用已加密的旧值。
        if (apiKeyProvided) {
            config.setApiKey(encryption.encrypt(apiKey));
        } else if (clearApiKey) {
            // 写空串而不是 null，确保 MyBatis-Plus 默认策略下也会落库清除。
            config.setApiKey("");
        }
        config.setThinkingEnabled(Boolean.TRUE.equals(request.thinkingEnabled()));
        config.setDescription(trimToNull(request.description()));
        requireSuccess(configMapper.updateById(config), "Failed to update model configuration.");
        log.info(
                "operation=model.config.update outcome=completed configId={} ownerUserId={}"
                        + " provider={}",
                id,
                ownerUserId,
                LogValueUtils.identifier(endpoint.getProvider()));
        return converter.toItemBo(config, endpoint);
    }

    private void delete(int ownerUserId, Integer id) {
        requireScoped(id, ownerUserId);
        requireSuccess(configMapper.deleteById(id), "Failed to delete model configuration.");
        log.info(
                "operation=model.config.delete outcome=completed configId={} ownerUserId={}",
                id,
                ownerUserId);
    }

    private void updateStatus(int ownerUserId, Integer id, Status status) {
        ModelConfigPo config = requireScoped(id, ownerUserId);
        config.setStatus(status.getCode());
        requireSuccess(
                configMapper.updateById(config), "Failed to update model configuration status.");
        log.info(
                "operation=model.config.status outcome=completed configId={} ownerUserId={}"
                        + " status={}",
                id,
                ownerUserId,
                status.getCode());
    }

    private ModelTestResultBo test(int ownerUserId, ModelConfigTestRequest request) {
        ModelEndpointPo endpoint = endpointService.requireEnabled(request.endpointId());
        String apiKey = trimToNull(request.apiKey());
        if (!StringUtils.hasText(apiKey) && request.configId() != null) {
            ModelConfigPo saved = requireScoped(request.configId(), ownerUserId);
            // 从库中取的是密文，解密；请求传入的明文直接用于连接测试。
            apiKey = encryption.decrypt(saved.getApiKey(), ErrorType.MODEL_API_KEY_INVALID);
        }
        validateApiKey(endpoint, apiKey);
        ModelConfigBo config =
                ModelConfigBo.builder()
                        .provider(endpoint.getProvider())
                        .modelName(request.modelName().strip())
                        .baseUrl(endpoint.getBaseUrl())
                        .apiKey(apiKey)
                        .thinkingEnabled(request.thinkingEnabled())
                        .build();
        return connectionTester.test(config);
    }

    private List<ModelConfigItemBo> toItems(List<ModelConfigPo> configs) {
        Map<Integer, ModelEndpointPo> endpoints = endpointMap();
        return configs.stream()
                .map(config -> converter.toItemBo(config, endpoints.get(config.getEndpointId())))
                .toList();
    }

    private ModelConfigItemBo toItem(ModelConfigPo config) {
        return converter.toItemBo(config, endpointService.requireById(config.getEndpointId()));
    }

    private Map<Integer, ModelEndpointPo> endpointMap() {
        return endpointService.findAll().stream()
                .collect(Collectors.toMap(ModelEndpointPo::getId, Function.identity()));
    }

    private Set<String> supportedProviders() {
        return modelFactory.providers().stream()
                .map(ModelProviderDescriptorBo::provider)
                .collect(Collectors.toSet());
    }

    private ModelConfigPo requireScoped(Integer id, int ownerUserId) {
        ModelConfigPo config = configMapper.selectById(id);
        if (config == null || !Objects.equals(config.getOwnerUserId(), ownerUserId)) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Model configuration not found.")
                    .toException();
        }
        return config;
    }

    private void requireUniqueName(int ownerUserId, String name, Optional<Integer> currentId) {
        Optional.ofNullable(configMapper.selectByOwnerAndName(ownerUserId, name))
                .filter(existing -> currentId.filter(existing.getId()::equals).isEmpty())
                .ifPresent(
                        existing -> {
                            throw BusinessErrorBuilder.forType(
                                            ErrorType.MODEL_CONFIG_NAME_ALREADY_EXISTS)
                                    .message("Model configuration name already exists.")
                                    .toException();
                        });
    }

    private void validateApiKey(ModelEndpointPo endpoint, String apiKey) {
        boolean requiresApiKey =
                modelFactory.providers().stream()
                        .filter(provider -> provider.provider().equals(endpoint.getProvider()))
                        .findFirst()
                        .map(ModelProviderDescriptorBo::requiresApiKey)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.UNSUPPORTED_MODEL_PROVIDER)
                                                .message(
                                                        "Unsupported model provider: "
                                                                + endpoint.getProvider())
                                                .toException());
        if (requiresApiKey && !StringUtils.hasText(apiKey)) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("apiKey 不能为空")
                    .toException();
        }
    }

    private BusinessException modelUnavailable(ErrorType type, String message) {
        return BusinessErrorBuilder.forType(type).message(message).toException();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private void requireSuccess(int affectedRows, String message) {
        if (affectedRows == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message(message)
                    .toException();
        }
    }
}
