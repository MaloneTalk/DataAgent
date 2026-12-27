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
package io.github.malonetalk.service.cli.impl;

import io.github.malonetalk.infrastructure.cli.CliOperationRegistry;
import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import io.github.malonetalk.service.cli.CliOperationService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 维护操作业务服务，委托基础设施注册表执行动态发现和调用。 */
@Service
@RequiredArgsConstructor
public class CliOperationServiceImpl implements CliOperationService {
    private final CliOperationRegistry registry;

    @Override
    public List<CliOperationDefinitionBo> list() {
        return registry.list();
    }

    @Override
    public CliOperationDefinitionBo describe(String name) {
        return registry.describe(name);
    }

    @Override
    public Optional<Object> invoke(String name, Map<String, Object> input) {
        return registry.invoke(name, input);
    }
}
