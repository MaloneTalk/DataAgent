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

import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ThirdPartyAuthProviderBo;
import io.github.malonetalk.model.bo.ThirdPartyProviderBo;
import io.github.malonetalk.model.dto.ThirdPartyAuthProviderRequest;
import io.github.malonetalk.model.po.ThirdPartyAuthProviderPo;
import io.github.malonetalk.model.vo.ThirdPartyAuthProviderVo;
import io.github.malonetalk.model.vo.ThirdPartyProviderVo;
import io.github.malonetalk.spi.identity.ThirdPartyAuthContextBo;
import io.github.malonetalk.spi.identity.ThirdPartyAuthSettingKeys;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 第三方 OAuth2 平台配置的字段归一化和对象转换；不处理密钥加解密和业务校验。 */
@Component
public class ThirdPartyAuthProviderConverter {

    private static final String DEFAULT_TOKEN_REQUEST_FORMAT = "FORM";
    private static final String DEFAULT_TOKEN_AUTH_METHOD = "CLIENT_SECRET_POST";
    private static final String DEFAULT_CLIENT_ID_PARAM = "client_id";
    private static final String DEFAULT_CLIENT_SECRET_PARAM = "client_secret";
    private static final String DEFAULT_GRANT_TYPE_PARAM = "grant_type";
    private static final String DEFAULT_REDIRECT_URI_PARAM = "redirect_uri";
    private static final String DEFAULT_ACCESS_TOKEN_FIELD = "access_token";
    private static final String DEFAULT_USER_INFO_HEADER = "Authorization";
    private static final String DEFAULT_USER_INFO_PREFIX = "Bearer";

    public ThirdPartyAuthProviderPo toPo(ThirdPartyAuthProviderRequest request) {
        ThirdPartyAuthProviderPo po = new ThirdPartyAuthProviderPo();
        apply(request, po);
        return po;
    }

    public void apply(ThirdPartyAuthProviderRequest request, ThirdPartyAuthProviderPo po) {
        po.setCode(request.code().strip());
        applyEditableFields(request, po);
    }

    public void applyEditableFields(
            ThirdPartyAuthProviderRequest request, ThirdPartyAuthProviderPo po) {
        po.setDisplayName(request.displayName().strip());
        po.setIconUrl(trimToNull(request.iconUrl()));
        po.setAuthorizationUri(request.authorizationUri().strip());
        po.setTokenUri(request.tokenUri().strip());
        po.setUserInfoUri(request.userInfoUri().strip());
        po.setClientId(request.clientId().strip());
        po.setScopes(trimToNull(request.scopes()));
        po.setTokenRequestFormat(
                defaultUpper(request.tokenRequestFormat(), DEFAULT_TOKEN_REQUEST_FORMAT));
        po.setTokenAuthMethod(defaultUpper(request.tokenAuthMethod(), DEFAULT_TOKEN_AUTH_METHOD));
        po.setTokenClientIdParam(
                defaultText(request.tokenClientIdParam(), DEFAULT_CLIENT_ID_PARAM));
        po.setTokenClientSecretParam(
                defaultText(request.tokenClientSecretParam(), DEFAULT_CLIENT_SECRET_PARAM));
        po.setTokenGrantTypeParam(
                defaultText(request.tokenGrantTypeParam(), DEFAULT_GRANT_TYPE_PARAM));
        // 明确传空串表示 token 请求不发送 redirect_uri；未传则使用标准参数名。
        po.setTokenRedirectUriParam(
                request.tokenRedirectUriParam() == null
                        ? DEFAULT_REDIRECT_URI_PARAM
                        : request.tokenRedirectUriParam().strip());
        po.setTokenAccessTokenField(
                defaultText(request.tokenAccessTokenField(), DEFAULT_ACCESS_TOKEN_FIELD));
        po.setUserInfoTokenHeader(
                defaultText(request.userInfoTokenHeader(), DEFAULT_USER_INFO_HEADER));
        // 明确传空串表示不加前缀；未传则使用 Bearer。
        po.setUserInfoTokenPrefix(
                request.userInfoTokenPrefix() == null
                        ? DEFAULT_USER_INFO_PREFIX
                        : request.userInfoTokenPrefix().strip());
        po.setSubjectFields(request.subjectFields().strip());
        po.setDisplayNameFields(trimToNull(request.displayNameFields()));
        po.setDescription(trimToNull(request.description()));
    }

    public ThirdPartyAuthProviderBo toBo(ThirdPartyAuthProviderPo po, String callbackUrl) {
        return ThirdPartyAuthProviderBo.builder()
                .id(po.getId())
                .code(po.getCode())
                .displayName(po.getDisplayName())
                .iconUrl(po.getIconUrl())
                .status(po.getStatus())
                .adapter(parseAdapter(po.getAdapter()))
                .authorizationUri(po.getAuthorizationUri())
                .tokenUri(po.getTokenUri())
                .userInfoUri(po.getUserInfoUri())
                .clientId(po.getClientId())
                .clientSecretConfigured(StringUtils.hasText(po.getClientSecret()))
                .scopes(po.getScopes())
                .tokenRequestFormat(po.getTokenRequestFormat())
                .tokenAuthMethod(po.getTokenAuthMethod())
                .tokenClientIdParam(po.getTokenClientIdParam())
                .tokenClientSecretParam(po.getTokenClientSecretParam())
                .tokenGrantTypeParam(po.getTokenGrantTypeParam())
                .tokenRedirectUriParam(po.getTokenRedirectUriParam())
                .tokenAccessTokenField(po.getTokenAccessTokenField())
                .userInfoTokenHeader(po.getUserInfoTokenHeader())
                .userInfoTokenPrefix(po.getUserInfoTokenPrefix())
                .subjectFields(po.getSubjectFields())
                .displayNameFields(po.getDisplayNameFields())
                .description(po.getDescription())
                .callbackUrl(callbackUrl)
                .createTime(po.getCreateTime())
                .updateTime(po.getUpdateTime())
                .build();
    }

    public ThirdPartyAuthProviderVo toVo(ThirdPartyAuthProviderBo bo) {
        return new ThirdPartyAuthProviderVo(
                bo.id(),
                bo.code(),
                bo.displayName(),
                bo.iconUrl(),
                bo.status(),
                bo.adapter() == null ? "" : bo.adapter().name(),
                bo.authorizationUri(),
                bo.tokenUri(),
                bo.userInfoUri(),
                bo.clientId(),
                bo.clientSecretConfigured(),
                bo.scopes(),
                bo.tokenRequestFormat(),
                bo.tokenAuthMethod(),
                bo.tokenClientIdParam(),
                bo.tokenClientSecretParam(),
                bo.tokenGrantTypeParam(),
                bo.tokenRedirectUriParam(),
                bo.tokenAccessTokenField(),
                bo.userInfoTokenHeader(),
                bo.userInfoTokenPrefix(),
                bo.subjectFields(),
                bo.displayNameFields(),
                bo.description(),
                bo.callbackUrl(),
                bo.createTime(),
                bo.updateTime());
    }

    public ThirdPartyProviderBo toPublicProviderBo(ThirdPartyAuthProviderPo po) {
        return new ThirdPartyProviderBo(po.getCode(), po.getDisplayName(), po.getIconUrl());
    }

    public ThirdPartyProviderVo toPublicProviderVo(ThirdPartyProviderBo bo) {
        return new ThirdPartyProviderVo(bo.provider(), bo.displayName(), bo.iconUrl());
    }

    public ThirdPartyAuthContextBo toAuthContext(
            ThirdPartyAuthProviderPo po, String clientSecret, String redirectUri) {
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put(ThirdPartyAuthSettingKeys.AUTHORIZATION_URI, po.getAuthorizationUri());
        settings.put(ThirdPartyAuthSettingKeys.TOKEN_URI, po.getTokenUri());
        settings.put(ThirdPartyAuthSettingKeys.USER_INFO_URI, po.getUserInfoUri());
        settings.put(ThirdPartyAuthSettingKeys.CLIENT_ID, po.getClientId());
        settings.put(ThirdPartyAuthSettingKeys.CLIENT_SECRET, clientSecret);
        settings.put(ThirdPartyAuthSettingKeys.SCOPES, po.getScopes());
        settings.put(ThirdPartyAuthSettingKeys.TOKEN_REQUEST_FORMAT, po.getTokenRequestFormat());
        settings.put(ThirdPartyAuthSettingKeys.TOKEN_AUTH_METHOD, po.getTokenAuthMethod());
        settings.put(ThirdPartyAuthSettingKeys.TOKEN_CLIENT_ID_PARAM, po.getTokenClientIdParam());
        settings.put(
                ThirdPartyAuthSettingKeys.TOKEN_CLIENT_SECRET_PARAM,
                po.getTokenClientSecretParam());
        settings.put(ThirdPartyAuthSettingKeys.TOKEN_GRANT_TYPE_PARAM, po.getTokenGrantTypeParam());
        settings.put(
                ThirdPartyAuthSettingKeys.TOKEN_REDIRECT_URI_PARAM, po.getTokenRedirectUriParam());
        settings.put(
                ThirdPartyAuthSettingKeys.TOKEN_ACCESS_TOKEN_FIELD, po.getTokenAccessTokenField());
        settings.put(ThirdPartyAuthSettingKeys.USER_INFO_TOKEN_HEADER, po.getUserInfoTokenHeader());
        settings.put(ThirdPartyAuthSettingKeys.USER_INFO_TOKEN_PREFIX, po.getUserInfoTokenPrefix());
        settings.put(ThirdPartyAuthSettingKeys.SUBJECT_FIELDS, po.getSubjectFields());
        settings.put(ThirdPartyAuthSettingKeys.DISPLAY_NAME_FIELDS, po.getDisplayNameFields());
        return ThirdPartyAuthContextBo.builder()
                .provider(po.getCode())
                .adapter(parseAdapter(po.getAdapter()))
                .redirectUri(redirectUri)
                .settings(settings)
                .build();
    }

    private ThirdPartyAuthAdapterType parseAdapter(String adapter) {
        if (!StringUtils.hasText(adapter)) {
            return ThirdPartyAuthAdapterType.STANDARD_OAUTH2;
        }
        return ThirdPartyAuthAdapterType.fromCode(adapter)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(
                                                ErrorType.THIRD_PARTY_PROVIDER_CONFIG_INVALID)
                                        .message("不支持的第三方认证适配器：" + adapter)
                                        .toException());
    }

    private String defaultUpper(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value.strip().toUpperCase(Locale.ROOT) : defaultValue;
    }

    private String defaultText(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value.strip() : defaultValue;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }
}
