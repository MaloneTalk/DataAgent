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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.TableExportResource;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.dto.TableExportPageQuery;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.asset.TableExportService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@RequestMapping("/api/table-exports")
public class TableExportController {

    private final TableExportService tableExportService;
    private final UserContextHolder userContextHolder;

    @GetMapping
    @RequirePermission(PermissionEnum.ASSET_EXPORT_READ)
    public BatchQueryVo<TableExportResponse> findExports(@Valid TableExportPageQuery query) {
        return BatchQueryConverter.toVo(
                tableExportService.getExportPage(query, userContextHolder.requireAccessScope()));
    }

    @GetMapping("/{id}/download")
    @RequirePermission(value = PermissionEnum.ASSET_EXPORT_DOWNLOAD, secondFactorSensitive = true)
    public ResponseEntity<byte[]> download(
            @PathVariable String id, @RequestParam String sessionId) {
        TableExportResource file =
                tableExportService.findDownload(
                        sessionId, id, userContextHolder.requireAccessScope());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.fileName())
                                .build()
                                .toString())
                .body(file.content());
    }

    @DeleteMapping("/results/{resultId}/{format}")
    @RequirePermission(value = PermissionEnum.ASSET_EXPORT_DELETE, secondFactorSensitive = true)
    public ScalarVo<Boolean> deleteAttachment(
            @PathVariable String resultId,
            @PathVariable String format,
            @RequestParam String sessionId) {
        tableExportService.deleteAttachment(
                sessionId, resultId, format, userContextHolder.requireAccessScope());
        return new ScalarVo<>(true);
    }
}
