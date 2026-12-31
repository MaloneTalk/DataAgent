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
package io.github.malonetalk.service.permission.impl;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysUserIdentityMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.mapper.ThirdPartyAuthProviderMapper;
import io.github.malonetalk.model.bo.ThirdPartyAuthProviderBo;
import io.github.malonetalk.model.bo.ThirdPartyProviderBo;
import io.github.malonetalk.model.converter.ThirdPartyAuthProviderConverter;
import io.github.malonetalk.model.dto.ThirdPartyAuthProviderRequest;
import io.github.malonetalk.model.po.SysUserIdentityPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.model.po.ThirdPartyAuthProviderPo;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.service.permission.ThirdPartyAuthProviderService;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapterRegistry;
import io.github.malonetalk.spi.identity.ThirdPartyAuthContextBo;
import io.github.malonetalk.spi.lock.KeyedLock;
import io.github.malonetalk.utils.CredentialEncryptor;
import io.github.malonetalk.utils.LogValueUtils;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@AllArgsConstructor
@Slf4j
public class ThirdPartyAuthProviderServiceImpl implements ThirdPartyAuthProviderService {

    private static final String TOKEN_FORMAT_FORM = "FORM";
    private static final String TOKEN_FORMAT_JSON = "JSON";
    private static final String AUTH_METHOD_POST = "CLIENT_SECRET_POST";
    private static final String AUTH_METHOD_BASIC = "CLIENT_SECRET_BASIC";
    private final ThirdPartyAuthProviderMapper providerMapper;
    private final SysUserIdentityMapper identityMapper;
    private final SysUserMapper sysUserMapper;
    private final ThirdPartyAuthProviderConverter converter;
    private final CredentialEncryptor encryption;
    private final ThirdPartyAuthProperties properties;
    private final ThirdPartyAuthAdapterRegistry adapterRegistry;
    private final KeyedLock keyedLock;
    private final TransactionTemplate transactionTemplate;

    @Override
    public List<ThirdPartyAuthProviderBo> findAll() {
        return providerMapper.selectAllOrdered().stream().map(this::toBo).toList();
    }

    @Override
    public ThirdPartyAuthProviderBo requireById(Integer id) {
        return toBo(requirePoById(id));
    }

    @Transactional
    @Override
    public ThirdPartyAuthProviderBo create(ThirdPartyAuthProviderRequest request) {
        String code = normalizeCode(request.code());
        if (providerMapper.selectByCode(code) != null) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS)
                    .toException();
        }
        ThirdPartyAuthAdapterType adapter = resolveAdapter(request.adapter(), null);
        validateRequest(request, true, adapter);
        ThirdPartyAuthProviderPo provider = converter.toPo(request);
        provider.setCode(code);
        provider.setAdapter(adapter.name());
        provider.setStatus(Status.ACTIVE.getCode());
        provider.setClientSecret(encryption.encrypt(request.clientSecret().strip()));
        requireSuccess(providerMapper.insert(provider), "Failed to create provider.");
        log.info(
                "Third-party auth provider created: providerId={}, provider={}",
                provider.getId(),
                LogValueUtils.identifier(provider.getCode()));
        return toBo(provider);
    }

    @Transactional
    @Override
    public ThirdPartyAuthProviderBo update(Integer id, ThirdPartyAuthProviderRequest request) {
        ThirdPartyAuthProviderPo provider = requirePoById(id);
        String requestedCode = normalizeCode(request.code());
        if (!provider.getCode().equals(requestedCode)) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_CODE_IMMUTABLE)
                    .toException();
        }
        ThirdPartyAuthAdapterType adapter =
                resolveAdapter(request.adapter(), provider.getAdapter());
        validateRequest(request, false, adapter);
        provider.setAdapter(adapter.name());
        converter.applyEditableFields(request, provider);
        if (StringUtils.hasText(request.clientSecret())) {
            provider.setClientSecret(encryption.encrypt(request.clientSecret().strip()));
        } else if (Boolean.TRUE.equals(request.clearClientSecret())) {
            // 写空串而不是 null，确保 MyBatis-Plus 更新策略会落库清除已保存的密钥。
            provider.setClientSecret("");
        }
        requireSuccess(providerMapper.updateById(provider), "Failed to update provider.");
        log.info(
                "Third-party auth provider updated: providerId={}, provider={}",
                id,
                LogValueUtils.identifier(provider.getCode()));
        return toBo(provider);
    }

    @Override
    public void updateStatus(Integer id, Status status) {
        String providerCode =
                keyedLock.withLock(
                        AuthMethodLockKeys.LOGIN_METHOD,
                        () ->
                                transactionTemplate.execute(
                                        tx -> {
                                            ThirdPartyAuthProviderPo provider = requirePoById(id);
                                            if (status == Status.INACTIVE) {
                                                ensureNoUserLosesOnlyLoginMethod(provider);
                                            }
                                            provider.setStatus(status.getCode());
                                            requireSuccess(
                                                    providerMapper.updateById(provider),
                                                    "Failed to update provider status.");
                                            return provider.getCode();
                                        }));
        log.info(
                "Third-party auth provider status updated: providerId={}, provider={}, status={}",
                id,
                LogValueUtils.identifier(providerCode),
                status.getCode());
    }

    /** 停用平台前检查依赖该平台作为唯一登录方式的用户，避免账号被锁死。 */
    private void ensureNoUserLosesOnlyLoginMethod(ThirdPartyAuthProviderPo provider) {
        String providerCode = provider.getCode();
        List<SysUserIdentityPo> bindings = identityMapper.selectByProvider(providerCode);
        if (bindings.isEmpty()) {
            return;
        }
        List<Integer> userIds =
                bindings.stream().map(SysUserIdentityPo::getUserId).distinct().toList();
        List<SysUserPo> affectedUsers =
                sysUserMapper.selectByIds(userIds).stream()
                        .filter(user -> Boolean.FALSE.equals(user.getLocalLoginEnabled()))
                        .toList();
        if (affectedUsers.isEmpty()) {
            return;
        }
        Set<String> otherEnabledProviders =
                enabledProviderCodes().stream()
                        .filter(code -> !code.equals(providerCode))
                        .collect(Collectors.toSet());
        Set<Integer> affectedUserIds =
                affectedUsers.stream().map(SysUserPo::getId).collect(Collectors.toSet());
        Map<Integer, List<String>> bindingsByUser =
                identityMapper.selectByUserIds(affectedUserIds).stream()
                        .collect(
                                Collectors.groupingBy(
                                        SysUserIdentityPo::getUserId,
                                        Collectors.mapping(
                                                SysUserIdentityPo::getProvider,
                                                Collectors.toList())));
        long blocked =
                affectedUserIds.stream()
                        .filter(
                                userId ->
                                        bindingsByUser.getOrDefault(userId, List.of()).stream()
                                                .noneMatch(otherEnabledProviders::contains))
                        .count();
        if (blocked > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN)
                    .message("仍有 " + blocked + " 个用户仅依赖该平台登录，无法停用")
                    .toException();
        }
    }

    @Transactional
    @Override
    public void deleteById(Integer id) {
        ThirdPartyAuthProviderPo provider = requirePoById(id);
        if (identityMapper.countByProvider(provider.getCode()) > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_IN_USE).toException();
        }
        requireSuccess(providerMapper.deleteById(id), "Failed to delete provider.");
        log.info(
                "Third-party auth provider deleted: providerId={}, provider={}",
                id,
                LogValueUtils.identifier(provider.getCode()));
    }

    @Override
    public List<ThirdPartyProviderBo> findEnabledProviders() {
        return providerMapper.selectEnabled().stream().map(converter::toPublicProviderBo).toList();
    }

    @Override
    public Set<String> enabledProviderCodes() {
        return providerMapper.selectEnabled().stream()
                .map(ThirdPartyAuthProviderPo::getCode)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public ThirdPartyAuthContextBo requireEnabledConfig(String provider) {
        ThirdPartyAuthProviderPo po = requireEnabledPo(provider, false);
        return toAuthContext(po);
    }

    @Override
    public ThirdPartyAuthContextBo lockEnabledConfig(String provider) {
        ThirdPartyAuthProviderPo po = requireEnabledPo(provider, true);
        return toAuthContext(po);
    }

    @Override
    public String resolveDisplayName(String provider) {
        String code = normalizeProvider(provider);
        ThirdPartyAuthProviderPo po = providerMapper.selectByCode(code);
        return po == null || !StringUtils.hasText(po.getDisplayName()) ? code : po.getDisplayName();
    }

    @Override
    public void lockProvider(String provider) {
        providerMapper.lockByCode(normalizeProvider(provider));
    }

    @Override
    public String previewCallbackUrl(String code) {
        return callbackUrl(normalizeCode(code));
    }

    private ThirdPartyAuthProviderPo requireEnabledPo(String provider, boolean lock) {
        String code = normalizeProvider(provider);
        ThirdPartyAuthProviderPo po =
                lock ? providerMapper.lockByCode(code) : providerMapper.selectByCode(code);
        if (po == null || !Status.ACTIVE.getCode().equals(po.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_NOT_FOUND)
                    .toException();
        }
        return po;
    }

    private ThirdPartyAuthContextBo toAuthContext(ThirdPartyAuthProviderPo po) {
        String callbackUrl = callbackUrl(po.getCode());
        if (!StringUtils.hasText(callbackUrl)) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_CONFIG_INVALID)
                    .message("第三方登录外部访问地址 public-base-url 未配置")
                    .toException();
        }
        String secret =
                encryption.decrypt(
                        po.getClientSecret(), ErrorType.THIRD_PARTY_CLIENT_SECRET_INVALID);
        return converter.toAuthContext(po, secret, callbackUrl);
    }

    private ThirdPartyAuthAdapterType resolveAdapter(String requested, String current) {
        String value =
                StringUtils.hasText(requested)
                        ? requested
                        : StringUtils.hasText(current) ? current : null;
        ThirdPartyAuthAdapterType adapter =
                value == null
                        ? ThirdPartyAuthAdapterType.STANDARD_OAUTH2
                        : ThirdPartyAuthAdapterType.fromCode(value)
                                .orElseThrow(() -> configInvalid("adapter 不支持：" + value));
        if (adapterRegistry.find(adapter).isEmpty()) {
            throw configInvalid("adapter 未注册：" + adapter.name());
        }
        return adapter;
    }

    private ThirdPartyAuthProviderPo requirePoById(Integer id) {
        return Optional.ofNullable(providerMapper.selectById(id))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("第三方登录平台不存在")
                                        .toException());
    }

    private ThirdPartyAuthProviderBo toBo(ThirdPartyAuthProviderPo po) {
        return converter.toBo(po, callbackUrl(po.getCode()));
    }

    private String callbackUrl(String code) {
        String base = properties.getPublicBaseUrl();
        if (!StringUtils.hasText(base)) {
            return "";
        }
        String normalized = base.strip();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized + "/api/auth/oauth/" + code + "/callback";
    }

    private void validateRequest(
            ThirdPartyAuthProviderRequest request,
            boolean requireSecret,
            ThirdPartyAuthAdapterType adapter) {
        validateUrl(request.authorizationUri(), "authorizationUri");
        validateUrl(request.tokenUri(), "tokenUri");
        validateUrl(request.userInfoUri(), "userInfoUri");
        validateIconUrl(request.iconUrl());
        if (requireSecret && !StringUtils.hasText(request.clientSecret())) {
            throw configInvalid("clientSecret 不能为空");
        }
        String format = normalizeOptional(request.tokenRequestFormat(), TOKEN_FORMAT_FORM);
        if (!TOKEN_FORMAT_FORM.equals(format) && !TOKEN_FORMAT_JSON.equals(format)) {
            throw configInvalid("tokenRequestFormat 只能为 FORM 或 JSON");
        }
        String authMethod = normalizeOptional(request.tokenAuthMethod(), AUTH_METHOD_POST);
        if (!AUTH_METHOD_POST.equals(authMethod) && !AUTH_METHOD_BASIC.equals(authMethod)) {
            throw configInvalid("tokenAuthMethod 只能为 CLIENT_SECRET_POST 或 CLIENT_SECRET_BASIC");
        }
        if (adapter == ThirdPartyAuthAdapterType.WECOM
                && !hasQueryParam(request.authorizationUri(), "agentid")) {
            throw configInvalid("企业微信 authorizationUri 必须包含非空的 agentid 查询参数");
        }
        requireText(request.subjectFields(), "subjectFields");
    }

    private boolean hasQueryParam(String url, String name) {
        String value =
                UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
        return StringUtils.hasText(value);
    }

    private void validateUrl(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw configInvalid(field + " 不能为空");
        }
        URI uri;
        try {
            uri = URI.create(value.strip());
        } catch (IllegalArgumentException exception) {
            throw configInvalid(field + " 必须是合法的 http 或 https 地址");
        }
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw configInvalid(field + " 必须是合法的 http 或 https 地址");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw configInvalid(field + " 缺少主机名");
        }
        String host = normalizeHost(uri.getHost());
        Set<String> allowedHttpHosts = splitHosts(properties.getAllowedHttpHosts());
        if ("http".equalsIgnoreCase(scheme) && !allowedHttpHosts.contains(host)) {
            throw configInvalid(field + " 使用 http 时主机必须在 allowed-http-hosts 白名单中");
        }
        if (resolvesToPrivateAddress(host)) {
            Set<String> allowedPrivateHosts = splitHosts(properties.getAllowedPrivateHosts());
            if (!allowedHttpHosts.contains(host) && !allowedPrivateHosts.contains(host)) {
                throw configInvalid(field + " 不允许访问内网或回环地址；如需接入内部 IdP 请配置 allowed-private-hosts");
            }
        }
    }

    private boolean resolvesToPrivateAddress(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            return Arrays.stream(addresses).anyMatch(this::isPrivateAddress);
        } catch (UnknownHostException exception) {
            throw configInvalid("主机无法解析：" + host);
        }
    }

    private boolean isPrivateAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return first == 0
                    || first == 10
                    || first == 127
                    || (first == 169 && second == 254)
                    || (first == 172 && second >= 16 && second <= 31)
                    || (first == 192 && second == 168);
        }
        if (bytes.length == 16) {
            return (bytes[0] & 0xfe) == 0xfc;
        }
        return false;
    }

    private Set<String> splitHosts(String value) {
        Set<String> hosts = new LinkedHashSet<>();
        if (!StringUtils.hasText(value)) {
            return hosts;
        }
        for (String part : value.split("[,，\\s]+")) {
            if (StringUtils.hasText(part)) {
                hosts.add(normalizeHost(part));
            }
        }
        return hosts;
    }

    private String normalizeHost(String host) {
        if (host == null) {
            return "";
        }
        String normalized = host.strip().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("[") && normalized.endsWith("]") && normalized.length() > 2) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        return normalized;
    }

    private void validateIconUrl(String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        String trimmed = value.strip();
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
            return;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || !StringUtils.hasText(uri.getHost())) {
                throw new IllegalArgumentException("Unsupported icon url");
            }
        } catch (IllegalArgumentException exception) {
            throw configInvalid("iconUrl 必须是合法的 http/https 地址或站内路径");
        }
    }

    private void requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw configInvalid(field + " 不能为空");
        }
    }

    private String normalizeOptional(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value.strip().toUpperCase(Locale.ROOT) : defaultValue;
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.strip().toLowerCase(Locale.ROOT);
    }

    private String normalizeProvider(String provider) {
        return provider == null ? "" : provider.strip().toLowerCase(Locale.ROOT);
    }

    private RuntimeException configInvalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_CONFIG_INVALID)
                .message(message)
                .toException();
    }

    private void requireSuccess(int affectedRows, String message) {
        if (affectedRows == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message(message)
                    .toException();
        }
    }
}
