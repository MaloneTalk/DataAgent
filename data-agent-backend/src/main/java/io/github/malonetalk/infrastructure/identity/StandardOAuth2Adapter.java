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
package io.github.malonetalk.infrastructure.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.oauth.OAuth2FieldPathHelper;
import io.github.malonetalk.helper.oauth.ThirdPartyAuthErrorHelper;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapter;
import io.github.malonetalk.spi.identity.ThirdPartyAuthContextBo;
import io.github.malonetalk.spi.identity.ThirdPartyAuthSettingKeys;
import io.github.malonetalk.spi.identity.ThirdPartyAuthStartBo;
import io.github.malonetalk.spi.identity.ThirdPartyIdentityBo;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/** 标准 OAuth2 授权码适配器；协议数据使用 Spring OAuth2 core 模型，平台差异全部来自配置。 */
@Component
public class StandardOAuth2Adapter implements ThirdPartyAuthAdapter {

    private static final String TOKEN_REQUEST_FORMAT_JSON = "JSON";
    private static final String DEFAULT_TOKEN_REQUEST_FORMAT = "FORM";
    private static final String DEFAULT_TOKEN_AUTH_METHOD = "CLIENT_SECRET_POST";
    private static final String DEFAULT_CLIENT_ID_PARAM = "client_id";
    private static final String DEFAULT_CLIENT_SECRET_PARAM = "client_secret";
    private static final String DEFAULT_GRANT_TYPE_PARAM = "grant_type";
    private static final String DEFAULT_REDIRECT_URI_PARAM = "redirect_uri";
    private static final String DEFAULT_ACCESS_TOKEN_FIELD = "access_token";
    private static final String DEFAULT_USER_INFO_HEADER = "Authorization";
    private static final String DEFAULT_USER_INFO_PREFIX = "Bearer";

    private final ThirdPartyAuthProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public StandardOAuth2Adapter(ThirdPartyAuthProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = buildRestClient(properties);
    }

    @Override
    public ThirdPartyAuthAdapterType type() {
        return ThirdPartyAuthAdapterType.STANDARD_OAUTH2;
    }

    @Override
    public ThirdPartyAuthStartBo startAuthorization(ThirdPartyAuthContextBo context, String state) {
        OAuth2Config config = config(context);
        List<String> scopes = OAuth2FieldPathHelper.splitValues(config.scopes());
        UriComponentsBuilder uriBuilder =
                UriComponentsBuilder.fromUriString(config.authorizationUri())
                        .queryParam("response_type", "code")
                        .queryParam("client_id", config.clientId())
                        .queryParam("redirect_uri", config.redirectUri())
                        .queryParam("state", state);
        String scopeValue = String.join(" ", scopes);
        if (!scopeValue.isBlank()) {
            uriBuilder.queryParam("scope", scopeValue);
        }
        OAuth2AuthorizationRequest.Builder builder =
                OAuth2AuthorizationRequest.authorizationCode()
                        .clientId(config.clientId())
                        .authorizationUri(config.authorizationUri())
                        .redirectUri(config.redirectUri())
                        .state(state)
                        .authorizationRequestUri(uriBuilder.build().encode().toUriString());
        if (!scopes.isEmpty()) {
            builder.scopes(Set.copyOf(scopes));
        }
        OAuth2AuthorizationRequest request = builder.build();
        return new ThirdPartyAuthStartBo(request.getAuthorizationRequestUri(), Map.of());
    }

    @Override
    public ThirdPartyIdentityBo exchangeIdentity(
            ThirdPartyAuthContextBo context,
            Map<String, String> callbackParameters,
            Map<String, String> stateAttributes) {
        String code = callbackParameters == null ? null : callbackParameters.get("code");
        if (!StringUtils.hasText(code)) {
            throw authFailed("第三方回调缺少授权码。", null);
        }
        OAuth2Config config = config(context);
        OAuth2AccessTokenResponse tokenResponse = exchangeAccessToken(config, code);
        String accessToken = tokenResponse.getAccessToken().getTokenValue();
        JsonNode userInfo = fetchUserInfo(config, accessToken);
        String subject = OAuth2FieldPathHelper.firstText(userInfo, config.subjectFields());
        if (subject.isBlank()) {
            throw authFailed("第三方用户信息缺少稳定用户标识。", null);
        }
        String displayName = OAuth2FieldPathHelper.firstText(userInfo, config.displayNameFields());
        return new ThirdPartyIdentityBo(subject, displayName.isBlank() ? null : displayName);
    }

    private OAuth2AccessTokenResponse exchangeAccessToken(OAuth2Config config, String code) {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put(
                parameterName(config.tokenGrantTypeParam(), DEFAULT_GRANT_TYPE_PARAM),
                AuthorizationGrantType.AUTHORIZATION_CODE.getValue());
        parameters.put("code", code);
        if (StringUtils.hasText(config.tokenRedirectUriParam())) {
            parameters.put(config.tokenRedirectUriParam().strip(), config.redirectUri());
        }

        boolean basicAuth =
                ClientAuthenticationMethod.CLIENT_SECRET_BASIC
                        .getValue()
                        .equalsIgnoreCase(config.tokenAuthMethod());
        if (!basicAuth) {
            parameters.put(
                    parameterName(config.tokenClientIdParam(), DEFAULT_CLIENT_ID_PARAM),
                    config.clientId());
            parameters.put(
                    parameterName(config.tokenClientSecretParam(), DEFAULT_CLIENT_SECRET_PARAM),
                    config.clientSecret());
        }

        RestClient.RequestBodySpec request =
                restClient
                        .post()
                        .uri(config.tokenUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
        if (basicAuth) {
            String rawCredentials = config.clientId() + ":" + config.clientSecret();
            String encoded =
                    Base64.getEncoder()
                            .encodeToString(rawCredentials.getBytes(StandardCharsets.UTF_8));
            request.header(HttpHeaders.AUTHORIZATION, "Basic " + encoded);
        }
        if (TOKEN_REQUEST_FORMAT_JSON.equalsIgnoreCase(config.tokenRequestFormat())) {
            request.contentType(MediaType.APPLICATION_JSON).body(parameters);
        } else {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            parameters.forEach(form::add);
            request.contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form);
        }

        JsonNode response = executeJson(request, config.provider());
        String responseError = textAt(response, "error");
        if (!responseError.isBlank()) {
            ErrorType errorType =
                    ThirdPartyAuthErrorHelper.resolve(responseError, null)
                            .orElse(ErrorType.THIRD_PARTY_AUTH_FAILED);
            throw authFailed(errorType, authFailedMessage(errorType, "第三方平台拒绝了授权码换取令牌请求。"), null);
        }
        String accessToken =
                OAuth2FieldPathHelper.firstText(response, config.tokenAccessTokenField());
        if (accessToken.isBlank()) {
            accessToken = textAt(response, "access_token");
        }
        if (accessToken.isBlank()) {
            ErrorType errorType =
                    ThirdPartyAuthErrorHelper.resolve(extractErrorCode(response), null)
                            .orElse(ErrorType.THIRD_PARTY_AUTH_FAILED);
            throw authFailed(
                    errorType, authFailedMessage(errorType, "第三方令牌响应缺少 access_token。"), null);
        }
        return OAuth2AccessTokenResponse.withToken(accessToken)
                .tokenType(OAuth2AccessToken.TokenType.BEARER)
                .build();
    }

    private JsonNode fetchUserInfo(OAuth2Config config, String accessToken) {
        String header =
                StringUtils.hasText(config.userInfoTokenHeader())
                        ? config.userInfoTokenHeader().strip()
                        : DEFAULT_USER_INFO_HEADER;
        String prefix = config.userInfoTokenPrefix();
        String headerValue;
        if (!StringUtils.hasText(prefix)) {
            headerValue = accessToken;
        } else {
            headerValue = prefix.strip() + " " + accessToken;
        }
        return executeJson(
                restClient
                        .get()
                        .uri(config.userInfoUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                        .header(header, headerValue),
                config.provider());
    }

    private JsonNode executeJson(RestClient.RequestHeadersSpec<?> request, String provider) {
        try {
            String body = request.retrieve().body(String.class);
            if (!StringUtils.hasText(body)) {
                throw authFailed("第三方平台返回了空响应。", null);
            }
            return objectMapper.readTree(body);
        } catch (io.github.malonetalk.exception.BusinessException exception) {
            throw exception;
        } catch (RestClientResponseException exception) {
            ErrorType errorType =
                    ThirdPartyAuthErrorHelper.resolve(
                                    extractErrorCode(exception.getResponseBodyAsString()),
                                    exception.getStatusCode().value())
                            .orElse(ErrorType.THIRD_PARTY_AUTH_FAILED);
            throw authFailed(
                    errorType,
                    authFailedMessage(
                            errorType,
                            "第三方平台请求失败：" + (StringUtils.hasText(provider) ? provider : "-")),
                    exception);
        } catch (Exception exception) {
            throw authFailed(
                    "第三方平台请求失败：" + (StringUtils.hasText(provider) ? provider : "-"), exception);
        }
    }

    private OAuth2Config config(ThirdPartyAuthContextBo context) {
        Map<String, String> settings = context.settings();
        String tokenRequestFormat =
                setting(settings, ThirdPartyAuthSettingKeys.TOKEN_REQUEST_FORMAT);
        String tokenAuthMethod = setting(settings, ThirdPartyAuthSettingKeys.TOKEN_AUTH_METHOD);
        String redirectUriParam =
                settings.containsKey(ThirdPartyAuthSettingKeys.TOKEN_REDIRECT_URI_PARAM)
                        ? setting(settings, ThirdPartyAuthSettingKeys.TOKEN_REDIRECT_URI_PARAM)
                        : DEFAULT_REDIRECT_URI_PARAM;
        String prefix =
                settings.containsKey(ThirdPartyAuthSettingKeys.USER_INFO_TOKEN_PREFIX)
                        ? setting(settings, ThirdPartyAuthSettingKeys.USER_INFO_TOKEN_PREFIX)
                        : DEFAULT_USER_INFO_PREFIX;
        return new OAuth2Config(
                context.provider(),
                setting(settings, ThirdPartyAuthSettingKeys.AUTHORIZATION_URI),
                setting(settings, ThirdPartyAuthSettingKeys.TOKEN_URI),
                setting(settings, ThirdPartyAuthSettingKeys.USER_INFO_URI),
                setting(settings, ThirdPartyAuthSettingKeys.CLIENT_ID),
                setting(settings, ThirdPartyAuthSettingKeys.CLIENT_SECRET),
                context.redirectUri(),
                setting(settings, ThirdPartyAuthSettingKeys.SCOPES),
                StringUtils.hasText(tokenRequestFormat)
                        ? tokenRequestFormat.strip()
                        : DEFAULT_TOKEN_REQUEST_FORMAT,
                StringUtils.hasText(tokenAuthMethod)
                        ? tokenAuthMethod.strip()
                        : DEFAULT_TOKEN_AUTH_METHOD,
                setting(settings, ThirdPartyAuthSettingKeys.TOKEN_CLIENT_ID_PARAM),
                setting(settings, ThirdPartyAuthSettingKeys.TOKEN_CLIENT_SECRET_PARAM),
                setting(settings, ThirdPartyAuthSettingKeys.TOKEN_GRANT_TYPE_PARAM),
                redirectUriParam,
                StringUtils.hasText(
                                setting(
                                        settings,
                                        ThirdPartyAuthSettingKeys.TOKEN_ACCESS_TOKEN_FIELD))
                        ? setting(settings, ThirdPartyAuthSettingKeys.TOKEN_ACCESS_TOKEN_FIELD)
                                .strip()
                        : DEFAULT_ACCESS_TOKEN_FIELD,
                setting(settings, ThirdPartyAuthSettingKeys.USER_INFO_TOKEN_HEADER),
                prefix,
                setting(settings, ThirdPartyAuthSettingKeys.SUBJECT_FIELDS),
                setting(settings, ThirdPartyAuthSettingKeys.DISPLAY_NAME_FIELDS));
    }

    private String setting(Map<String, String> settings, String key) {
        String value = settings.get(key);
        return value == null ? "" : value;
    }

    private String textAt(JsonNode node, String field) {
        return OAuth2FieldPathHelper.textAtPath(node, field);
    }

    private String parameterName(String configured, String fallback) {
        return StringUtils.hasText(configured) ? configured.strip() : fallback;
    }

    private RestClient buildRestClient(ThirdPartyAuthProperties properties) {
        Duration connectTimeout = properties.getConnectTimeout();
        Duration readTimeout = properties.getReadTimeout();
        HttpClient client =
                HttpClient.newBuilder()
                        .connectTimeout(
                                connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout)
                        .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(readTimeout == null ? Duration.ofSeconds(15) : readTimeout);
        return RestClient.builder()
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, "DataAgent")
                .build();
    }

    private RuntimeException authFailed(String message, Throwable cause) {
        return authFailed(ErrorType.THIRD_PARTY_AUTH_FAILED, message, cause);
    }

    private RuntimeException authFailed(ErrorType type, String message, Throwable cause) {
        var builder = BusinessErrorBuilder.forType(type).message(message);
        if (cause != null) {
            builder.cause(cause);
        }
        return builder.toException();
    }

    private String authFailedMessage(ErrorType type, String fallback) {
        return switch (type) {
            case THIRD_PARTY_AUTH_PERMISSION_DENIED -> "第三方平台应用权限不足。";
            case THIRD_PARTY_AUTH_CLIENT_INVALID -> "第三方平台客户端配置无效。";
            case THIRD_PARTY_AUTH_CODE_INVALID -> "第三方授权码无效或已过期。";
            case THIRD_PARTY_AUTH_SCOPE_INVALID -> "第三方平台授权范围配置无效。";
            case THIRD_PARTY_AUTH_REQUEST_INVALID -> "第三方平台授权请求无效。";
            case THIRD_PARTY_AUTH_DENIED -> "第三方平台取消了授权。";
            default -> fallback;
        };
    }

    private String extractErrorCode(String body) {
        if (!StringUtils.hasText(body)) {
            return "";
        }
        try {
            return extractErrorCode(objectMapper.readTree(body));
        } catch (Exception ignored) {
            return "";
        }
    }

    private String extractErrorCode(JsonNode node) {
        String error = textAt(node, "error");
        if (StringUtils.hasText(error)) {
            return error;
        }
        String code = textAt(node, "code");
        if (StringUtils.hasText(code) && !"0".equals(code)) {
            return code;
        }
        return textAt(node, "errorCode");
    }

    private record OAuth2Config(
            String provider,
            String authorizationUri,
            String tokenUri,
            String userInfoUri,
            String clientId,
            String clientSecret,
            String redirectUri,
            String scopes,
            String tokenRequestFormat,
            String tokenAuthMethod,
            String tokenClientIdParam,
            String tokenClientSecretParam,
            String tokenGrantTypeParam,
            String tokenRedirectUriParam,
            String tokenAccessTokenField,
            String userInfoTokenHeader,
            String userInfoTokenPrefix,
            String subjectFields,
            String displayNameFields) {}
}
