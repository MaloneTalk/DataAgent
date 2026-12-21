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
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.JdbcDriverVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.JdbcDriverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/jdbc-driver")
public class JdbcDriverController {

    private final JdbcDriverQueryService queries;
    private final JdbcDriverService driverService;
    private final JdbcDriverConverter converter;

    @GetMapping
    @RequirePermission(PermissionEnum.JDBC_DRIVER_READ)
    public ListVo<JdbcDriverVo> findAll() {
        return new ListVo<>(queries.findAll().stream().map(converter::toVo).toList());
    }

    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.JDBC_DRIVER_READ)
    public JdbcDriverVo findById(@PathVariable Integer id) {
        return converter.toVo(queries.requireById(id));
    }

    @PostMapping
    @RequirePermission(PermissionEnum.JDBC_DRIVER_MANAGE)
    public JdbcDriverVo install(@Valid @RequestBody JdbcDriverDto request) {
        return converter.toVo(driverService.install(request));
    }

    @PutMapping("/{id}/driver-class")
    @RequirePermission(PermissionEnum.JDBC_DRIVER_MANAGE)
    public JdbcDriverVo confirmDriverClass(
            @PathVariable Integer id, @Valid @RequestBody JdbcDriverClassDto request) {
        return converter.toVo(driverService.confirmDriverClass(id, request));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(PermissionEnum.JDBC_DRIVER_MANAGE)
    public BooleanVo deleteById(@PathVariable Integer id) {
        driverService.deleteById(id);
        return BooleanVo.TRUE;
    }
}
