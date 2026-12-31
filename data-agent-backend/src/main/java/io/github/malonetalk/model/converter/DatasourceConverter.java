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

import io.github.malonetalk.model.bo.DatasourceViewBo;
import io.github.malonetalk.model.dto.DatasourceDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.model.vo.DatasourceObjectVo;
import io.github.malonetalk.model.vo.DatasourceOptionVo;
import io.github.malonetalk.model.vo.DatasourceVo;
import io.github.malonetalk.utils.CredentialEncryptor;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import org.springframework.util.StringUtils;

/** 连接 URL 可能包含密码，读取时只暴露配置状态，避免单条旧凭证影响整个列表。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface DatasourceConverter {

    io.github.malonetalk.model.vo.DatasourceTestVo toVo(
            io.github.malonetalk.model.bo.DatasourceTestBo result);

    io.github.malonetalk.model.vo.PhysicalTableInfoVo toVo(
            io.github.malonetalk.model.bo.PhysicalTableBo table);

    @Mapping(target = "password", ignore = true)
    @Mapping(target = "connectionUrl", ignore = true)
    DatasourcePo toPo(DatasourceDto request, @Context CredentialEncryptor encryption);

    default DatasourceVo toVo(DatasourcePo datasource) {
        return toVo(new DatasourceViewBo(datasource, null, null));
    }

    default DatasourceVo toVo(DatasourceViewBo view) {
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
                StringUtils.hasText(d.getConnectionUrl()),
                d.getStatus(),
                d.getTestStatus(),
                d.getDescription(),
                d.getCreatorId(),
                d.getCreateTime(),
                d.getUpdateTime());
    }

    DatasourceObjectVo toObjectVo(TableInfo table);

    DatasourceOptionVo toOptionVo(DatasourcePo datasource);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "type", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "connectionUrl", ignore = true)
    void update(
            DatasourceDto request,
            @MappingTarget DatasourcePo datasource,
            @Context CredentialEncryptor encryption);

    /** 新建和临时测试共用密文转换，编辑时仅替换明确提交的凭证，密码中的空格有意义。 */
    @AfterMapping
    default void applyCredentials(
            DatasourceDto request,
            @MappingTarget DatasourcePo datasource,
            @Context CredentialEncryptor encryption) {
        if (StringUtils.hasLength(request.password())) {
            datasource.setPassword(encryption.encrypt(request.password()));
        } else if (Boolean.TRUE.equals(request.clearPassword())) {
            datasource.setPassword("");
        }
        if (StringUtils.hasText(request.connectionUrl())) {
            datasource.setConnectionUrl(encryption.encrypt(request.connectionUrl()));
        } else if (Boolean.TRUE.equals(request.clearConnectionUrl())) {
            datasource.setConnectionUrl("");
        }
    }
}
