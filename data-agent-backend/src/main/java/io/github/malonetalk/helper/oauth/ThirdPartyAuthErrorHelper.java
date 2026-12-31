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
package io.github.malonetalk.helper.oauth;

import io.github.malonetalk.exception.ErrorType;
import java.util.Locale;
import java.util.Optional;

/** 将第三方 OAuth2 回调错误码和上游响应码归类为稳定业务错误，供不同适配器复用。 */
public final class ThirdPartyAuthErrorHelper {

    private ThirdPartyAuthErrorHelper() {}

    /**
     * 按平台错误码优先、HTTP 状态兜底解析业务错误；无法归类时返回空，由调用方回退到通用失败。
     */
    public static Optional<ErrorType> resolve(String providerErrorCode, Integer httpStatus) {
        String code = normalize(providerErrorCode);
        if (!code.isEmpty()) {
            if (code.equals("access_denied")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_DENIED);
            }
            if (code.equals("server_error") || code.equals("temporarily_unavailable")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_FAILED);
            }
            if (containsAny(
                    code,
                    "accessdenied",
                    "permissiondenied",
                    "permission_denied",
                    "insufficient_scope",
                    "insufficientscope",
                    "unauthorized_scope",
                    "forbidden")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_PERMISSION_DENIED);
            }
            if (containsAny(code, "invalid_scope", "invalidscope")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_SCOPE_INVALID);
            }
            if (containsAny(
                    code,
                    "invalid_client",
                    "invalidclient",
                    "unauthorized_client",
                    "unauthorizedclient",
                    "incorrect_client_credentials",
                    "redirect_uri_mismatch")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_CLIENT_INVALID);
            }
            if (containsAny(
                    code,
                    "invalid_grant",
                    "invalidgrant",
                    "bad_verification_code",
                    "invalid_code",
                    "expired_code")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_CODE_INVALID);
            }
            if (containsAny(
                    code,
                    "invalid_request",
                    "invalidrequest",
                    "unsupported_grant_type",
                    "unsupported_response_type")) {
                return Optional.of(ErrorType.THIRD_PARTY_AUTH_REQUEST_INVALID);
            }
        }
        if (httpStatus != null && httpStatus == 403) {
            return Optional.of(ErrorType.THIRD_PARTY_AUTH_PERMISSION_DENIED);
        }
        return Optional.empty();
    }

    /** 企业微信接口返回 HTTP 200 与 errcode，按错误码归类为具体业务错误。 */
    public static Optional<ErrorType> resolveWeComErrcode(String errcode) {
        String code = normalize(errcode);
        if (code.isEmpty() || "0".equals(code)) {
            return Optional.empty();
        }
        return switch (code) {
            case "40029" -> Optional.of(ErrorType.THIRD_PARTY_AUTH_CODE_INVALID);
            case "40001", "40013", "50001" ->
                    Optional.of(ErrorType.THIRD_PARTY_AUTH_CLIENT_INVALID);
            case "60011", "48002", "48004" ->
                    Optional.of(ErrorType.THIRD_PARTY_AUTH_PERMISSION_DENIED);
            case "60020" -> Optional.of(ErrorType.THIRD_PARTY_AUTH_IP_NOT_ALLOWED);
            default -> Optional.of(ErrorType.THIRD_PARTY_AUTH_FAILED);
        };
    }

    private static boolean containsAny(String value, String... keywords) {
        for (String keyword : keywords) {
            if (value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
