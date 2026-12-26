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
package io.github.malonetalk.service.metric.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.helper.metric.MetricValueHelper;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.dto.MetricCreateDto;
import io.github.malonetalk.model.dto.MetricUpdateDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.service.datasource.DatasourceWriteLockService;
import io.github.malonetalk.service.datasource.TableAvailabilityService;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.metric.MetricService;
import io.github.malonetalk.service.metric.MetricTableReferenceService;
import io.github.malonetalk.utils.MetricAliasUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Metric commands serialize definition validation and writes with CSV publication/deletion through
 * the datasource lock. Query-only callers use MetricQueryService and do not enter this workflow.
 */
@Service
@RequiredArgsConstructor
public class MetricServiceImpl implements MetricService {

    private final DatasourceMapper datasources;
    private final MetricInfoMapper metricInfoMapper;
    private final MetricConverter metricConverter;
    private final DatasourceWriteLockService datasourceLocks;
    private final TableAvailabilityService csvAccess;
    private final MetricTableReferenceService metricReferences;
    private final MetricDefinitionService definitions;
    private final MetricValueHelper values;

    @OperationLog(value = "metric.create", userId = "#user.userId()", resourceId = "#result.id")
    @Transactional
    @Override
    public MetricInfoBo create(MetricCreateDto dto, UserContextBo user) {
        DatasourcePo datasource = datasourceLocks.lock(dto.datasourceId());
        Integer dsId = datasource.getId();
        String key = SemanticUtils.normalizeObjectName(dto.metricKey(), "指标 key 不能为空");
        if (metricInfoMapper.selectByKey(dsId, key) != null) {
            throw new IllegalArgumentException("指标 key 已存在: " + key);
        }
        MetricInfoPo po = metricConverter.toPoForInsert(dto);
        po.setDatasourceId(dsId);
        po.setMetricKey(key);
        po.setAliases(MetricAliasUtils.canonicalize(po.getAliases()));
        values.normalize(po);
        normalizeDefinition(po);
        var resolution = definitions.validateMetric(po, user);
        requireReadyCsvReferences(po, datasource, resolution);
        metricInfoMapper.insert(po);
        invalidateSearch(dsId);
        return metricConverter.toBo(po);
    }

    @OperationLog(value = "metric.update", userId = "#user.userId()", resourceId = "#id")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public MetricInfoBo update(Integer id, MetricUpdateDto dto, UserContextBo user) {
        if (id == null) {
            throw new IllegalArgumentException("id 不能为空");
        }
        // Re-read after locking: another edit may have committed while locating the datasource.
        DatasourcePo datasource = datasourceLocks.lock(requireById(id).getDatasourceId());
        MetricInfoPo po =
                Optional.ofNullable(
                                metricInfoMapper.selectOne(
                                        Wrappers.<MetricInfoPo>lambdaQuery()
                                                .eq(MetricInfoPo::getId, id)
                                                .last("FOR UPDATE")))
                        .orElseThrow(() -> new IllegalArgumentException("指标不存在: id=" + id));
        var previous = searchFields(po);
        metricConverter.toPoForUpdate(dto, po);
        if (dto.definitionType() == MetricDefinitionType.SQL) {
            // Explicit SQL editing can clear the source; older clients omit definitionType.
            po.setSourceTableId(dto.sourceTableId());
        }
        po.setAliases(MetricAliasUtils.canonicalize(po.getAliases()));
        values.normalize(po);
        if (!StringUtils.hasText(dto.name())) {
            po.setName(previous.name());
        }
        normalizeDefinition(po);
        var resolution = definitions.validateMetric(po, user);
        requireReadyCsvReferences(po, datasource, resolution);
        metricInfoMapper.updateById(po);
        if (!previous.equals(searchFields(po))) invalidateSearch(po.getDatasourceId());
        return metricConverter.toBo(po);
    }

    @OperationLog(value = "metric.delete", userId = "#userId", resourceId = "#id")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public void delete(Integer id, Integer userId) {
        if (id == null) {
            throw new IllegalArgumentException("id 不能为空");
        }
        datasourceLocks.lock(requireById(id).getDatasourceId());
        var metric = requireById(id);
        definitions.requireUnreferenced(metric);
        if (metricInfoMapper.deleteById(id) == 0) {
            throw new IllegalArgumentException("指标不存在: id=" + id);
        }
        invalidateSearch(metric.getDatasourceId());
    }

    private record SearchFields(String name, String aliases, boolean discoverable) {}

    /** 只在检索词或索引收录条件变化时失效，展示属性和口径仍按请求读取。 */
    private SearchFields searchFields(MetricInfoPo metric) {
        return new SearchFields(
                metric.getName(),
                metric.getAliases(),
                metric.getDefinitionType() == MetricDefinitionType.FORMULA
                        || metric.getSourceTableId() != null);
    }

    /** 与定义写入同事务提交，其他实例及旧快照按各自读到的版本选择索引。 */
    private void invalidateSearch(Integer datasourceId) {
        if (datasources.update(
                        Wrappers.<DatasourcePo>lambdaUpdate()
                                .eq(DatasourcePo::getId, datasourceId)
                                .setIncrBy(DatasourcePo::getMetricSearchVersion, 1))
                != 1) throw new IllegalStateException("无法更新指标检索版本");
    }

    private void requireReadyCsvReferences(
            MetricInfoPo metric, DatasourcePo datasource, MetricResolutionBo resolution) {
        if (!csvAccess.managed(datasource)) return;
        if (resolution.tableName().isPresent()) {
            csvAccess.requireReady(datasource, resolution.tableName().orElseThrow());
            return;
        }
        var readyTables = csvAccess.readyTableNames(datasource);
        metricReferences.requireReadyTables(metric, readyTables);
    }

    private MetricInfoPo requireById(Integer id) {
        MetricInfoPo po = metricInfoMapper.selectById(id);
        if (po == null) {
            throw new IllegalArgumentException("指标不存在: id=" + id);
        }
        return po;
    }

    private void normalizeDefinition(MetricInfoPo po) {
        po.setDefinitionType(
                Optional.ofNullable(po.getDefinitionType()).orElse(MetricDefinitionType.SQL));
        if (po.getDefinitionType() == MetricDefinitionType.FORMULA) {
            po.setSourceTableId(null);
            po.setFilters(null);
            po.setTimeField(null);
        }
    }
}
