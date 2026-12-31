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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.annotation.CliOperationParam;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.dto.MetricCreateDto;
import io.github.malonetalk.model.dto.MetricQueryDto;
import io.github.malonetalk.model.dto.MetricUpdateDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.MetricDependencyGraphVo;
import io.github.malonetalk.model.vo.MetricInfoVo;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.metric.MetricService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@Validated
@RequestMapping("/api/metric")
public class MetricController {
    private final UserContextHolder users;

    private final MetricService metricService;
    private final MetricQueryService metricQueries;
    private final MetricConverter metricConverter;
    private final MetricDefinitionService definitions;

    @CliOperation(
            name = "metric.create",
            description = "创建指标口径并校验定义依赖；写入前需用户确认。",
            constraints = {
                "指标口径定义业务叫法、计算方式、结果类型、单位、倍率、币种、过滤条件和时间字段",
                "派生指标引用同一来源表的指标，各依赖保留自身的过滤条件和时间口径",
                "PERCENT 单位固定为 1 且结果倍率固定为 1",
                "MONEY 必须配置 3 位币种"
            },
            readOnly = false)
    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_METRIC_CREATE)
    public MetricInfoVo create(@Valid @CliOperationParam @RequestBody MetricCreateDto dto) {
        return metricConverter.toVo(metricService.create(dto, users.checkAndGet()));
    }

    @CliOperation(
            name = "metric.update",
            description = "按指标 ID 更新指标口径；metricKey 不可修改，写入前需用户确认。",
            constraints = {
                "派生指标引用同一来源表的指标，各依赖保留自身的过滤条件和时间口径",
                "PERCENT 单位固定为 1 且结果倍率固定为 1",
                "MONEY 必须配置 3 位币种"
            },
            readOnly = false)
    @PutMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_METRIC_UPDATE)
    public MetricInfoVo update(
            @PathVariable @Positive(message = "id 必须为正数") Integer id,
            @Valid @CliOperationParam @RequestBody MetricUpdateDto dto) {
        return metricConverter.toVo(metricService.update(id, dto, users.checkAndGet()));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_METRIC_DELETE)
    public BooleanVo delete(@PathVariable @Positive(message = "id 必须为正数") Integer id) {
        metricService.delete(id, users.checkAndGet().userId());
        return BooleanVo.TRUE;
    }

    @CliOperation(name = "metric.dependencies", description = "读取指标定义依赖图。", readOnly = true)
    @GetMapping("/{id}/dependencies")
    @RequirePermission(PermissionEnum.SEMANTIC_METRIC_READ)
    public MetricDependencyGraphVo dependencies(@PathVariable @Positive Integer id) {
        return metricConverter.toGraphVo(definitions.graph(id, users.checkAndGet()));
    }

    @CliOperation(name = "metric.get", description = "按指标 ID 读取指标口径定义。", readOnly = true)
    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_METRIC_READ)
    public MetricInfoVo getById(@PathVariable @Positive(message = "id 必须为正数") Integer id) {
        return metricConverter.toVo(metricQueries.getById(id));
    }

    @CliOperation(name = "metric.list", description = "分页读取指定数据源的指标口径定义。", readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_METRIC_READ)
    public BatchQueryVo<MetricInfoVo> list(@Valid @CliOperationParam MetricQueryDto dto) {
        IPage<MetricInfoVo> page = metricQueries.page(dto).convert(metricConverter::toVo);
        return BatchQueryConverter.toVo(page);
    }
}
