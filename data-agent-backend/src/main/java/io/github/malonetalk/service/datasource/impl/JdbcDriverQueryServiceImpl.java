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
package io.github.malonetalk.service.datasource.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JdbcDriverQueryServiceImpl implements JdbcDriverQueryService {

    private final JdbcDriverMapper driverMapper;
    private final JdbcDriverArtifactMapper artifactMapper;
    private final JdbcDriverConverter converter;

    @Override
    public List<JdbcDriverBo> findAll() {
        List<JdbcDriverPo> drivers =
                driverMapper.selectList(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .orderByDesc(JdbcDriverPo::getCreateTime));
        if (drivers.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = drivers.stream().map(JdbcDriverPo::getId).toList();
        List<JdbcDriverArtifactPo> artifacts =
                artifactMapper.selectList(
                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                .in(JdbcDriverArtifactPo::getDriverId, ids));
        return drivers.stream()
                .map(
                        driver ->
                                new JdbcDriverBo(
                                        driver,
                                        artifacts.stream()
                                                .filter(a -> driver.getId().equals(a.getDriverId()))
                                                .map(converter::toArtifactBo)
                                                .toList()))
                .toList();
    }

    @Override
    public JdbcDriverBo requireById(Integer id) {
        JdbcDriverPo driver = driverMapper.selectById(id);
        if (driver == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("JDBC driver not found.")
                    .toException();
        }
        List<JdbcDriverArtifactPo> artifacts =
                artifactMapper.selectList(
                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                .eq(JdbcDriverArtifactPo::getDriverId, id)
                                .orderByAsc(JdbcDriverArtifactPo::getFileName));
        return new JdbcDriverBo(driver, artifacts.stream().map(converter::toArtifactBo).toList());
    }

    @Override
    public Optional<JdbcDriverPo> findReadyById(Integer id) {
        return Optional.ofNullable(id)
                .map(driverMapper::selectById)
                .filter(driver -> JdbcDriverStatus.READY.name().equals(driver.getStatus()));
    }

    @Override
    public Optional<JdbcDriverPo> findReadyByCoordinates(
            String groupId, String artifactId, String version) {
        return Optional.ofNullable(
                driverMapper.selectOne(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .eq(JdbcDriverPo::getGroupId, groupId)
                                .eq(JdbcDriverPo::getArtifactId, artifactId)
                                .eq(JdbcDriverPo::getVersion, version)
                                .eq(JdbcDriverPo::getStatus, JdbcDriverStatus.READY.name())
                                .last("LIMIT 1")));
    }
}
