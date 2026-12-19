/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.annotation.RequirePatScope;
import io.github.malonetalk.enums.AgentClient;
import io.github.malonetalk.enums.PatScope;
import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import io.github.malonetalk.model.converter.ExternalCatalogConverter;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BaseVo;
import io.github.malonetalk.model.vo.CliOperationVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ResultVo;
import io.github.malonetalk.service.cli.CliOperationService;
import io.github.malonetalk.utils.LogValueUtils;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 语义层维护 CLI 的通用网关：动态发现带 {@link CliOperation} 注解的 Controller 操作并调用。 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/maintenance/operations")
@RequirePatScope(PatScope.SEMANTIC_MAINTAIN)
public class AgentMaintenanceController {
    private final CliOperationService operations;
    private final UserContextHolder users;

    @GetMapping
    public ListVo<CliOperationVo> list(
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.VARY, HttpHeaders.USER_AGENT);
        return new ListVo<>(
                ExternalCatalogConverter.toOperationVos(
                        operations.list(), AgentClient.fromUserAgent(userAgent)));
    }

    @GetMapping("/{name}")
    public CliOperationVo describe(
            @PathVariable String name,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.VARY, HttpHeaders.USER_AGENT);
        List<CliOperationDefinitionBo> allOperations = operations.list();
        return ExternalCatalogConverter.toOperationVo(
                operations.describe(name),
                AgentClient.fromUserAgent(userAgent),
                allOperations);
    }

    @PostMapping("/{name}")
    public ResultVo<BaseVo> call(
            @PathVariable String name, @RequestBody(required = false) Map<String, Object> input) {
        long startedAt = System.nanoTime();
        Object result = operations.invoke(name, input == null ? Map.of() : input);
        if (result != null && !(result instanceof BaseVo)) {
            throw new IllegalStateException("CLI operation must return BaseVo: " + name);
        }
        log.info(
                "operation=cli.maintenance.call operationName={} userId={} outcome=completed"
                        + " durationMs={}",
                LogValueUtils.identifier(name),
                LogValueUtils.identifier(users.checkAndGet().userId()),
                (System.nanoTime() - startedAt) / 1_000_000);
        return result == null ? ResultVo.success() : ResultVo.success((BaseVo) result);
    }
}
