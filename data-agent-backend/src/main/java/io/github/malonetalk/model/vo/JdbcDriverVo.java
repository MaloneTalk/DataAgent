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
package io.github.malonetalk.model.vo;

import java.time.LocalDateTime;
import java.util.List;

public record JdbcDriverVo(
        Integer id,
        String name,
        String sourceType,
        String originalFileName,
        String groupId,
        String artifactId,
        String version,
        String repositoryUrl,
        String driverClassName,
        String templateCode,
        List<String> candidateDriverClasses,
        String status,
        String errorCode,
        String errorMessage,
        String description,
        long sizeBytes,
        long usageCount,
        List<JdbcDriverArtifactVo> artifacts,
        Long creatorId,
        LocalDateTime createTime,
        LocalDateTime updateTime)
        implements BaseVo {}
