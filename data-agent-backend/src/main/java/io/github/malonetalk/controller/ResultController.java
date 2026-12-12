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

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.asset.QueryResultService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/results")
public class ResultController {
    private final QueryResultService results;
    private final UserContextHolder holder;

    @GetMapping("/{resultId}/download")
    @RequirePermission(PermissionEnum.ASSET_EXPORT_DOWNLOAD)
    public ResponseEntity<Resource> download(
            @PathVariable String resultId, @RequestParam(required = false) String format)
            throws IOException {
        var file =
                results.resolveDownload(
                        resultId, Optional.ofNullable(format), holder.checkAndGet());
        String outputFormat = StringUtils.getFilenameExtension(file.toString());
        String mediaType =
                switch (outputFormat) {
                    case "xlsx" ->
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
                    case "json" -> "application/json";
                    default -> "text/csv;charset=UTF-8";
                };
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(mediaType))
                    .contentLength(Files.size(file))
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename("analysis." + outputFormat, StandardCharsets.UTF_8)
                                    .build()
                                    .toString())
                    .body(new InputStreamResource(Files.newInputStream(file)));
        } catch (NoSuchFileException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(
                            "Result file expired or is unavailable. Execute the source query"
                                    + " again.")
                    .toException();
        }
    }
}
