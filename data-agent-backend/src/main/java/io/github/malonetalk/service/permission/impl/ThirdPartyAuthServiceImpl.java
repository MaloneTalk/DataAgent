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

import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import io.github.malonetalk.enums.ThirdPartyAuthPurpose;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.oauth.ThirdPartyAuthErrorHelper;
import io.github.malonetalk.model.bo.LoginBo;
import io.github.malonetalk.model.bo.ThirdPartyCallbackResultBo;
import io.github.malonetalk.model.bo.ThirdPartyProviderBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserIdentityBo;
import io.github.malonetalk.service.permission.AuthenticationService;
import io.github.malonetalk.service.permission.ThirdPartyAuthProviderService;
import io.github.malonetalk.service.permission.ThirdPartyAuthService;
import io.github.malonetalk.service.permission.ThirdPartyIdentityService;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapter;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapterRegistry;
import io.github.malonetalk.spi.identity.ThirdPartyAuthContextBo;
import io.github.malonetalk.spi.identity.ThirdPartyAuthStartBo;
import io.github.malonetalk.spi.identity.ThirdPartyIdentityBo;
import io.github.malonetalk.spi.lock.KeyedLock;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class ThirdPartyAuthServiceImpl implements ThirdPartyAuthService {

    private final ThirdPartyAuthProviderService providerService;
    private final ThirdPartyIdentityService identityService;
    private final ThirdPartyAuthAdapterRegistry adapterRegistry;
    private final ThirdPartyAuthStateStore stateStore;
    private final AuthenticationService authentication;
    private final KeyedLock keyedLock;

    @Override
    public List<ThirdPartyProviderBo> providers() {
        return providerService.findEnabledProviders();
    }

    @Override
    public String loginAuthorizationUrl(String provider, String flowId) {
        String code = normalizeProvider(provider);
        ThirdPartyAuthContextBo context = providerService.requireEnabledConfig(code);
        ThirdPartyAuthAdapter adapter = requireAdapter(context.adapter());
        String state = stateStore.newStateValue();
        ThirdPartyAuthStartBo start = adapter.startAuthorization(context, state);
        stateStore.saveState(
                state, ThirdPartyAuthPurpose.LOGIN, code, null, flowId, start.stateAttributes());
        return start.authorizationUrl();
    }

    @Override
    public String bindAuthorizationUrl(UserContextBo user, String provider, String flowId) {
        if (user == null || user.userId() == null) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        String code = normalizeProvider(provider);
        ThirdPartyAuthContextBo context = providerService.requireEnabledConfig(code);
        ThirdPartyAuthAdapter adapter = requireAdapter(context.adapter());
        String state = stateStore.newStateValue();
        ThirdPartyAuthStartBo start = adapter.startAuthorization(context, state);
        stateStore.saveState(
                state,
                ThirdPartyAuthPurpose.BIND,
                code,
                user.userId(),
                flowId,
                start.stateAttributes());
        return start.authorizationUrl();
    }

    @Override
    public ThirdPartyCallbackResultBo callback(
            String provider,
            Map<String, String> callbackParameters,
            String flowId,
            String clientIp) {
        String normalizedProvider = normalizeProvider(provider);
        String state = callbackParameters == null ? null : callbackParameters.get("state");
        ThirdPartyAuthStateStore.StateData stateData =
                stateStore
                        .consumeState(state)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.THIRD_PARTY_AUTH_STATE_INVALID)
                                                .toException());
        if (!normalizedProvider.equals(stateData.provider())
                || stateData.purpose() == null
                || isBlank(flowId)
                || !flowId.equals(stateData.flowId())) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_AUTH_STATE_INVALID)
                    .toException();
        }
        String error = callbackParameters == null ? null : callbackParameters.get("error");
        if (!isBlank(error)) {
            ErrorType errorType =
                    ThirdPartyAuthErrorHelper.resolve(error, null)
                            .orElse(ErrorType.THIRD_PARTY_AUTH_DENIED);
            BusinessErrorBuilder builder = BusinessErrorBuilder.forType(errorType);
            if (errorType == ErrorType.THIRD_PARTY_AUTH_DENIED) {
                builder.message("第三方平台取消了授权。");
            }
            throw builder.toException();
        }
        ThirdPartyAuthContextBo context =
                providerService.requireEnabledConfig(stateData.provider());
        ThirdPartyAuthAdapter adapter = requireAdapter(context.adapter());
        ThirdPartyIdentityBo identity =
                adapter.exchangeIdentity(context, callbackParameters, stateData.attributes());
        if (stateData.purpose() == ThirdPartyAuthPurpose.BIND) {
            if (stateData.userId() == null) {
                throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_AUTH_STATE_INVALID)
                        .toException();
            }
            identityService.bind(stateData.userId(), stateData.provider(), identity);
            log.info(
                    "Third-party identity bound: userId={}, provider={}, ip={}",
                    stateData.userId(),
                    LogValueUtils.identifier(stateData.provider()),
                    LogValueUtils.identifier(clientIp));
            return new ThirdPartyCallbackResultBo(
                    ThirdPartyAuthPurpose.BIND, stateData.provider(), null);
        }
        Integer userId =
                identityService
                        .findBoundUserId(stateData.provider(), identity.externalUserId())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.THIRD_PARTY_ACCOUNT_NOT_BOUND)
                                                .toException());
        String exchangeCode =
                stateStore.createExchangeCode(userId, stateData.provider(), stateData.flowId());
        return new ThirdPartyCallbackResultBo(
                ThirdPartyAuthPurpose.LOGIN, stateData.provider(), exchangeCode);
    }

    @Override
    public LoginBo exchange(String exchangeCode, String flowId, String clientIp, String userAgent) {
        ThirdPartyAuthStateStore.ExchangeData exchange =
                stateStore
                        .consumeExchangeCode(exchangeCode)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.THIRD_PARTY_EXCHANGE_CODE_INVALID)
                                                .toException());
        if (isBlank(flowId) || !flowId.equals(exchange.flowId())) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_EXCHANGE_CODE_INVALID)
                    .toException();
        }
        return authentication.loginByThirdParty(
                exchange.userId(), exchange.provider(), clientIp, userAgent);
    }

    @Override
    public List<UserIdentityBo> bindings(Integer userId) {
        return identityService.listByUser(userId);
    }

    @OperationLog(
            value = "auth.third-party.unbind",
            userId = "#user.userId()",
            resourceId = "#provider")
    @Override
    public void unbind(UserContextBo user, String provider) {
        if (user == null || user.userId() == null) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        keyedLock.withLock(
                AuthMethodLockKeys.LOGIN_METHOD,
                () -> identityService.unbind(user.userId(), normalizeProvider(provider)));
    }

    private ThirdPartyAuthAdapter requireAdapter(ThirdPartyAuthAdapterType adapterType) {
        return adapterRegistry
                .find(adapterType)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(
                                                ErrorType.THIRD_PARTY_PROVIDER_CONFIG_INVALID)
                                        .message(
                                                "不支持的第三方认证适配器："
                                                        + (adapterType == null
                                                                ? "-"
                                                                : adapterType.name()))
                                        .toException());
    }

    private String normalizeProvider(String provider) {
        return provider == null ? "" : provider.strip().toLowerCase(Locale.ROOT);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
