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
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.oauth.OAuth2FieldPathHelper;
import io.github.malonetalk.helper.oauth.ThirdPartyAuthErrorHelper;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapter;
import io.github.malonetalk.spi.identity.ThirdPartyAuthContextBo;
import io.github.malonetalk.spi.identity.ThirdPartyAuthSettingKeys;
import io.github.malonetalk.spi.identity.ThirdPartyAuthStartBo;
import io.github.malonetalk.spi.identity.ThirdPartyIdentityBo;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/** 企业微信 Web 登录适配器：企业凭证换取 access_token，再用授权 code 获取成员身份。 */
@Component
public class WeComAuthAdapter implements ThirdPartyAuthAdapter {

    private static final String LOGIN_TYPE_CORP_APP = "CorpApp";
    private static final long DEFAULT_TOKEN_TTL_SECONDS = 7200L;
    private static final long TOKEN_REFRESH_MARGIN_SECONDS = 300L;
    private static final long MIN_TOKEN_TTL_SECONDS = 60L;

    private final ThirdPartyAuthProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final Cache<String, CachedToken> tokenCache =
            Caffeine.newBuilder().maximumSize(100).build();

    public WeComAuthAdapter(ThirdPartyAuthProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = buildRestClient(properties);
    }

    @Override
    public ThirdPartyAuthAdapterType type() {
        return ThirdPartyAuthAdapterType.WECOM;
    }

    @Override
    public ThirdPartyAuthStartBo startAuthorization(ThirdPartyAuthContextBo context, String state) {
        WeComConfig config = config(context);
        requireConfig(config);
        String authorizationUrl =
                UriComponentsBuilder.fromUriString(config.authorizationUri())
                        .queryParam("login_type", LOGIN_TYPE_CORP_APP)
                        .queryParam("appid", config.corpId())
                        .queryParam("redirect_uri", context.redirectUri())
                        .queryParam("state", state)
                        .build()
                        .encode()
                        .toUriString();
        return new ThirdPartyAuthStartBo(authorizationUrl, Map.of());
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
        WeComConfig config = config(context);
        requireConfig(config);
        JsonNode userInfo = fetchUserInfo(config, code.strip());
        String subject = OAuth2FieldPathHelper.firstText(userInfo, config.subjectFields());
        if (subject.isBlank()) {
            subject = OAuth2FieldPathHelper.firstText(userInfo, "userid,openid");
        }
        if (subject.isBlank()) {
            throw authFailed("企业微信用户信息缺少稳定用户标识。", null);
        }
        String displayName = OAuth2FieldPathHelper.firstText(userInfo, config.displayNameFields());
        return new ThirdPartyIdentityBo(subject, displayName.isBlank() ? subject : displayName);
    }

    private JsonNode fetchUserInfo(WeComConfig config, String code) {
        for (int attempt = 0; attempt <= 1; attempt++) {
            String accessToken = accessToken(config, attempt > 0);
            Map<String, String> params = new LinkedHashMap<>();
            params.put("access_token", accessToken);
            params.put("code", code);
            JsonNode response =
                    executeJson(
                            restClient
                                    .get()
                                    .uri(uri(config.userInfoUri(), params))
                                    .accept(MediaType.APPLICATION_JSON)
                                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE),
                            config.provider());
            int errcode = errcode(response);
            if (errcode == 0) {
                return response;
            }
            if (attempt == 0 && isInvalidTokenErrcode(errcode)) {
                tokenCache.invalidate(tokenCacheKey(config));
                continue;
            }
            throw weComFailed(errcode, response, "企业微信获取用户身份失败。", null);
        }
        throw authFailed("企业微信获取用户身份失败。", null);
    }

    private String accessToken(WeComConfig config, boolean forceRefresh) {
        String cacheKey = tokenCacheKey(config);
        if (!forceRefresh) {
            CachedToken cached = tokenCache.getIfPresent(cacheKey);
            if (cached != null && !cached.isExpired()) {
                return cached.token();
            }
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("corpid", config.corpId());
        params.put("corpsecret", config.corpSecret());
        JsonNode response =
                executeJson(
                        restClient
                                .get()
                                .uri(uri(config.tokenUri(), params))
                                .accept(MediaType.APPLICATION_JSON)
                                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE),
                        config.provider());
        int errcode = errcode(response);
        if (errcode != 0) {
            throw weComFailed(errcode, response, "企业微信应用凭证请求失败。", null);
        }
        String token = OAuth2FieldPathHelper.textAtPath(response, "access_token");
        if (token.isBlank()) {
            throw authFailed("企业微信令牌响应缺少 access_token。", null);
        }
        long expiresIn = response.path("expires_in").asLong(0L);
        if (expiresIn <= 0L) {
            expiresIn = DEFAULT_TOKEN_TTL_SECONDS;
        }
        long ttlSeconds = Math.max(MIN_TOKEN_TTL_SECONDS, expiresIn - TOKEN_REFRESH_MARGIN_SECONDS);
        tokenCache.put(
                cacheKey, new CachedToken(token, System.currentTimeMillis() + ttlSeconds * 1000L));
        return token;
    }

    private JsonNode executeJson(RestClient.RequestHeadersSpec<?> request, String provider) {
        try {
            String body = request.retrieve().body(String.class);
            if (!StringUtils.hasText(body)) {
                throw authFailed("企业微信返回了空响应。", null);
            }
            return objectMapper.readTree(body);
        } catch (BusinessException exception) {
            throw exception;
        } catch (RestClientResponseException exception) {
            JsonNode errorBody = parseJson(exception.getResponseBodyAsString());
            int bodyErrcode = errcode(errorBody);
            ErrorType errorType =
                    bodyErrcode != 0
                            ? errorTypeFor(bodyErrcode)
                            : exception.getStatusCode().value() == 403
                                    ? ErrorType.THIRD_PARTY_AUTH_PERMISSION_DENIED
                                    : ErrorType.THIRD_PARTY_AUTH_FAILED;
            String fallback = "企业微信请求失败：" + (StringUtils.hasText(provider) ? provider : "-");
            throw authFailed(
                    errorType,
                    errorMessage(errorType, fallback) + errorDetail(bodyErrcode, errmsg(errorBody)),
                    exception);
        } catch (Exception exception) {
            String fallback = "企业微信请求失败：" + (StringUtils.hasText(provider) ? provider : "-");
            throw authFailed(fallback, exception);
        }
    }

    private JsonNode parseJson(String body) {
        if (!StringUtils.hasText(body)) {
            return null;
        }
        try {
            return objectMapper.readTree(body);
        } catch (Exception ignored) {
            return null;
        }
    }

    private int errcode(JsonNode response) {
        String value = OAuth2FieldPathHelper.textAtPath(response, "errcode");
        if (!StringUtils.hasText(value)) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private String errmsg(JsonNode response) {
        return OAuth2FieldPathHelper.textAtPath(response, "errmsg");
    }

    private String errorDetail(int errcode, String errmsg) {
        if (errcode == 0) {
            return "";
        }
        return "（errcode="
                + errcode
                + (StringUtils.hasText(errmsg) ? ", errmsg=" + errmsg : "")
                + "）";
    }

    private boolean isInvalidTokenErrcode(int errcode) {
        return errcode == 40014 || errcode == 42001;
    }

    private RuntimeException weComFailed(
            int errcode, JsonNode response, String fallback, Throwable cause) {
        ErrorType errorType = errorTypeFor(errcode);
        return authFailed(
                errorType,
                errorMessage(errorType, fallback) + errorDetail(errcode, errmsg(response)),
                cause);
    }

    private ErrorType errorTypeFor(int errcode) {
        return ThirdPartyAuthErrorHelper.resolveWeComErrcode(String.valueOf(errcode))
                .orElse(ErrorType.THIRD_PARTY_AUTH_FAILED);
    }

    private String errorMessage(ErrorType errorType, String fallback) {
        return switch (errorType) {
            case THIRD_PARTY_AUTH_CODE_INVALID -> "企业微信授权码无效或已过期。";
            case THIRD_PARTY_AUTH_CLIENT_INVALID -> "企业微信应用配置无效或回调域名不可信。";
            case THIRD_PARTY_AUTH_PERMISSION_DENIED -> "企业微信应用权限不足。";
            case THIRD_PARTY_AUTH_DENIED -> "企业微信取消了授权。";
            default -> fallback;
        };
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

    private URI uri(String baseUri, Map<String, String> params) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUri);
        params.forEach(builder::queryParam);
        return builder.build().encode().toUri();
    }

    private WeComConfig config(ThirdPartyAuthContextBo context) {
        Map<String, String> settings = context.settings();
        return new WeComConfig(
                context.provider(),
                setting(settings, ThirdPartyAuthSettingKeys.AUTHORIZATION_URI),
                setting(settings, ThirdPartyAuthSettingKeys.TOKEN_URI),
                setting(settings, ThirdPartyAuthSettingKeys.USER_INFO_URI),
                setting(settings, ThirdPartyAuthSettingKeys.CLIENT_ID),
                setting(settings, ThirdPartyAuthSettingKeys.CLIENT_SECRET),
                setting(settings, ThirdPartyAuthSettingKeys.SUBJECT_FIELDS),
                setting(settings, ThirdPartyAuthSettingKeys.DISPLAY_NAME_FIELDS));
    }

    private void requireConfig(WeComConfig config) {
        if (!StringUtils.hasText(config.authorizationUri())
                || !StringUtils.hasText(config.tokenUri())
                || !StringUtils.hasText(config.userInfoUri())
                || !StringUtils.hasText(config.corpId())
                || !StringUtils.hasText(config.corpSecret())
                || !hasAgentId(config.authorizationUri())) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_CONFIG_INVALID)
                    .message("企业微信 authorizationUri 必须包含非空的 agentid 查询参数。")
                    .toException();
        }
    }

    private boolean hasAgentId(String authorizationUri) {
        String value =
                UriComponentsBuilder.fromUriString(authorizationUri)
                        .build()
                        .getQueryParams()
                        .getFirst("agentid");
        return StringUtils.hasText(value);
    }

    private String setting(Map<String, String> settings, String key) {
        String value = settings.get(key);
        return value == null ? "" : value;
    }

    private String tokenCacheKey(WeComConfig config) {
        return config.provider() + ":" + Objects.hash(config.corpId(), config.corpSecret());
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

    private record WeComConfig(
            String provider,
            String authorizationUri,
            String tokenUri,
            String userInfoUri,
            String corpId,
            String corpSecret,
            String subjectFields,
            String displayNameFields) {}

    private record CachedToken(String token, long expiresAtMillis) {
        private boolean isExpired() {
            return System.currentTimeMillis() >= expiresAtMillis;
        }
    }
}
