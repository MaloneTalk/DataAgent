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

import io.github.malonetalk.agent.AgentSqlExportService;
import io.github.malonetalk.model.dto.SqlExportDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** PAT 流式 SQL 导出接口；只把 NDJSON 分帧数据写入响应，不落服务端完整结果文件。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/export")
public class AgentExportController {
    private final AgentSqlExportService exports;
    private final UserContextHolder users;

    /**
     * 校验并流式导出只读 SELECT 结果。权限、指标澄清或 SQL 错误在开始写入前按统一 JSON 错误返回；
     * 开始输出后的异常会中断连接，由 CLI 识别为未完成导出并清理临时文件。
     */
    @PostMapping(value = "/sql", produces = "application/x-ndjson")
    public void exportSql(
            @Valid @RequestBody SqlExportDto request,
            @RequestHeader(name = "X-Session-Id", required = false) String externalSessionId,
            HttpServletResponse response)
            throws IOException {
        var prepared =
                exports.prepare(
                        users.checkAndGet(),
                        Optional.ofNullable(externalSessionId).filter(StringUtils::hasText),
                        request.datasourceId(),
                        request.sql());
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/x-ndjson;charset=UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("export.ndjson").build().toString());
        exports.stream(prepared, response.getOutputStream());
    }
}
