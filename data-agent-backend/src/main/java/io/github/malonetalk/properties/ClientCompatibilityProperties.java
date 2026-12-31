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
package io.github.malonetalk.properties;

import io.github.malonetalk.common.Constants;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** 外部客户端兼容性配置；维护 CLI 与 DSH 插件各自的最低允许版本。 */
@Data
@Validated
@Component
@ConfigurationProperties(prefix = Constants.PROPERTIES_PREFIX + ".clients")
public class ClientCompatibilityProperties {
    @NotBlank private String minCliVersion = "1.0.4";
    @NotBlank private String minDshVersion = "0.9.0";
}
