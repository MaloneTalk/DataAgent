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
package io.github.malonetalk.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.RoleCapabilityLogMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.BaseBatchQueryDto;
import io.github.malonetalk.model.po.RoleCapabilityLogPo;
import io.github.malonetalk.model.vo.RoleCapabilityLogVo;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RoleCapabilityLogService {

    private final RoleCapabilityLogMapper mapper;
    private final SysRoleMapper roleMapper;

    public void record(
            Integer roleId,
            UserContextBo actor,
            List<String> beforeCodes,
            List<String> afterCodes) {
        RoleCapabilityLogPo log = new RoleCapabilityLogPo();
        log.setRoleId(roleId);
        log.setOperatorName(actor.displayName());
        log.setBeforeCodes(beforeCodes);
        log.setAfterCodes(afterCodes);
        mapper.insert(log);
    }

    public IPage<RoleCapabilityLogVo> page(Integer roleId, BaseBatchQueryDto query) {
        if (roleMapper.selectById(roleId) == null) {
            throw BusinessException.of(ErrorCode.RESOURCE_NOT_FOUND);
        }
        long current = query.getPage() == null ? 1L : query.getPage();
        long size = query.getPageSize() == null ? 20L : query.getPageSize();
        return mapper.selectPage(
                        new Page<>(current, size),
                        Wrappers.<RoleCapabilityLogPo>lambdaQuery()
                                .eq(RoleCapabilityLogPo::getRoleId, roleId)
                                .orderByDesc(
                                        RoleCapabilityLogPo::getCreateTime,
                                        RoleCapabilityLogPo::getId))
                .convert(this::toVo);
    }

    private RoleCapabilityLogVo toVo(RoleCapabilityLogPo log) {
        return new RoleCapabilityLogVo(
                log.getId(),
                log.getCreatorId(),
                log.getOperatorName(),
                log.getBeforeCodes(),
                log.getAfterCodes(),
                log.getCreateTime());
    }
}
