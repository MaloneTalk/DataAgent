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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.enums.JdbcDriverSourceType;
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.model.bo.JdbcDriverArtifactBo;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.model.vo.JdbcDriverArtifactVo;
import io.github.malonetalk.model.vo.JdbcDriverVo;
import java.util.Arrays;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface JdbcDriverConverter {

    JdbcDriverVo toVo(JdbcDriverPo driver, List<JdbcDriverArtifactPo> artifacts);

    JdbcDriverArtifactVo toArtifactVo(JdbcDriverArtifactPo artifact);

    JdbcDriverArtifactBo toArtifactBo(JdbcDriverArtifactPo artifact);

    JdbcDriverArtifactPo toArtifactPo(JdbcDriverArtifactBo artifact);

    JdbcDriverArtifactVo toArtifactVo(JdbcDriverArtifactBo artifact);

    default JdbcDriverPo toPo(BuiltinJdbcDriverBo builtin) {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(builtin.id());
        driver.setName(builtin.name());
        driver.setSourceType(JdbcDriverSourceType.MAVEN.name());
        driver.setGroupId(builtin.groupId());
        driver.setArtifactId(builtin.artifactId());
        driver.setVersion(builtin.version());
        driver.setDriverClassName(builtin.driverClassName());
        driver.setCandidateDriverClasses(builtin.driverClassName());
        driver.setStatus(JdbcDriverStatus.READY.name());
        driver.setDescription(builtin.description());
        return driver;
    }

    default JdbcDriverBo toBo(BuiltinJdbcDriverBo builtin, long usageCount) {
        return new JdbcDriverBo(toPo(builtin), List.of(), builtin.templateCode(), usageCount);
    }

    default JdbcDriverVo toVo(JdbcDriverBo bo) {
        JdbcDriverPo d = bo.driver();
        return new JdbcDriverVo(
                d.getId(),
                d.getName(),
                d.getSourceType(),
                d.getOriginalFileName(),
                d.getGroupId(),
                d.getArtifactId(),
                d.getVersion(),
                d.getRepositoryUrl(),
                d.getDriverClassName(),
                bo.templateCode(),
                toCandidateList(d.getCandidateDriverClasses()),
                d.getStatus(),
                d.getErrorCode(),
                d.getErrorMessage(),
                d.getDescription(),
                bo.artifacts().stream()
                        .mapToLong(
                                artifact -> artifact.fileSize() == null ? 0L : artifact.fileSize())
                        .sum(),
                bo.usageCount(),
                bo.artifacts().stream().map(this::toArtifactVo).toList(),
                d.getCreatorId(),
                d.getCreateTime(),
                d.getUpdateTime());
    }

    default List<String> toCandidateList(String candidates) {
        if (candidates == null || candidates.isBlank()) {
            return List.of();
        }
        return Arrays.stream(candidates.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }
}
