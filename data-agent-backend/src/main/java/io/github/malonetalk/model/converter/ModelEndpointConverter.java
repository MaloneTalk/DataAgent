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

import io.github.malonetalk.model.dto.ModelEndpointRequest;
import io.github.malonetalk.model.po.ModelEndpointPo;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 接入点请求到持久化对象的字段映射，保留由 Service 设置的标识和状态。 */
@Component
public class ModelEndpointConverter {

    public ModelEndpointPo toPo(ModelEndpointRequest request) {
        ModelEndpointPo po = new ModelEndpointPo();
        po.setName(request.name().strip());
        po.setProvider(request.provider().strip());
        po.setBaseUrl(trimToNull(request.baseUrl()));
        po.setDescription(trimToNull(request.description()));
        return po;
    }

    public void apply(ModelEndpointRequest request, ModelEndpointPo po) {
        po.setName(request.name().strip());
        po.setProvider(request.provider().strip());
        po.setBaseUrl(trimToNull(request.baseUrl()));
        po.setDescription(trimToNull(request.description()));
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }
}
