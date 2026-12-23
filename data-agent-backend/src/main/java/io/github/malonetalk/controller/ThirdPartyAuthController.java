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
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

    private final ThirdPartyAuthService thirdPartyAuthService;
    private final ThirdPartyAuthProviderConverter providerConverter;
    private final ThirdPartyIdentityConverter identityConverter;
    private final UserConverter userConverter;
    private final UserContextHolder userContextHolder;
    private final ThirdPartyAuthProperties properties;
    private final ExceptionResponseMapper exceptionResponseMapper;

    @GetMapping("/providers")
    public ListVo<ThirdPartyProviderVo> providers() {
        return new ListVo<>(
                thirdPartyAuthService.providers().stream()
                        .map(providerConverter::toPublicProviderVo)
                        .toList());
    }

    @GetMapping("/oauth/{provider}/login")
    public ResponseEntity<Void> login(@PathVariable String provider) {
        return redirect(thirdPartyAuthService.loginAuthorizationUrl(provider));
    }

    @PostMapping("/oauth/{provider}/bind")
    @LoginRequired
    public ThirdPartyAuthorizeVo bind(@PathVariable String provider) {
        String url =
                thirdPartyAuthService.bindAuthorizationUrl(
                        userContextHolder.checkAndGet(), provider);
        return new ThirdPartyAuthorizeVo(url);
    }

    @GetMapping("/oauth/{provider}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable String provider, HttpServletRequest request) {
        Map<String, String> callbackParameters = new LinkedHashMap<>();
        request.getParameterMap()
                .forEach(
                        (key, values) -> {
                            if (values != null && values.length > 0) {
                                callbackParameters.put(key, values[0]);
                            }
                        });
        try {
            ThirdPartyCallbackResultBo result =
                    thirdPartyAuthService.callback(
                            provider, callbackParameters, request.getRemoteAddr());
            if (result.purpose() == ThirdPartyAuthPurpose.BIND) {
                Map<String, String> query = new LinkedHashMap<>();
                query.put("bound", result.provider());
                return redirect(redirectUrl("/settings/bindings", query));
            }
            Map<String, String> query = new LinkedHashMap<>();
            query.put("code", result.exchangeCode());
            return redirect(redirectUrl("/oauth/callback", query));
        } catch (RuntimeException exception) {
            ErrorResponse mapped = exceptionResponseMapper.resolve(exception);
            exceptionResponseMapper.logMapped(
                    log, exception, mapped, "operation=auth.oauth.callback");
            Map<String, String> query = new LinkedHashMap<>();
            query.put("error", mapped.errorCode().name());
            query.put("provider", provider);
            return redirect(redirectUrl("/oauth/callback", query));
        }
    }

    @PostMapping("/oauth/exchange")
    public LoginVo exchange(
            @Valid @RequestBody ThirdPartyExchangeDto dto, HttpServletRequest request) {
        var login =
                thirdPartyAuthService.exchange(
                        dto.code(), request.getRemoteAddr(), request.getHeader("User-Agent"));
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

    private ResponseEntity<Void> redirect(String location) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(location)).build();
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
