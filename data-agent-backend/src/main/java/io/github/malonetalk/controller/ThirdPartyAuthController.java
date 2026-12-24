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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.LoginRequired;
import io.github.malonetalk.enums.ThirdPartyAuthPurpose;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.model.bo.ThirdPartyCallbackResultBo;
import io.github.malonetalk.model.converter.ThirdPartyAuthProviderConverter;
import io.github.malonetalk.model.converter.ThirdPartyIdentityConverter;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.ThirdPartyExchangeDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.LoginVo;
import io.github.malonetalk.model.vo.ThirdPartyAuthorizeVo;
import io.github.malonetalk.model.vo.ThirdPartyProviderVo;
import io.github.malonetalk.model.vo.UserIdentityVo;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.service.permission.ThirdPartyAuthService;
import io.github.malonetalk.service.ratelimit.RateLimitService;
import io.github.malonetalk.utils.RandomCodeUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/** 第三方标准 OAuth2 绑定登录入口：本地账号为主身份，第三方身份只用于绑定和快捷登录。 */
@RestController
@AllArgsConstructor
@Slf4j
@RequestMapping("/api/auth")
public class ThirdPartyAuthController {

    private static final String FLOW_COOKIE = "third_party_auth_flow";
    private static final String FLOW_COOKIE_PATH = "/api/auth/oauth";
    private static final int FLOW_ID_LENGTH = 32;
    private static final Duration DEFAULT_FLOW_COOKIE_TTL = Duration.ofMinutes(12);
    private static final String DEFAULT_FRONTEND_RESULT_PATH = "/oauth/callback";

    private final ThirdPartyAuthService thirdPartyAuthService;
    private final ThirdPartyAuthProviderConverter providerConverter;
    private final ThirdPartyIdentityConverter identityConverter;
    private final UserConverter userConverter;
    private final UserContextHolder userContextHolder;
    private final ThirdPartyAuthProperties properties;
    private final ExceptionResponseMapper exceptionResponseMapper;
    private final RateLimitService rateLimitService;

    @GetMapping("/providers")
    public ListVo<ThirdPartyProviderVo> providers() {
        return new ListVo<>(
                thirdPartyAuthService.providers().stream()
                        .map(providerConverter::toPublicProviderVo)
                        .toList());
    }

    @GetMapping("/oauth/{provider}/login")
    public ResponseEntity<Void> login(@PathVariable String provider, HttpServletRequest request) {
        String clientIp = clientIp(request);
        rateLimitService.requireAllowed("oauth-login", clientIp);
        String flowId = newFlowId();
        String authorizationUrl = thirdPartyAuthService.loginAuthorizationUrl(provider, flowId);
        return redirect(authorizationUrl, flowCookie(flowId));
    }

    @PostMapping("/oauth/{provider}/bind")
    @LoginRequired
    public ThirdPartyAuthorizeVo bind(
            @PathVariable String provider,
            HttpServletRequest request,
            HttpServletResponse response) {
        var user = userContextHolder.checkAndGet();
        rateLimitService.requireAllowed("oauth-bind", user.userId() + "|" + clientIp(request));
        String flowId = newFlowId();
        String authorizationUrl =
                thirdPartyAuthService.bindAuthorizationUrl(user, provider, flowId);
        response.addHeader(HttpHeaders.SET_COOKIE, flowCookie(flowId).toString());
        return new ThirdPartyAuthorizeVo(authorizationUrl);
    }

    @GetMapping("/oauth/{provider}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable String provider,
            @CookieValue(name = FLOW_COOKIE, required = false) String flowId,
            HttpServletRequest request) {
        Map<String, String> callbackParameters = new LinkedHashMap<>();
        request.getParameterMap()
                .forEach(
                        (key, values) -> {
                            if (values != null && values.length > 0) {
                                callbackParameters.put(key, values[0]);
                            }
                        });
        String clientIp = clientIp(request);
        try {
            rateLimitService.requireAllowed("oauth-callback", clientIp);
            ThirdPartyCallbackResultBo result =
                    thirdPartyAuthService.callback(provider, callbackParameters, flowId, clientIp);
            Map<String, String> query = new LinkedHashMap<>();
            query.put("result", result.purpose() == ThirdPartyAuthPurpose.BIND ? "bound" : "login");
            query.put("provider", result.provider());
            if (result.purpose() == ThirdPartyAuthPurpose.BIND) {
                return redirect(redirectUrl(frontendResultPath(), query), expiredFlowCookie());
            }
            query.put("code", result.exchangeCode());
            return redirect(redirectUrl(frontendResultPath(), query), null);
        } catch (RuntimeException exception) {
            ErrorResponse mapped = exceptionResponseMapper.resolve(exception);
            exceptionResponseMapper.logMapped(
                    log, exception, mapped, "operation=auth.oauth.callback");
            Map<String, String> query = new LinkedHashMap<>();
            query.put("result", "error");
            query.put("error", mapped.errorCode().name());
            query.put("provider", provider);
            return redirect(redirectUrl(frontendResultPath(), query), expiredFlowCookie());
        }
    }

    @PostMapping("/oauth/exchange")
    public LoginVo exchange(
            @Valid @RequestBody ThirdPartyExchangeDto dto,
            @CookieValue(name = FLOW_COOKIE, required = false) String flowId,
            HttpServletRequest request,
            HttpServletResponse response) {
        String clientIp = clientIp(request);
        rateLimitService.requireAllowed("oauth-exchange", clientIp);
        var login =
                thirdPartyAuthService.exchange(
                        dto.code(), flowId, clientIp, request.getHeader("User-Agent"));
        response.addHeader(HttpHeaders.SET_COOKIE, expiredFlowCookie().toString());
        return new LoginVo(
                login.token(),
                userConverter.toInfoVo(login.user().user(), login.user().permissions()));
    }

    @GetMapping("/bindings")
    @LoginRequired
    public ListVo<UserIdentityVo> bindings() {
        return new ListVo<>(
                thirdPartyAuthService.bindings(userContextHolder.checkAndGet().userId()).stream()
                        .map(identityConverter::toVo)
                        .toList());
    }

    @DeleteMapping("/bindings/{provider}")
    @LoginRequired
    public BooleanVo unbind(@PathVariable String provider) {
        thirdPartyAuthService.unbind(userContextHolder.checkAndGet(), provider);
        return BooleanVo.TRUE;
    }

    private ResponseEntity<Void> redirect(String location, ResponseCookie cookie) {
        ResponseEntity.BodyBuilder builder =
                ResponseEntity.status(HttpStatus.FOUND).location(URI.create(location));
        if (cookie != null) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.build();
    }

    private String newFlowId() {
        return RandomCodeUtils.alphanumeric(FLOW_ID_LENGTH);
    }

    private ResponseCookie flowCookie(String flowId) {
        return ResponseCookie.from(FLOW_COOKIE, flowId)
                .httpOnly(true)
                .secure(isSecureCookie())
                .sameSite("Lax")
                .path(FLOW_COOKIE_PATH)
                .maxAge(flowCookieTtl())
                .build();
    }

    private ResponseCookie expiredFlowCookie() {
        return ResponseCookie.from(FLOW_COOKIE, "")
                .httpOnly(true)
                .secure(isSecureCookie())
                .sameSite("Lax")
                .path(FLOW_COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build();
    }

    private boolean isSecureCookie() {
        String base = properties.getPublicBaseUrl();
        return base != null && base.strip().toLowerCase().startsWith("https://");
    }

    private Duration flowCookieTtl() {
        Duration stateTtl =
                properties.getStateTtl() == null
                        ? Duration.ofMinutes(10)
                        : properties.getStateTtl();
        Duration exchangeTtl =
                properties.getExchangeCodeTtl() == null
                        ? Duration.ofMinutes(2)
                        : properties.getExchangeCodeTtl();
        try {
            Duration total = stateTtl.plus(exchangeTtl);
            return total.isNegative() || total.isZero() ? DEFAULT_FLOW_COOKIE_TTL : total;
        } catch (ArithmeticException exception) {
            return DEFAULT_FLOW_COOKIE_TTL;
        }
    }

    private String frontendResultPath() {
        String path = properties.getFrontendResultPath();
        if (path == null || path.isBlank()) {
            return DEFAULT_FRONTEND_RESULT_PATH;
        }
        String normalized = path.strip();
        return normalized.startsWith("/") ? normalized : "/" + normalized;
    }

    private String clientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr == null || remoteAddr.isBlank() ? "-" : remoteAddr.trim();
    }

    private String redirectUrl(String path, Map<String, String> query) {
        String base =
                properties.getPublicBaseUrl() == null ? "" : properties.getPublicBaseUrl().strip();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        UriComponentsBuilder builder =
                base.isBlank()
                        ? UriComponentsBuilder.newInstance().path(path)
                        : UriComponentsBuilder.fromUriString(base).path(path);
        query.forEach(
                (key, value) -> {
                    if (value != null && !value.isBlank()) {
                        builder.queryParam(key, value);
                    }
                });
        return builder.build().encode().toUriString();
    }
}
