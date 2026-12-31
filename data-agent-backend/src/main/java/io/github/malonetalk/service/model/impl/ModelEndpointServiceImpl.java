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
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.ModelConfigMapper;
import io.github.malonetalk.mapper.ModelEndpointMapper;
import io.github.malonetalk.model.converter.ModelEndpointConverter;
import io.github.malonetalk.model.dto.ModelEndpointRequest;
import io.github.malonetalk.model.po.ModelEndpointPo;
import io.github.malonetalk.service.model.ModelEndpointService;
import io.github.malonetalk.spi.model.ModelFactory;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 接入点白名单管理：所有 baseUrl 只能由拥有全局模型管理权限的用户维护。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelEndpointServiceImpl implements ModelEndpointService {
    private final ModelEndpointMapper endpointMapper;
    private final ModelConfigMapper configMapper;
    private final ModelFactory modelFactory;
    private final ModelEndpointConverter converter;

    @Override
    public List<ModelEndpointPo> findAll() {
        return endpointMapper.selectAllOrdered();
    }

    @Override
    public List<ModelEndpointPo> findEnabled() {
        return endpointMapper.selectEnabled();
    }

    @Override
    public ModelEndpointPo requireById(Integer id) {
        return Optional.ofNullable(endpointMapper.selectById(id))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("Model endpoint not found.")
                                        .toException());
    }

    @Override
    public ModelEndpointPo requireEnabled(Integer id) {
        ModelEndpointPo endpoint = requireById(id);
        if (!Status.ACTIVE.getCode().equals(endpoint.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.MODEL_ENDPOINT_DISABLED)
                    .message("Model endpoint is disabled: " + id)
                    .toException();
        }
        return endpoint;
    }

    @Transactional
    @Override
    public ModelEndpointPo create(ModelEndpointRequest request) {
        validateRequest(request);
        requireUniqueName(request.name().strip(), Optional.empty());
        ModelEndpointPo endpoint = converter.toPo(request);
        endpoint.setStatus(Status.ACTIVE.getCode());
        requireSuccess(endpointMapper.insert(endpoint), "Failed to create model endpoint.");
        log.info(
                "operation=model.endpoint.create outcome=completed endpointId={} provider={}",
                endpoint.getId(),
                endpoint.getProvider());
        return endpoint;
    }

    @Transactional
    @Override
    public ModelEndpointPo update(Integer id, ModelEndpointRequest request) {
        validateRequest(request);
        ModelEndpointPo endpoint = requireById(id);
        requireUniqueName(request.name().strip(), Optional.of(id));
        converter.apply(request, endpoint);
        requireSuccess(endpointMapper.updateById(endpoint), "Failed to update model endpoint.");
        log.info(
                "operation=model.endpoint.update outcome=completed endpointId={} provider={}",
                id,
                endpoint.getProvider());
        return endpoint;
    }

    @Transactional
    @Override
    public void deleteById(Integer id) {
        requireById(id);
        if (configMapper.countByEndpointId(id) > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.MODEL_ENDPOINT_REFERENCED)
                    .message("Model endpoint is referenced by model configurations.")
                    .toException();
        }
        requireSuccess(endpointMapper.deleteById(id), "Failed to delete model endpoint.");
        log.info("operation=model.endpoint.delete outcome=completed endpointId={}", id);
    }

    @Transactional
    @Override
    public void updateStatus(Integer id, Status status) {
        ModelEndpointPo endpoint = requireById(id);
        endpoint.setStatus(status.getCode());
        requireSuccess(
                endpointMapper.updateById(endpoint), "Failed to update model endpoint status.");
        log.info(
                "operation=model.endpoint.status outcome=completed endpointId={} status={}",
                id,
                status.getCode());
    }

    private void validateRequest(ModelEndpointRequest request) {
        String provider = request.provider().strip();
        boolean supported =
                modelFactory.providers().stream().anyMatch(p -> p.provider().equals(provider));
        if (!supported) {
            throw BusinessErrorBuilder.forType(ErrorType.UNSUPPORTED_MODEL_PROVIDER)
                    .message("Unsupported model provider: " + provider)
                    .toException();
        }
        if (StringUtils.hasText(request.baseUrl())) {
            try {
                URI uri = URI.create(request.baseUrl().strip());
                if (!"http".equalsIgnoreCase(uri.getScheme())
                        && !"https".equalsIgnoreCase(uri.getScheme())) {
                    throw new IllegalArgumentException("Unsupported scheme");
                }
                if (!StringUtils.hasText(uri.getHost())) {
                    throw new IllegalArgumentException("Missing host");
                }
            } catch (IllegalArgumentException exception) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("baseUrl must be a valid http or https address.")
                        .toException();
            }
        }
    }

    private void requireUniqueName(String name, Optional<Integer> currentId) {
        Optional.ofNullable(endpointMapper.selectByName(name))
                .filter(existing -> currentId.filter(existing.getId()::equals).isEmpty())
                .ifPresent(
                        existing -> {
                            throw BusinessErrorBuilder.forType(
                                            ErrorType.MODEL_ENDPOINT_NAME_ALREADY_EXISTS)
                                    .message("Model endpoint name already exists.")
                                    .toException();
                        });
    }

    private void requireSuccess(int affectedRows, String message) {
        if (affectedRows == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message(message)
                    .toException();
        }
    }
}
