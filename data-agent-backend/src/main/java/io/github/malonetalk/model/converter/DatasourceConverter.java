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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.model.bo.DatasourceViewBo;
import io.github.malonetalk.model.dto.DatasourceDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.model.vo.DatasourceObjectVo;
import io.github.malonetalk.model.vo.DatasourceOptionVo;
import io.github.malonetalk.model.vo.DatasourceVo;
import io.github.malonetalk.utils.EnvelopeEncryption;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import org.springframework.beans.factory.annotation.Autowired;

/** 数据源结构转换；连接 URL 库中为密文，返回前端前还原为明文。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public abstract class DatasourceConverter {

    @Autowired private EnvelopeEncryption encryption;

    public abstract io.github.malonetalk.model.vo.DatasourceTestVo toVo(
            io.github.malonetalk.model.bo.DatasourceTestBo result);

    public abstract io.github.malonetalk.model.vo.PhysicalTableInfoVo toVo(
            io.github.malonetalk.model.bo.PhysicalTableBo table);

    public abstract DatasourcePo toPo(DatasourceDto request);

    @Mapping(target = "connectionUrl", qualifiedByName = "decrypt")
    public abstract DatasourceVo toVo(DatasourcePo datasource);

    public DatasourceVo toVo(DatasourceViewBo view) {
        DatasourcePo d = view.datasource();
        return new DatasourceVo(
                d.getId(),
                d.getName(),
                d.getType(),
                d.getDriverId(),
                view.driverName(),
                view.driverValid(),
                d.getSourceType(),
                d.getHost(),
                d.getPort(),
                d.getDatabaseName(),
                d.getSchemaName(),
                d.getUsername(),
                decrypt(d.getConnectionUrl()),
                d.getStatus(),
                d.getTestStatus(),
                d.getDescription(),
                d.getCreatorId(),
                d.getCreateTime(),
                d.getUpdateTime());
    }

    public abstract DatasourceObjectVo toObjectVo(TableInfo table);

    public abstract DatasourceOptionVo toOptionVo(DatasourcePo datasource);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "type", ignore = true)
    @Mapping(target = "password", ignore = true)
    public abstract void update(DatasourceDto request, @MappingTarget DatasourcePo datasource);

    @Named("decrypt")
    protected String decrypt(String value) {
        return encryption.decrypt(value);
    }
}
