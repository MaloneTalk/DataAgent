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
import io.github.malonetalk.enums.PatScope;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.cli.AgentResultExportService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** PAT 快照 CSV 导出接口；直接返回已有快照生成的 CSV 流，不重新执行 SQL。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/results")
public class AgentResultExportController {
    private final AgentResultExportService exports;
    private final UserContextHolder users;

    /** 按 result_id 和外部会话导出当前用户可访问的未截断快照为 CSV。 */
    @GetMapping("/{resultId}/export")
    @RequirePatScope(PatScope.QUERY)
    public void exportCsv(
            @PathVariable String resultId,
            @RequestHeader(name = "X-Session-Id", required = false) String externalSessionId,
            HttpServletResponse response)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("analysis.csv").build().toString());
        exports.exportCsv(
                users.checkAndGet(),
                Optional.ofNullable(externalSessionId).filter(StringUtils::hasText),
                resultId,
                response.getOutputStream());
    }
}
