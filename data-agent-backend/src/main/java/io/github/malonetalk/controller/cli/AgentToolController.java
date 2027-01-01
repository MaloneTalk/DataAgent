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
package io.github.malonetalk.controller.cli;

import io.github.malonetalk.annotation.RequirePatScope;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.AgentClient;
import io.github.malonetalk.enums.PatScope;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.tool.MetricToolInput;
import io.github.malonetalk.interceptor.AgentAuthInterceptor;
import io.github.malonetalk.model.bo.UserPatBo;
import io.github.malonetalk.model.converter.ExternalCatalogConverter;
import io.github.malonetalk.model.converter.UserPatConverter;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.AgentToolVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ToolResultVo;
import io.github.malonetalk.model.vo.UserPatVo;
import io.github.malonetalk.service.cli.AgentToolService;
import io.github.malonetalk.service.permission.SecondFactorService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** PAT 工具接口的 HTTP 适配；只解析请求和转换响应，执行上下文由运行时服务建立。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent")
public class AgentToolController {
    private final AgentToolService tools;
    private final UserContextHolder users;
    private final UserPatConverter userPatConverter;

    @GetMapping("/health")
    public UserPatVo health(HttpServletRequest request) {
        UserPatBo pat =
                Optional.ofNullable(
                                (UserPatBo)
                                        request.getAttribute(
                                                AgentAuthInterceptor.AUTHENTICATED_PAT_ATTRIBUTE))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED)
                                                .toException());
        return userPatConverter.toVo(pat);
    }

    @GetMapping("/tools")
    @RequirePatScope(PatScope.QUERY)
    public ListVo<AgentToolVo> listTools(
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.VARY, HttpHeaders.USER_AGENT);
        return new ListVo<>(
                ExternalCatalogConverter.toToolVos(
                        tools.listTools(), AgentClient.fromUserAgent(userAgent)));
    }

    /** 指标过滤必须从原始 JSON 读取小数，避免通用 Map 绑定先舍入成 Double。 */
    @PostMapping("/tools/" + ToolCallConstants.QUERY_METRICS)
    @RequirePatScope(PatScope.QUERY)
    public ToolResultVo queryMetrics(
            @RequestBody(required = false) String input,
            @RequestHeader(name = "X-Session-Id", required = false) String externalSessionId,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        return invoke(
                ToolCallConstants.QUERY_METRICS,
                MetricToolInput.parse(input),
                externalSessionId,
                stepUpToken);
    }

    @PostMapping("/tools/{name}")
    @RequirePatScope(PatScope.QUERY)
    public ToolResultVo callTool(
            @PathVariable String name,
            @RequestBody(required = false) Map<String, Object> input,
            @RequestHeader(name = "X-Session-Id", required = false) String externalSessionId,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        return invoke(
                name,
                Optional.ofNullable(input).orElseGet(Map::of),
                externalSessionId,
                stepUpToken);
    }

    private ToolResultVo invoke(
            String name, Map<String, Object> input, String externalSessionId, String stepUpToken) {
        var call =
                tools.callTool(
                        name,
                        input,
                        users.checkAndGet(),
                        Optional.ofNullable(externalSessionId),
                        stepUpToken);
        return new ToolResultVo(
                call.result().text(), call.result().metadata(), call.traceId().orElse(null));
    }
}
