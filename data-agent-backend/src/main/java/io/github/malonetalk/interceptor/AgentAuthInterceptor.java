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
package io.github.malonetalk.interceptor;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserPatBo;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.properties.CliCompatibilityProperties;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.UserPatService;
import io.github.malonetalk.utils.BearerTokenUtils;
import io.github.malonetalk.utils.CliVersionUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

/** `/agent/**` 的入口校验：先检查 CLI 版本，再解析 Bearer Token 并检查账号状态。 */
@Slf4j
@Component
@AllArgsConstructor
public class AgentAuthInterceptor implements AsyncHandlerInterceptor {

    public static final String AUTHENTICATED_PAT_ATTRIBUTE = "authenticatedPat";
    public static final String CLI_VERSION_HEADER = "X-CLI-Version";

    private final UserPatService userPatService;
    private final PermissionService permissions;
    private final UserContextHolder userContextHolder;
    private final CliCompatibilityProperties cliProperties;

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        validateCliVersion(request);
        var authenticated = userPatService.authenticate(BearerTokenUtils.extract(request));
        if (authenticated.isEmpty()) {
            log.warn("Agent request rejected: invalid PAT, path={}", request.getRequestURI());
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        UserPatBo pat = authenticated.get();
        UserContextBo context = permissions.user(pat.userId());
        userContextHolder.set(context);
        request.setAttribute(AUTHENTICATED_PAT_ATTRIBUTE, pat);
        return true;
    }

    /** 所有 `/agent/**` 请求都必须带合法版本头；预发布后缀按正式版本号比较。 */
    private void validateCliVersion(HttpServletRequest request) {
        var version = CliVersionUtils.parse(request.getHeader(CLI_VERSION_HEADER));
        if (version.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.CLI_VERSION_INVALID).toException();
        }
        String minimum = cliProperties.getMinVersion();
        var minimumVersion =
                CliVersionUtils.parse(minimum)
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Invalid CLI minimum version configuration: "
                                                        + minimum));
        if (version.get().compareTo(minimumVersion) < 0) {
            throw BusinessErrorBuilder.forType(ErrorType.CLI_VERSION_UNSUPPORTED)
                    .message(
                            "The CLI version is below the minimum required version "
                                    + minimum
                                    + ". Upgrade data-agent-cli and retry.")
                    .hint("请升级 data-agent-cli 到 " + minimum + " 或更高版本后再重试。")
                    .toException();
        }
    }

    @Override
    public void afterConcurrentHandlingStarted(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        userContextHolder.clear();
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception ex) {
        userContextHolder.clear();
    }
}
